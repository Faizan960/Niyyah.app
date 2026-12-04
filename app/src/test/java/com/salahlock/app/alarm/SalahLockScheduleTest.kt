package com.salahlock.app.alarm

import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.model.PrayerEndingRule
import com.salahlock.app.data.model.PrayerWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class SalahLockScheduleTest {
    private val date = LocalDate.of(2026, 12, 3)
    private val daily = DailyPrayers(
        date = date.toString(),
        fajr = date.atTime(5, 0),
        sunrise = date.atTime(6, 30),
        dhuhr = date.atTime(12, 30),
        asr = date.atTime(16, 30),
        maghrib = date.atTime(18, 0),
        isha = date.atTime(23, 50),
        zone = ZoneOffset.UTC,
        nextFajrBoundary = date.plusDays(1).atTime(5, 0).toInstant(ZoneOffset.UTC),
    )
    private val mosque = LocalMasjidEntity(asr = "16:45", isha = "00:02")

    @Test
    fun preparationChangesOnlyTriggerWhileDurationIsMeasuredFromJamaat() {
        for (preparation in listOf(5, 10, 15)) {
            for (duration in listOf(15, 30, 45, 60)) {
                val plan = SalahLockSchedule.forPrayer(
                    daily, PrayerName.ASR, mosque,
                    SalahLockConfig(LockTriggerMode.BEFORE_JAMAAT, preparation, duration),
                )!!
                val jamaat = Instant.parse("2026-12-03T16:45:00Z")
                assertEquals(jamaat.minusSeconds(preparation * 60L), plan.start)
                assertEquals(jamaat.plusSeconds(duration * 60L), plan.end)
            }
        }
    }

    @Test
    fun invalidOrMissingJamaatFallsBackAndDisabledPrayerDoesNotLock() {
        val config = SalahLockConfig(LockTriggerMode.BEFORE_JAMAAT)
        val invalid = mosque.copy(asr = "18:00")
        assertEquals(
            daily.startInstant(PrayerName.ASR),
            SalahLockSchedule.forPrayer(daily, PrayerName.ASR, invalid, config)?.start,
        )
        assertNull(SalahLockSchedule.forPrayer(daily, PrayerName.ASR, null, config)?.jamaat)
        assertNull(SalahLockSchedule.forPrayer(daily, PrayerName.ASR, mosque, config.copy(enabledPrayers = emptySet())))
    }

    @Test
    fun overnightJamaatUsesOriginalPrayerDateAndExactDeadline() {
        val plan = SalahLockSchedule.forPrayer(
            daily, PrayerName.ISHA, mosque, SalahLockConfig(LockTriggerMode.BEFORE_JAMAAT),
        )!!
        assertEquals(date, plan.date)
        assertEquals(Instant.parse("2026-12-03T23:52:00Z"), plan.start)
        assertEquals(Instant.parse("2026-12-04T00:32:00Z"), plan.end)
        assertTrue(plan.contains(plan.start))
        assertFalse(plan.contains(plan.end))
    }

    @Test
    fun adhanIdentityDoesNotChangeWithPreparationWhileLockIdentityDoes() {
        val first = AlarmSchedulePlanner.events(
            listOf(daily), mosque, SalahLockConfig(LockTriggerMode.BEFORE_JAMAAT, 5),
        ).filter { it.prayer == PrayerName.ASR }.associateBy { it.type }
        val second = AlarmSchedulePlanner.events(
            listOf(daily), mosque, SalahLockConfig(LockTriggerMode.BEFORE_JAMAAT, 10),
        ).filter { it.prayer == PrayerName.ASR }.associateBy { it.type }

        val adhan = first.getValue(PrayerEventType.ADHAN)
        val lock = first.getValue(PrayerEventType.LOCK_START)
        assertEquals(adhan, second.getValue(PrayerEventType.ADHAN))
        assertEquals(daily.startInstant(PrayerName.ASR), adhan.at)
        assertNotEquals(lock, second.getValue(PrayerEventType.LOCK_START))
        assertNotEquals(adhan.requestCode, lock.requestCode)
    }

    @Test
    fun jamaatUsesLegacyHoursAndRejectsWallTimesInTheSpringForwardGap() {
        val timezone = ZoneId.of("America/New_York")
        val night = LocalDate.of(2026, 3, 7)
        val window = PrayerWindow(
            PrayerName.ISHA, night,
            night.atTime(23, 30).atZone(timezone).toInstant(),
            night.plusDays(1).atTime(5, 0).atZone(timezone).toInstant(),
            timezone, PrayerEndingRule.NEXT_FAJR,
        )
        assertNull(SalahLockSchedule.validJamaat(window, "2:30"))
        assertEquals(
            night.plusDays(1).atTime(3, 30).atZone(timezone).toInstant(),
            SalahLockSchedule.validJamaat(window, "3:30"),
        )
    }

    @Test
    fun unavailableReligiousWindowProducesNoLockOrNotificationEvents() {
        val events = AlarmSchedulePlanner.events(
            listOf(daily.copy(nextFajrBoundary = null)), mosque, SalahLockConfig(),
        )
        assertFalse(events.any { it.prayer == PrayerName.ISHA })
    }
}
