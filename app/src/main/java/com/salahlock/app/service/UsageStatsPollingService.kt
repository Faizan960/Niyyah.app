package com.salahlock.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageStatsManager
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.salahlock.app.MainActivity
import com.salahlock.app.R
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.alarm.AlarmScheduler
import com.salahlock.app.data.db.entity.OwnerIds
import com.salahlock.app.ui.lock.LockOverlayActivity
import com.salahlock.app.util.NotificationHelper
import com.salahlock.app.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

/** Polls UsageStats only while one or more bounded Salah Lock sessions are active. */
class UsageStatsPollingService : Service() {
    companion object {
        const val NOTIFICATION_ID = 1001
        @Volatile var isRunning = false
            private set
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = applicationContext as SalahLockApplication
    private var monitor: Job? = null
    private var blockedPackages: Set<String> = emptySet()
    private var pauseUntilMs = 0L
    private var lastLaunchedOverlayMs = 0L

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        val channel = NotificationChannel(
            NotificationHelper.LOCK_CHANNEL_ID,
            "Prayer Lock Active",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Shown while Niyyah is protecting your prayer time"
            setShowBadge(false)
            enableVibration(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        if (monitor?.isActive != true) {
            monitor = serviceScope.launch {
                blockedPackages = app.blacklistRepository.getBlockedPackages().toSet()
                pauseUntilMs = app.userPreferences.pauseUntil.first()
                launch {
                    app.blacklistRepository.observeBlockedPackages().collect { blockedPackages = it.toSet() }
                }
                launch {
                    app.userPreferences.pauseUntil.collect { pauseUntilMs = it }
                }
                SalahLockSessions.observe(app).distinctUntilChanged().collectLatest { sessions ->
                    val now = Instant.now()
                    if (!PermissionHelper.hasUsageStatsPermission(app)) {
                        stopSelf()
                        return@collectLatest
                    }
                    if (sessions.any { !it.isActive(now) }) {
                        SalahLockSessions.expire(app, now)
                    }
                    val active = sessions.filter { session ->
                        if (!session.isActive(now)) return@filter false
                        val satisfied = protectionSatisfied(session)
                        if (satisfied) SalahLockSessions.release(app, session.prayer, session.date)
                        !satisfied
                    }
                    if (active.isEmpty()) {
                        delay(500)
                        stopSelf()
                        return@collectLatest
                    }

                    coroutineScope {
                        for (session in active) launch { watchPrayerCompletion(session) }
                        while (isActive) {
                            if (!PermissionHelper.hasUsageStatsPermission(app)) {
                                stopSelf()
                                break
                            }
                            val tick = Instant.now()
                            val selected = active.filter { it.isActive(tick) }.minWithOrNull(
                                compareBy({ it.prayerStart > tick }, { it.end }, { it.start }),
                            )
                            if (selected == null) {
                                SalahLockSessions.expire(app, tick)
                                break
                            }
                            if (active.any { !it.isActive(tick) }) SalahLockSessions.expire(app, tick)
                            if (tick.toEpochMilli() >= pauseUntilMs) checkForegroundApp(selected, tick.toEpochMilli())
                            delay(500)
                        }
                    }
                }
            }
        }
        return START_STICKY
    }

    private suspend fun protectionSatisfied(session: SalahLockSessions.Session): Boolean {
        val date = session.date.toString()
        val prayer = session.prayer.name
        return app.database.prayerRecordDao().getRecord(OwnerIds.LOCAL, date, prayer)?.verified == true ||
            app.database.emergencyOverrideDao().countForPrayer(OwnerIds.LOCAL, date, prayer) > 0
    }

    private suspend fun watchPrayerCompletion(session: SalahLockSessions.Session) {
        val date = session.date.toString()
        val prayer = session.prayer.name
        combine(
            app.database.prayerRecordDao().observeRecordsForDate(OwnerIds.LOCAL, date),
            app.database.emergencyOverrideDao().observeCountForPrayer(OwnerIds.LOCAL, date, prayer),
        ) { records, overrides -> records.any { it.prayerName == prayer && it.verified } || overrides > 0 }
            .first { it }
        SalahLockSessions.release(app, session.prayer, session.date)
    }

    private suspend fun checkForegroundApp(session: SalahLockSessions.Session, now: Long) {
        if (!getSystemService(PowerManager::class.java).isInteractive || now - lastLaunchedOverlayMs < 1000L) return

        val usageStats = getSystemService(UsageStatsManager::class.java)
        // MIUI can lag its foreground timestamp by several seconds.
        val since = now - 7000L
        val foregroundPackage = withContext(Dispatchers.IO) {
            usageStats.queryUsageStats(UsageStatsManager.INTERVAL_BEST, since, now)
                .filter { it.lastTimeUsed > since }
                .maxByOrNull { it.lastTimeUsed }?.packageName
        } ?: return

        if (System.currentTimeMillis() < pauseUntilMs || !session.isActive(Instant.now())) return
        if (foregroundPackage == packageName || foregroundPackage == "android" || foregroundPackage == "com.android.systemui") return
        if (foregroundPackage !in blockedPackages) return
        lastLaunchedOverlayMs = now
        val intent = Intent(this, LockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            putExtra(AlarmScheduler.EXTRA_PRAYER_NAME, session.prayer.name)
            putExtra(AlarmScheduler.EXTRA_PRAYER_DATE, session.date.toString())
            putExtra(AlarmScheduler.EXTRA_PRAYER_START_MS, session.prayerStart.toEpochMilli())
            putExtra(AlarmScheduler.EXTRA_LOCK_END_MS, session.end.toEpochMilli())
        }
        try {
            startActivity(intent)
        } catch (error: SecurityException) {
            Log.w("UsageStatsPollingService", "Lock overlay permission unavailable", error)
        }
    }

    private fun buildNotification(): android.app.Notification {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, NotificationHelper.LOCK_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_salahlock_notification)
            .setContentTitle("Salah Lock active")
            .setContentText("Selected apps are now locked for Salah.")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(tap)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
