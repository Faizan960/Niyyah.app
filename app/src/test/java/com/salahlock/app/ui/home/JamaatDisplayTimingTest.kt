package com.salahlock.app.ui.home

import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.ui.masjid.invalidJamaatPrayers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class JamaatDisplayTimingTest {
    private val date = LocalDate.of(2026, 11, 15)
    private val zone = ZoneOffset.UTC
    private val day = DailyPrayers(
        date = date.toString(),
        fajr = date.atTime(5, 40),
        sunrise = date.atTime(6, 40),
        dhuhr = date.atTime(12, 50),
        asr = date.atTime(16, 20),
        maghrib = date.atTime(18, 0),
        isha = date.atTime(19, 30),
        zone = zone,
        nextFajrBoundary = date.plusDays(1).atTime(5, 45).toInstant(zone),
    )
    private val masjid = LocalMasjidEntity(
        masjidName = "Modern Masjid",
        fajr = "6:00",
        dhuhr = "13:00",
        asr = "17:00",
        maghrib = "18:30",
        isha = "00:30",
    )

    @Test
    fun displaysSavedJamaatAtItsOwnTime() {
        val asr = PrayerName.ASR
        assertEquals(
            prayerClock(date.atTime(17, 0).toInstant(zone), zone, date),
            jamaatLabel(masjid, asr, day.window(asr)),
        )
    }

    @Test
    fun findsOvernightJamaatInTheOriginalIshaWindow() {
        val isha = PrayerName.ISHA
        assertEquals(
            prayerClock(date.plusDays(1).atTime(0, 30).toInstant(zone), zone, date),
            jamaatLabel(masjid, isha, day.window(isha)),
        )
        assertEquals(emptyList<PrayerName>(), invalidJamaatPrayers(masjid, day))
    }

    @Test
    fun seasonalMismatchRequiresReviewAndPreservesSavedJamaatTime() {
        val asr = PrayerName.ASR
        val summerAsr = day.copy(asr = date.atTime(17, 12))
        assertEquals(listOf(asr), invalidJamaatPrayers(masjid, summerAsr))
        assertEquals(
            prayerClock(date.atTime(17, 0).toInstant(zone), zone, date),
            jamaatLabel(masjid, asr, summerAsr.window(asr)),
        )
    }

    @Test
    fun blankSavedJamaatDoesNotUseCalculatedStart() {
        assertNull(jamaatLabel(masjid.copy(fajr = ""), PrayerName.FAJR, day.window(PrayerName.FAJR)))
    }
}
