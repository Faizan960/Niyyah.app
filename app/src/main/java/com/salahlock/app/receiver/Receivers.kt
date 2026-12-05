package com.salahlock.app.receiver

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.alarm.AlarmRegistrations
import com.salahlock.app.alarm.AlarmScheduler
import com.salahlock.app.alarm.PrayerEventType
import com.salahlock.app.alarm.PrayerLifecycleSynchronizer
import com.salahlock.app.alarm.ScheduledPrayerEvent
import com.salahlock.app.alarm.SalahLockConfig
import com.salahlock.app.alarm.registrationIdentity
import com.salahlock.app.alarm.scheduleDigest
import com.salahlock.app.data.db.entity.OwnerIds
import com.salahlock.app.service.SalahLockSessions
import com.salahlock.app.service.UsageStatsPollingService
import com.salahlock.app.util.NotificationHelper
import com.salahlock.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

private const val TAG = "SalahLockReceiver"

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = AlarmScheduler.readEvent(intent) ?: return
        val generation = intent.getLongExtra(AlarmScheduler.EXTRA_SCHEDULE_GENERATION, 0L)
        val identity = intent.getStringExtra(AlarmScheduler.EXTRA_REGISTRATION_IDENTITY) ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as SalahLockApplication
                PrayerLifecycleSynchronizer.withLock {
                    val now = Instant.now()
                    if (!event.isDeliverable(now)) return@withLock
                    val registrations = AlarmRegistrations(app)
                    val registered = registrations.get(event.requestCode) ?: return@withLock
                    if (!registered.matches(generation, identity)) return@withLock
                    val config = app.prayerTimesRepository.calculationConfig.first() ?: return@withLock
                    val calcIdentity = scheduleDigest(config.toString())
                    val lockConfig = if (event.lock != null) app.userPreferences.salahLockConfig.first() else SalahLockConfig()
                    val masjid = if (event.lock != null) app.prayerTimesRepository.getLocalJamaatTimes().first() else null
                    if (registrationIdentity(calcIdentity, event, lockConfig, masjid) != identity) return@withLock
                    if (event.type == PrayerEventType.ADHAN) {
                        com.salahlock.app.widget.NiyyahWidgetRefreshWorker.enqueue(context, "prayer_transition")
                    }

                    // Claim before posting a notification so process restarts cannot post it twice.
                    // Sessions have their own persistent idempotency key and can be restored later.
                    val isLock = event.type == PrayerEventType.LOCK_START || event.type == PrayerEventType.LOCK_END
                    if (!isLock) registrations.set(event.requestCode, registered.copy(delivered = true))
                    if (dispatch(app, event, now) && isLock) {
                        registrations.set(event.requestCode, registered.copy(delivered = true))
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Could not handle ${event.type} for ${event.prayer}", error)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun dispatch(app: SalahLockApplication, event: ScheduledPrayerEvent, now: Instant): Boolean {
        val prefs = app.userPreferences
        val date = event.date.toString()
        val prayer = event.prayer
        if (event.type != PrayerEventType.LOCK_END && now.toEpochMilli() < prefs.pauseUntil.first()) return true
        return when (event.type) {
            PrayerEventType.ADHAN -> {
                if (prefs.notificationsEnabled.first() && prefs.adhanEnabled.first()) {
                    NotificationHelper.showAdhanNotification(app, prayer)
                }
                true
            }
            PrayerEventType.PRAYER_ENDING_REMINDER, PrayerEventType.MISSED_PRAYER -> {
                if (event.type == PrayerEventType.PRAYER_ENDING_REMINDER &&
                    prefs.salahLockConfig.first().endingReminderMinutes != Duration.between(event.at, event.validUntil).toMinutes().toInt()
                ) return true
                if (prefs.notificationsEnabled.first() &&
                    app.database.prayerRecordDao().getRecord(OwnerIds.LOCAL, date, prayer.name)?.verified != true
                ) {
                    if (event.type == PrayerEventType.MISSED_PRAYER) {
                        NotificationHelper.showMissedPrayerReminder(app, prayer)
                    } else {
                        val remaining = Duration.between(now, event.validUntil)
                        val minutes = ((remaining.seconds + 59) / 60).toInt().coerceAtLeast(1)
                        NotificationHelper.showPrayerEndingReminder(app, prayer, minutes)
                    }
                }
                true
            }
            PrayerEventType.LOCK_START -> {
                val lock = event.lock ?: return false
                if (!prefs.isPrayerLockEnabled(prayer).first() ||
                    !PermissionHelper.hasCriticalPermissions(app)
                ) return true
                if (app.database.prayerRecordDao().getRecord(OwnerIds.LOCAL, date, prayer.name)?.verified == true ||
                    app.database.emergencyOverrideDao().countForPrayer(OwnerIds.LOCAL, date, prayer.name) > 0
                ) {
                    SalahLockSessions.release(app, prayer, event.date)
                    return true
                }

                if (!SalahLockSessions.start(app, lock, Instant.now())) return false
                try {
                    app.startForegroundService(Intent(app, UsageStatsPollingService::class.java))
                } catch (error: IllegalStateException) {
                    Log.w(TAG, "Android deferred foreground Salah Lock startup", error)
                    return UsageStatsPollingService.isRunning
                }
                true
            }
            PrayerEventType.LOCK_END -> {
                SalahLockSessions.expire(app, now)
                true
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            (context.applicationContext as SalahLockApplication)
                .prayerAlarmCoordinator.requestRefresh("device_booted")
            com.salahlock.app.widget.NiyyahWidgetRefreshWorker.schedulePeriodicIfWidgets(context)
            com.salahlock.app.widget.NiyyahWidgetRefreshWorker.enqueue(context, "device_booted")
        }
    }
}

class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            (context.applicationContext as SalahLockApplication)
                .prayerAlarmCoordinator.requestRefresh("application_updated")
            com.salahlock.app.widget.NiyyahWidgetRefreshWorker.enqueue(context, "application_updated")
        }
    }
}

class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val action = intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED ->
                (context.applicationContext as SalahLockApplication)
                    .prayerAlarmCoordinator.requestRefresh(action)
        }
    }
}
