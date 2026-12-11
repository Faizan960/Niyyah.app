package com.salahlock.app.widget

import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class NiyyahWidgetModelsTest {
    private val date = LocalDate.of(2026, 12, 1)
    private val schedule = DailyPrayers(
        date = date.toString(),
        fajr = date.atTime(5, 30),
        sunrise = date.atTime(6, 45),
        dhuhr = date.atTime(12, 20),
        asr = date.atTime(15, 45),
        maghrib = date.atTime(18, 10),
        isha = date.atTime(19, 30),
    )

    @Test
    fun `time variants follow the authoritative schedule`() {
        assertEquals(TimeOfDayVariant.PRE_DAWN, variantAt(4, 0))
        assertEquals(TimeOfDayVariant.MORNING, variantAt(6, 0))
        assertEquals(TimeOfDayVariant.MIDDAY, variantAt(9, 0))
        assertEquals(TimeOfDayVariant.AFTERNOON, variantAt(13, 0))
        assertEquals(TimeOfDayVariant.SUNSET, variantAt(18, 30))
        assertEquals(TimeOfDayVariant.NIGHT, variantAt(20, 0))
    }

    @Test
    fun `completion count includes only verified snapshot entries`() {
        val state = NiyyahWidgetState(
            date = date,
            prayers = PrayerName.entries
                .filterNot { it == PrayerName.SUNRISE }
                .mapIndexed { index, prayer ->
                    WidgetPrayer(prayer, date.atStartOfDay().plusHours(index.toLong()), index < 3)
                },
        )
        assertEquals(3, state.completedCount)
    }

    @Test
    fun `daily selection is stable and wraps`() {
        assertEquals(dailyIndex(date, 17), dailyIndex(date, 17))
        assertEquals(dailyIndex(date, 17), dailyIndex(date.plusDays(17), 17))
    }

    @Test
    fun `daily content routes open the exact reader item`() {
        assertEquals(
            "quran_reader/17?ayah=53",
            WidgetAyah("arabic", "translation", "Al-Isra · 17:53", "source", 17, 53).readerRoute(),
        )
        assertEquals(
            "hadith_reader/single/bukhari-647",
            WidgetHadith("text", "reference", "source", "bukhari-647").readerRoute(),
        )
    }

    @Test
    fun `actual width and height select responsive compositions`() {
        assertEquals(WidgetLayoutVariant.STRIP, widgetLayoutFor(WidgetKind.SALAH_TRACKER, WidgetBounds(320, 58)))
        assertEquals(WidgetLayoutVariant.STRIP, widgetLayoutFor(WidgetKind.SALAH_TRACKER, WidgetBounds(320, 85)))
        assertEquals(WidgetLayoutVariant.STANDARD, widgetLayoutFor(WidgetKind.SALAH_TRACKER, WidgetBounds(280, 120)))
        assertEquals(WidgetLayoutVariant.EXPANDED, widgetLayoutFor(WidgetKind.SALAH_TRACKER, WidgetBounds(400, 240)))
        assertEquals(WidgetLayoutVariant.LARGE, widgetLayoutFor(WidgetKind.SALAH_TRACKER, WidgetBounds(400, 320)))

        assertEquals(WidgetLayoutVariant.COMPACT, widgetLayoutFor(WidgetKind.NEXT_PRAYER, WidgetBounds(176, 176)))
        assertEquals(WidgetLayoutVariant.MEDIUM, widgetLayoutFor(WidgetKind.NEXT_PRAYER, WidgetBounds(220, 120)))
        assertEquals(WidgetLayoutVariant.FULL_WIDTH, widgetLayoutFor(WidgetKind.NEXT_PRAYER, WidgetBounds(420, 120)))
        assertEquals(WidgetLayoutVariant.EXPANDED, widgetLayoutFor(WidgetKind.NEXT_PRAYER, WidgetBounds(420, 240)))

        assertEquals(WidgetLayoutVariant.COMPACT, widgetLayoutFor(WidgetKind.AYAH, WidgetBounds(140, 120)))
        assertEquals(WidgetLayoutVariant.MEDIUM, widgetLayoutFor(WidgetKind.AYAH, WidgetBounds(220, 120)))
        assertEquals(WidgetLayoutVariant.STANDARD, widgetLayoutFor(WidgetKind.AYAH, WidgetBounds(280, 128)))
        assertEquals(WidgetLayoutVariant.STANDARD, widgetLayoutFor(WidgetKind.AYAH, WidgetBounds(280, 190)))
        assertEquals(WidgetLayoutVariant.FULL_WIDTH, widgetLayoutFor(WidgetKind.HADITH, WidgetBounds(420, 190)))
        assertEquals(WidgetLayoutVariant.LARGE, widgetLayoutFor(WidgetKind.HADITH, WidgetBounds(420, 320)))
    }

    @Test
    fun `long hadith is clearly marked as an excerpt at a word boundary`() {
        val (display, excerpted) = safeHadithExcerpt("Actions are judged by intentions and every person receives what they intended", 35)
        assertEquals(true, excerpted)
        assertEquals("Actions are judged by intentions… [Excerpt]", display)
    }

    @Test
    fun `long Ayah translation remains original text and truncates at a word boundary`() {
        val translation = "Say, Invoke those you have claimed besides Him, for they do not possess the ability to remove adversity."
        val (display, excerpted) = safeAyahTranslation(translation, 58)

        assertEquals(true, excerpted)
        assertEquals("Say, Invoke those you have claimed besides Him, for they…", display)
    }

    @Test
    fun `short Ayah translation is never replaced`() {
        val translation = "Indeed, Allah is with the patient."

        assertEquals(translation to false, safeAyahTranslation(translation, 120))
    }

    private fun variantAt(hour: Int, minute: Int): TimeOfDayVariant =
        timeOfDayVariant(LocalDateTime.of(date, java.time.LocalTime.of(hour, minute)), schedule)
}
