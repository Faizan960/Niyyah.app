package com.salahlock.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

class PrayerTimePresentationTest {
    @Test
    fun countdownUsesSuppliedInstantsAcrossDaylightSavingJump() {
        val now = Instant.parse("2026-03-29T00:59:42Z")
        val end = Instant.parse("2026-03-29T01:00:25Z")

        assertEquals("00:00:43", formatTimeRemaining(now, end))
    }

    @Test
    fun endingTimeIsExplicitlyLabelledWhenItFallsOnTheNextDate() {
        assertEquals(
            "4:30 AM (+1 day)",
            prayerClock(
                Instant.parse("2026-08-02T03:30:00Z"),
                ZoneId.of("Europe/London"),
                LocalDate.of(2026, 8, 1),
                Locale.US,
            ),
        )
    }
}
