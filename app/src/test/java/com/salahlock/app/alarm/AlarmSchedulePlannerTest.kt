package com.salahlock.app.alarm

import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AlarmSchedulePlannerTest {
    private val date = LocalDate.of(2026, 11, 15)

    @Test
    fun repeatedPlanningProducesOneAlarmPerPrayerDateAndType() {
        val tomorrow = date.plusDays(1)
        val original = AlarmSchedulePlanner.events(listOf(prayers(date), prayers(tomorrow)), null, SalahLockConfig())
        val repeated = AlarmSchedulePlanner.events(listOf(prayers(date), prayers(date), prayers(tomorrow)), null, SalahLockConfig())

        assertEquals(original, repeated)
        assertEquals(original.size, original.map { it.requestCode }.distinct().size)
        assertFalse(original.any { it.prayer == PrayerName.SUNRISE })
    }

    @Test
    fun notificationAndLockTogglesActIndependently() {
        val config = SalahLockConfig(endingReminderMinutes = 10)
        val days = listOf(prayers(date))
        val notificationsOnly = AlarmSchedulePlanner.events(days, null, config.copy(enabledPrayers = emptySet()))
        assertEquals(setOf(PrayerEventType.ADHAN, PrayerEventType.PRAYER_ENDING_REMINDER, PrayerEventType.MISSED_PRAYER),
            notificationsOnly.map { it.type }.toSet())

        val locksOnly = AlarmSchedulePlanner.events(days, null, config, notificationsEnabled = false)
        assertEquals(setOf(PrayerEventType.LOCK_START, PrayerEventType.LOCK_END), locksOnly.map { it.type }.toSet())
    }

    @Test
    fun delayedLockStartUsesOriginalDeadlineAndAnExpiredLockIsNeverStarted() {
        val lock = AlarmSchedulePlanner.events(listOf(prayers(date)), null, SalahLockConfig())
            .first { it.type == PrayerEventType.LOCK_START }
        val deadline = lock.at.plusSeconds(30 * 60L)

        assertFalse(lock.isDeliverable(lock.at.minusMillis(1)))
        assertTrue(lock.isDeliverable(lock.at))
        assertTrue(lock.isDeliverable(lock.at.plusSeconds(10 * 60L)))
        assertEquals(deadline, lock.lock?.end)
        assertFalse(lock.isDeliverable(deadline))
        assertFalse(lock.isDeliverable(deadline.plusSeconds(1)))
    }

    @Test
    fun staleAndAlreadyDeliveredRegistrationsAreRejected() {
        val registered = AlarmRegistration(4L, "actual_identity", armed = true)
        assertTrue(registered.matches(4L, "actual_identity"))
        assertFalse(registered.matches(3L, "actual_identity"))
        assertFalse(registered.matches(0L, "actual_identity"))
        assertFalse(registered.matches(4L, "old_identity"))
        assertFalse(registered.copy(delivered = true).matches(4L, "actual_identity"))
    }

    @Test
    fun overlappingEventsKeepIdentityDuringRollingHorizon() {
        val original = AlarmSchedulePlanner.events(
            listOf(prayers(date), prayers(date.plusDays(1))), null, SalahLockConfig(),
        )
        val rolled = AlarmSchedulePlanner.events(
            listOf(prayers(date.plusDays(1)), prayers(date.plusDays(2))), null, SalahLockConfig(),
        )
        val overlapDate = date.plusDays(1)
        assertEquals(original.filter { it.date == overlapDate }, rolled.filter { it.date == overlapDate })
        val event = rolled.first()
        assertNotEquals(registrationIdentity("selected_zone_a", event), registrationIdentity("selected_zone_b", event))
    }

    @Test
    fun timezoneControlsInstantAndReminderFiresBeforeTheReligiousBoundary() {
        val daily = prayers(date, ZoneId.of("Asia/Kolkata"))
        val events = AlarmSchedulePlanner.events(listOf(daily), null, SalahLockConfig(endingReminderMinutes = 10))
            .filter { it.prayer == PrayerName.FAJR }.associateBy { it.type }
        assertEquals(Instant.parse("2026-11-14T23:30:00Z"), events.getValue(PrayerEventType.ADHAN).at)
        assertEquals(Instant.parse("2026-11-15T00:35:00Z"), events.getValue(PrayerEventType.PRAYER_ENDING_REMINDER).at)
        assertEquals(Instant.parse("2026-11-15T00:45:00Z"), events.getValue(PrayerEventType.MISSED_PRAYER).at)
        assertEquals(Instant.parse("2026-11-15T00:00:00Z"), events.getValue(PrayerEventType.LOCK_END).at)
    }

    @Test
    fun editingTheEndReminderKeepsTheAdhanAndLockAlarms() {
        val days = listOf(prayers(date))
        val earlier = AlarmSchedulePlanner.events(days, null, SalahLockConfig(endingReminderMinutes = 15))
        val later = AlarmSchedulePlanner.events(days, null, SalahLockConfig(endingReminderMinutes = 5))
        val isReminder = { event: ScheduledPrayerEvent -> event.type == PrayerEventType.PRAYER_ENDING_REMINDER }
        assertEquals(earlier.filterNot(isReminder), later.filterNot(isReminder))
        assertNotEquals(earlier.filter(isReminder), later.filter(isReminder))
    }

    private fun prayers(day: LocalDate, zone: ZoneId = ZoneId.of("UTC")) = DailyPrayers(
        date = day.toString(),
        fajr = day.atTime(5, 0),
        sunrise = day.atTime(6, 15),
        dhuhr = day.atTime(12, 30),
        asr = day.atTime(15, 30),
        maghrib = day.atTime(18, 0),
        isha = day.atTime(19, 30),
        zone = zone,
        nextFajrBoundary = day.plusDays(1).atTime(5, 0).atZone(zone).toInstant(),
    )
}
