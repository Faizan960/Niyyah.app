package com.salahlock.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.salahlock.app.MainActivity
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.receiver.PrayerAlarmReceiver
import java.time.Instant
import java.time.LocalDate

object AlarmScheduler {
    const val EXTRA_PRAYER_NAME = "prayer_name"
    const val EXTRA_SCHEDULE_GENERATION = "schedule_generation"
    const val EXTRA_PRAYER_DATE = "prayer_date"
    const val EXTRA_PRAYER_START_MS = "prayer_start_ms"
    const val EXTRA_LOCK_START_MS = "lock_start_ms"
    const val EXTRA_LOCK_END_MS = "lock_end_ms"
    const val EXTRA_REGISTRATION_IDENTITY = "registration_identity"
    private const val EXTRA_TYPE = "prayer_event_type"
    private const val EXTRA_TRIGGER_AT_MS = "trigger_at_ms"
    private const val EXTRA_VALID_UNTIL_MS = "valid_until_ms"
    private const val EXTRA_JAMAAT_MS = "jamaat_ms"

    internal fun schedule(context: Context, event: ScheduledPrayerEvent, registration: AlarmRegistration, trigger: Instant = event.at) {
        val manager = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(EXTRA_TYPE, event.type.name)
            putExtra(EXTRA_PRAYER_NAME, event.prayer.name)
            putExtra(EXTRA_PRAYER_DATE, event.date.toString())
            putExtra(EXTRA_SCHEDULE_GENERATION, registration.generation)
            putExtra(EXTRA_REGISTRATION_IDENTITY, registration.identity)
            putExtra(EXTRA_TRIGGER_AT_MS, event.at.toEpochMilli())
            putExtra(EXTRA_VALID_UNTIL_MS, event.validUntil.toEpochMilli())
            event.lock?.let { lock ->
                putExtra(EXTRA_PRAYER_START_MS, lock.prayerStart.toEpochMilli())
                putExtra(EXTRA_LOCK_START_MS, lock.start.toEpochMilli())
                putExtra(EXTRA_LOCK_END_MS, lock.end.toEpochMilli())
                lock.jamaat?.let { putExtra(EXTRA_JAMAAT_MS, it.toEpochMilli()) }
            }
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context, event.requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val triggerAt = trigger.toEpochMilli()
        try {
            if (event.type == PrayerEventType.ADHAN || event.type == PrayerEventType.LOCK_START) {
                val showSchedule = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
                )
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showSchedule), pendingIntent)
            } else {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (_: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun readEvent(intent: Intent): ScheduledPrayerEvent? = runCatching {
        val type = PrayerEventType.valueOf(requireNotNull(intent.getStringExtra(EXTRA_TYPE)))
        val prayer = PrayerName.valueOf(requireNotNull(intent.getStringExtra(EXTRA_PRAYER_NAME)))
        require(prayer != PrayerName.SUNRISE)
        val date = LocalDate.parse(requireNotNull(intent.getStringExtra(EXTRA_PRAYER_DATE)))
        val trigger = intent.requiredInstant(EXTRA_TRIGGER_AT_MS)
        val validUntil = intent.requiredInstant(EXTRA_VALID_UNTIL_MS)
        val lock = if (type == PrayerEventType.LOCK_START || type == PrayerEventType.LOCK_END) {
            SalahLockSchedule(
                prayer, date,
                intent.requiredInstant(EXTRA_LOCK_START_MS),
                intent.requiredInstant(EXTRA_LOCK_END_MS),
                if (intent.hasExtra(EXTRA_JAMAAT_MS)) intent.requiredInstant(EXTRA_JAMAAT_MS) else null,
                intent.requiredInstant(EXTRA_PRAYER_START_MS),
            )
        } else null
        ScheduledPrayerEvent(type, prayer, date, trigger, validUntil, lock)
    }.getOrNull()

    private fun Intent.requiredInstant(key: String): Instant {
        require(hasExtra(key))
        return Instant.ofEpochMilli(getLongExtra(key, 0L))
    }

    internal fun buildRequestCode(prayer: PrayerName, date: LocalDate, type: PrayerEventType): Int =
        8 * legacyRequestCode(prayer, date) + type.ordinal

    private fun legacyRequestCode(prayer: PrayerName, date: LocalDate): Int =
        (date.year * 366 + date.dayOfYear) * PrayerName.entries.size + prayer.ordinal

    fun cancel(context: Context, requestCode: Int) {
        cancel(context, requestCode, Intent(context, PrayerAlarmReceiver::class.java))
    }

    fun cancelLegacy(context: Context) {
        val today = LocalDate.now()
        val oldReminder = Intent().setClassName(context, "com.salahlock.app.receiver.MissedPrayerReminderReceiver")
        for (offset in -2L..32L) {
            val date = today.plusDays(offset)
            for (prayer in PrayerName.entries) {
                val requestCode = legacyRequestCode(prayer, date)
                cancel(context, requestCode)
                cancel(context, requestCode, oldReminder)
            }
        }
    }

    private fun cancel(context: Context, requestCode: Int, intent: Intent) {
        val pending = PendingIntent.getBroadcast(
            context, requestCode, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(pending)
        pending.cancel()
    }
}
