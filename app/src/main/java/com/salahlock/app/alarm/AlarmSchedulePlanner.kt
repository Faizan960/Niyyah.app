package com.salahlock.app.alarm

import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import java.time.Instant
import java.time.LocalDate

enum class PrayerEventType {
    ADHAN, LOCK_START, LOCK_END, PRAYER_ENDING_REMINDER, MISSED_PRAYER,
}

data class ScheduledPrayerEvent(
    val type: PrayerEventType,
    val prayer: PrayerName,
    val date: LocalDate,
    val at: Instant,
    val validUntil: Instant,
    val lock: SalahLockSchedule? = null,
) {
    val requestCode: Int
        get() = AlarmScheduler.buildRequestCode(prayer, date, type)

    fun isDeliverable(now: Instant): Boolean = now >= at && now < validUntil
}

/** Builds prayer notifications and protection events independently from the same schedule. */
object AlarmSchedulePlanner {
    fun events(
        days: List<DailyPrayers>,
        masjid: LocalMasjidEntity?,
        config: SalahLockConfig,
        notificationsEnabled: Boolean = true,
        adhanEnabled: Boolean = true,
    ): List<ScheduledPrayerEvent> = buildList {
        for (daily in days) {
            for (window in daily.windows) {
                val prayer = window.name
                val date = window.date
                val start = window.start
                if (notificationsEnabled && adhanEnabled) {
                    val latest = start.plusSeconds(60 * 60)
                    add(ScheduledPrayerEvent(PrayerEventType.ADHAN, prayer, date, start, minOf(latest, window.end)))
                }
                if (notificationsEnabled) {
                    val end = window.end
                    val minutes = config.endingReminderMinutes
                    if (minutes != null && minutes in listOf(5, 10, 15)) {
                        val reminder = end.minusSeconds(minutes * 60L)
                        if (reminder > start) {
                            add(ScheduledPrayerEvent(PrayerEventType.PRAYER_ENDING_REMINDER, prayer, date, reminder, end))
                        }
                    }
                    add(ScheduledPrayerEvent(PrayerEventType.MISSED_PRAYER, prayer, date, end, end.plusSeconds(60 * 60)))
                }
                SalahLockSchedule.forPrayer(daily, prayer, masjid, config)?.let { lock ->
                    add(ScheduledPrayerEvent(PrayerEventType.LOCK_START, prayer, date, lock.start, lock.end, lock))
                    add(ScheduledPrayerEvent(PrayerEventType.LOCK_END, prayer, date, lock.end, lock.end.plusSeconds(24 * 60 * 60), lock))
                }
            }
        }
    }.distinctBy { it.requestCode }.sortedBy { it.at }
}
