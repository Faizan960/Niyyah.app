package com.salahlock.app.data.repository

import com.salahlock.app.data.model.IshaEndRule
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerCalculationMethod
import com.salahlock.app.data.model.PrayerCalculationPreferences
import com.salahlock.app.data.model.PrayerHighLatitudeRule
import com.salahlock.app.data.model.PrayerLocation
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.model.PrayerWindowStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class NamaazCalculationEngineTest {
    private val india = PrayerCalculationConfig(19.076, 72.8777, ZoneId.of("Asia/Kolkata"))
    private val date = LocalDate.of(2028, 2, 29)

    @Test
    fun boundariesFollowAstronomyAndLeaveSunriseGap() {
        val day = requireNotNull(NamaazCalculationEngine.calculate(india, date))
        val fajr = requireNotNull(day.window(PrayerName.FAJR))
        val asr = requireNotNull(day.window(PrayerName.ASR))
        assertEquals(day.astronomicalSunrise, fajr.end)
        assertEquals(day.astronomicalSunset, asr.end)
        assertEquals(asr.start, day.window(PrayerName.DHUHR)?.end)
        assertEquals(day.window(PrayerName.ISHA)?.start, day.window(PrayerName.MAGHRIB)?.end)
        assertEquals(PrayerWindowStatus.ACTIVE, fajr.status(fajr.start))
        assertEquals(PrayerWindowStatus.ENDED, fajr.status(fajr.end))
        assertEquals(1f, fajr.state(fajr.end, verified = true).progress)
        assertTrue(fajr.state(fajr.end, verified = true).verified)
        assertNull(day.currentPrayer(fajr.end))
    }

    @Test
    fun laterMaghribAndEarlierDisplayedSunriseKeepAstronomicalBoundaries() {
        val normal = requireNotNull(NamaazCalculationEngine.calculate(india, date))
        val adjusted = requireNotNull(NamaazCalculationEngine.calculate(
            india.copy(adjustments = mapOf(PrayerName.MAGHRIB to 3, PrayerName.SUNRISE to -4)),
            date,
        ))
        assertEquals(normal.maghrib.plusMinutes(3), adjusted.maghrib)
        assertEquals(normal.sunrise.minusMinutes(4), adjusted.sunrise)
        assertEquals(normal.window(PrayerName.ASR)?.end, adjusted.window(PrayerName.ASR)?.end)
        assertEquals(normal.window(PrayerName.FAJR)?.end, adjusted.window(PrayerName.FAJR)?.end)
        assertNull(adjusted.currentPrayer(requireNotNull(adjusted.astronomicalSunset)))
    }

    @Test
    fun nextDawnAndIslamicMidnightCrossCalendarDays() {
        val day = requireNotNull(NamaazCalculationEngine.calculate(india, date))
        val tomorrow = requireNotNull(NamaazCalculationEngine.calculate(india, date.plusDays(1)))
        val nextAstronomicalFajr = requireNotNull(tomorrow.astronomicalFajr)
        val sunset = requireNotNull(day.astronomicalSunset)
        val midpoint = sunset.plus(Duration.between(sunset, nextAstronomicalFajr).dividedBy(2))
        val midnightRule = requireNotNull(NamaazCalculationEngine.calculate(
            india.copy(ishaEndRule = IshaEndRule.ISLAMIC_MIDNIGHT),
            date,
        ))
        assertEquals(midpoint, day.islamicMidnight)
        assertEquals(midpoint, midnightRule.window(PrayerName.ISHA)?.end)
        val isha = requireNotNull(day.window(PrayerName.ISHA))
        assertTrue(isha.contains(date.plusDays(1).atTime(1, 0).atZone(india.zone).toInstant()))
        assertEquals(date, isha.date)
        assertEquals(tomorrow.startInstant(PrayerName.FAJR), isha.end)
        assertFalse(isha.contains(isha.end))
    }

    @Test
    fun methodAndMadhabAreIndependentAndStoredOverridesWin() {
        val london = PrayerLocation(51.5072, -0.1276, "London", "MANUAL", "Europe/London", "GB")
        val indianCity = PrayerLocation(india.lat, india.lng, "Mumbai", "GPS", "Asia/Kolkata", "IN")
        assertEquals(india, PrayerCalculationPreferences().resolve(indianCity, ZoneOffset.UTC))
        val autoLondon = PrayerCalculationPreferences().resolve(london, india.zone)
        assertEquals(PrayerCalculationMethod.MWL, autoLondon.method)
        assertEquals("SHAFI", autoLondon.madhab)
        val override = PrayerCalculationPreferences("MAKKAH", "HANAFI").resolve(london, india.zone)
        assertEquals(PrayerCalculationMethod.MAKKAH, override.method)
        assertEquals("HANAFI", override.madhab)
        val hanafi = requireNotNull(NamaazCalculationEngine.calculate(india, date))
        val shafi = requireNotNull(NamaazCalculationEngine.calculate(india.copy(madhab = "SHAFI"), date))
        val isna = requireNotNull(NamaazCalculationEngine.calculate(
            india.copy(method = PrayerCalculationMethod.ISNA),
            date,
        ))
        assertTrue(hanafi.asr > shafi.asr)
        assertEquals(hanafi.fajr, shafi.fajr)
        assertNotEquals(hanafi.fajr, isna.fajr)
        assertEquals(ZoneId.of("Europe/London"), override.zone)
    }

    @Test
    fun daysUseSelectedTimezoneAcrossDstAndTheInternationalDateLine() {
        val london = PrayerCalculationConfig(51.5072, -0.1276, ZoneId.of("Europe/London"))
        val march = LocalDate.of(2028, 3, 25)
        val before = requireNotNull(NamaazCalculationEngine.calculate(london, march))
        val after = requireNotNull(NamaazCalculationEngine.calculate(london, march.plusDays(1)))
        val beforeStart = before.startInstant(PrayerName.DHUHR).atZone(london.zone)
        val afterStart = after.startInstant(PrayerName.DHUHR).atZone(london.zone)
        assertEquals(ZoneOffset.UTC, beforeStart.offset)
        assertEquals(ZoneOffset.ofHours(1), afterStart.offset)
        assertEquals(march.plusDays(1), after.dhuhr.toLocalDate())
        val kiribati = PrayerCalculationConfig(1.8721, -157.4278, ZoneId.of("Pacific/Kiritimati"))
        val newYear = requireNotNull(NamaazCalculationEngine.calculate(kiribati, LocalDate.of(2029, 1, 1)))
        assertEquals(LocalDate.of(2029, 1, 1), newYear.dhuhr.toLocalDate())
        assertEquals(LocalDate.of(2028, 12, 31), newYear.startInstant(PrayerName.DHUHR).atZone(ZoneOffset.UTC).toLocalDate())
    }

    @Test
    fun calculatesAcrossTheLeapDayAndYearEndWithoutNetwork() {
        val london = PrayerCalculationConfig(51.5072, -0.1276, ZoneId.of("Europe/London"))
        val january = LocalDate.of(2028, 1, 1)
        val year = (0L..365L).map { offset ->
            requireNotNull(NamaazCalculationEngine.calculate(london, january.plusDays(offset)))
        }
        assertEquals("2028-02-29", year[59].date)
        assertEquals("2028-12-31", year.last().date)
        val tomorrowFajr = requireNotNull(year.last().nextFajrBoundary)
        assertEquals(LocalDate.of(2029, 1, 1), tomorrowFajr.atZone(london.zone).toLocalDate())
    }

    @Test
    fun handlesAdjustedTwilightAndDoesNotFabricatePolarSunrise() {
        val stockholm = PrayerCalculationConfig(59.3293, 18.0686, ZoneId.of("Europe/Stockholm"))
        val summer = LocalDate.of(2028, 6, 21)
        val seventh = requireNotNull(NamaazCalculationEngine.calculate(
            stockholm.copy(highLatitudeRule = PrayerHighLatitudeRule.ONE_SEVENTH),
            summer,
        ))
        val middle = requireNotNull(NamaazCalculationEngine.calculate(
            stockholm.copy(highLatitudeRule = PrayerHighLatitudeRule.MIDDLE_OF_NIGHT),
            summer,
        ))
        assertTrue(seventh.highLatitudeAdjusted)
        assertNotEquals(seventh.fajr, middle.fajr)
        assertNull(middle.window(PrayerName.ISHA))
        assertNotNull(seventh.window(PrayerName.FAJR))
        val tromso = PrayerCalculationConfig(69.6492, 18.9553, ZoneId.of("Europe/Oslo"))
        assertNull(NamaazCalculationEngine.calculate(tromso, summer))
    }

    @Test
    fun rejectsInvalidCoordinatesAndOverlappingWindows() {
        assertNull(NamaazCalculationEngine.calculate(india.copy(lat = 91.0), date))
        assertNull(NamaazCalculationEngine.calculate(india.copy(lng = Double.NaN), date))
        assertNull(NamaazCalculationEngine.calculate(
            india.copy(adjustments = mapOf(PrayerName.MAGHRIB to -30)),
            date,
        ))
        assertNull(NamaazCalculationEngine.calculate(
            india.copy(adjustments = mapOf(PrayerName.FAJR to 31)),
            date,
        ))
        assertNotNull(NamaazCalculationEngine.calculate(india.copy(lat = 0.0, lng = 0.0, zone = ZoneOffset.UTC), date))
    }
}
