package com.salahlock.app.data.model

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class PrayerEndingRule(val label: String, val explanation: String) {
    SUNRISE("Astronomical sunrise", "Fajr ends at astronomical sunrise. The displayed sunrise time can include calculation offsets."),
    ASR("Asr", "Dhuhr ends at the calculated Asr boundary for your selected school."),
    SUNSET("Astronomical sunset", "Asr ends at astronomical sunset. A later Maghrib start does not extend Asr."),
    ISHA("Isha", "Maghrib ends at the calculated Isha boundary."),
    ISLAMIC_MIDNIGHT("Islamic midnight", "The midpoint from astronomical sunset to the following dawn. Some scholarly interpretations use this as the end of Isha."),
    NEXT_FAJR("Next Fajr", "Some scholarly interpretations permit Isha until the following dawn and distinguish that limit from the preferred time."),
}

enum class PrayerWindowStatus { UPCOMING, ACTIVE, ENDED }

data class PrayerWindow(
    val name: PrayerName,
    val date: LocalDate,
    val start: Instant,
    val end: Instant,
    val zone: ZoneId,
    val endingRule: PrayerEndingRule,
) {
    init {
        require(name != PrayerName.SUNRISE)
        require(start < end)
    }

    fun contains(now: Instant): Boolean = now >= start && now < end

    fun status(now: Instant): PrayerWindowStatus = when {
        now < start -> PrayerWindowStatus.UPCOMING
        now < end -> PrayerWindowStatus.ACTIVE
        else -> PrayerWindowStatus.ENDED
    }

    fun remaining(now: Instant): Duration = Duration.between(now.coerceIn(start, end), end)

    fun elapsed(now: Instant): Duration = Duration.between(start, now.coerceIn(start, end))

    fun progress(now: Instant): Float =
        (elapsed(now).toNanos().toDouble() / Duration.between(start, end).toNanos()).toFloat()

    fun state(now: Instant, verified: Boolean): PrayerWindowState =
        PrayerWindowState(status(now), verified, remaining(now), elapsed(now), progress(now))
}

data class PrayerWindowState(
    val status: PrayerWindowStatus,
    val verified: Boolean,
    val remaining: Duration,
    val elapsed: Duration,
    val progress: Float,
)
