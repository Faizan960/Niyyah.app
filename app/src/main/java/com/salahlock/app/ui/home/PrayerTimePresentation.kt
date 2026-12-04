package com.salahlock.app.ui.home

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun prayerClock(
    time: Instant,
    zone: ZoneId,
    prayerDate: LocalDate? = null,
    locale: Locale = Locale.getDefault(),
): String {
    val local = time.atZone(zone)
    val clock = local.format(DateTimeFormatter.ofPattern("h:mm a", locale))
    return when {
        prayerDate == null || local.toLocalDate() == prayerDate -> clock
        local.toLocalDate() == prayerDate.plusDays(1) -> "$clock (+1 day)"
        local.toLocalDate() == prayerDate.minusDays(1) -> "$clock (previous day)"
        else -> local.format(DateTimeFormatter.ofPattern("MMM d, h:mm a", locale))
    }
}

internal fun formatTimeRemaining(now: Instant, target: Instant): String {
    val seconds = Duration.between(now, target).seconds.coerceAtLeast(0)
    return String.format(Locale.getDefault(), "%02d:%02d:%02d", seconds / 3600, seconds % 3600 / 60, seconds % 60)
}
