package com.salahlock.app.data.repository

import com.batoulapps.adhan2.CalculationParameters
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.HighLatitudeRule
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerAdjustments
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import com.batoulapps.adhan2.internal.SolarTime
import com.batoulapps.adhan2.model.Rounding
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.IshaEndRule
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerLocation
import com.salahlock.app.data.model.PrayerName
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToLong

internal object NamaazCalculationEngine {
    fun calculate(config: PrayerCalculationConfig, date: LocalDate): DailyPrayers? {
        if (!PrayerLocation.validCoordinates(config.lat, config.lng) ||
            config.adjustments.values.any { it !in PrayerCalculationConfig.ADJUSTMENT_MINUTES }
        ) return null

        val coordinates = Coordinates(config.lat, config.lng)
        val configured = config.method.adhan.parameters
        val method = configured.copy(
            madhab = if (config.madhab == "HANAFI") Madhab.HANAFI else Madhab.SHAFI,
            highLatitudeRule = config.highLatitudeRule.adhan
                ?: HighLatitudeRule.recommendedFor(Coordinates(abs(config.lat), config.lng)),
        )
        val rawMethod = method.copy(methodAdjustments = PrayerAdjustments(), rounding = Rounding.NONE)
        val today = calculateSolarDay(config, date, coordinates, method, rawMethod) ?: return null
        val tomorrow = calculateSolarDay(config, date.plusDays(1), coordinates, method, rawMethod) ?: return null
        val sunrise = Instant.ofEpochMilli(today.raw.sunrise.toEpochMilliseconds())
        val sunset = Instant.ofEpochMilli(today.raw.maghrib.toEpochMilliseconds())
        val rawFajr = Instant.ofEpochMilli(today.raw.fajr.toEpochMilliseconds())
        val tomorrowRawFajr = Instant.ofEpochMilli(tomorrow.raw.fajr.toEpochMilliseconds())
        if (tomorrowRawFajr <= sunset) return null

        fun adjusted(name: PrayerName, time: kotlin.time.Instant): Instant {
            val unadjusted = Instant.ofEpochMilli(time.toEpochMilliseconds())
            // Minute rounding can otherwise make an unadjusted Maghrib precede actual sunset.
            val start = if (name == PrayerName.MAGHRIB) maxOf(unadjusted, sunset) else unadjusted
            return start.plusSeconds(60L * (config.adjustments[name] ?: 0))
        }

        val starts = mapOf(
            PrayerName.FAJR to adjusted(PrayerName.FAJR, today.rounded.fajr),
            PrayerName.SUNRISE to adjusted(PrayerName.SUNRISE, today.rounded.sunrise),
            PrayerName.DHUHR to adjusted(PrayerName.DHUHR, today.rounded.dhuhr),
            PrayerName.ASR to adjusted(PrayerName.ASR, today.rounded.asr),
            PrayerName.MAGHRIB to adjusted(PrayerName.MAGHRIB, today.rounded.maghrib),
            PrayerName.ISHA to adjusted(PrayerName.ISHA, today.rounded.isha),
        )
        val nextFajr = adjusted(PrayerName.FAJR, tomorrow.rounded.fajr)
        if (starts.values.zipWithNext().any { (earlier, later) -> earlier >= later } ||
            starts.getValue(PrayerName.DHUHR) < sunrise ||
            starts.getValue(PrayerName.MAGHRIB) < sunset
        ) return null

        fun local(name: PrayerName) = starts.getValue(name).atZone(config.zone).toLocalDateTime()
        val midnight = sunset.plus(Duration.between(sunset, tomorrowRawFajr).dividedBy(2))
        val ishaStart = starts.getValue(PrayerName.ISHA)
        val customIsha = (config.adjustments[PrayerName.ISHA] ?: 0) != 0
        val customFajr = (config.adjustments[PrayerName.FAJR] ?: 0) != 0
        if ((customIsha || customFajr) && ishaStart >= nextFajr) return null
        if (config.ishaEndRule == IshaEndRule.ISLAMIC_MIDNIGHT &&
            ((customIsha && ishaStart >= midnight) || (customFajr && midnight > nextFajr))
        ) return null

        val prayers = DailyPrayers(
            date = date.toString(),
            fajr = local(PrayerName.FAJR),
            sunrise = local(PrayerName.SUNRISE),
            dhuhr = local(PrayerName.DHUHR),
            asr = local(PrayerName.ASR),
            maghrib = local(PrayerName.MAGHRIB),
            isha = local(PrayerName.ISHA),
            zone = config.zone,
            astronomicalFajr = rawFajr,
            astronomicalSunrise = sunrise,
            astronomicalSunset = sunset,
            islamicMidnight = midnight,
            nextFajrBoundary = nextFajr,
            ishaEndRule = config.ishaEndRule,
            highLatitudeAdjusted = today.twilightAdjusted,
            calculatedStarts = starts,
        )
        // Seasonal twilight estimates can yield an empty Isha interval. Keep the other windows.
        return prayers.takeIf { it.windows.count { window -> window.name != PrayerName.ISHA } == 4 }
    }

    private data class SolarDay(val rounded: PrayerTimes, val raw: PrayerTimes, val twilightAdjusted: Boolean)

    private fun calculateSolarDay(
        config: PrayerCalculationConfig,
        date: LocalDate,
        coordinates: Coordinates,
        method: CalculationParameters,
        rawMethod: CalculationParameters,
    ): SolarDay? {
        // Adhan2's UTC solar transit can belong to an adjacent civil day near the date line.
        val initialTransit = SolarTime(date.components(), coordinates).transit
        if (!initialTransit.isFinite()) return null
        val initialCivilDate = date.utcHour(initialTransit).atZone(config.zone).toLocalDate()
        val workDate = date.plusDays(ChronoUnit.DAYS.between(initialCivilDate, date))
        val components = workDate.components()

        val rounded: PrayerTimes
        val raw: PrayerTimes
        try {
            rounded = PrayerTimes(coordinates, components, method)
            raw = PrayerTimes(coordinates, components, rawMethod)
        } catch (_: IllegalStateException) {
            // Adhan2 cannot derive reliable times when sunrise, sunset, or Asr is unavailable.
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val transitCivilDate = Instant.ofEpochMilli(raw.dhuhr.toEpochMilliseconds())
            .atZone(config.zone).toLocalDate()
        if (transitCivilDate != date) return null

        val solar = SolarTime(components, coordinates)
        fun twilightWasAdjusted(angle: Double, afterTransit: Boolean, actual: kotlin.time.Instant): Boolean {
            val hour = solar.timeForSolarAngle(-angle, afterTransit)
            return !hour.isFinite() ||
                abs(Duration.between(workDate.utcHour(hour), Instant.ofEpochMilli(actual.toEpochMilliseconds())).seconds) > 1
        }
        val twilightAdjusted = twilightWasAdjusted(method.fajrAngle, false, raw.fajr) ||
            (method.ishaInterval == 0 && twilightWasAdjusted(method.ishaAngle, true, raw.isha))
        return SolarDay(rounded, raw, twilightAdjusted)
    }

    private fun LocalDate.components(): DateComponents = DateComponents(year, monthValue, dayOfMonth)

    private fun LocalDate.utcHour(hour: Double): Instant =
        atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds((hour * 3600).roundToLong())
}
