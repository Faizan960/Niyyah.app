package com.salahlock.app.widget

import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

enum class WidgetThemeMode { LIGHT, DARK, AMOLED }

enum class WidgetKind { SALAH_TRACKER, NEXT_PRAYER, AYAH, HADITH }

internal enum class WidgetWidthClass { COMPACT, MEDIUM, WIDE, EXTRA_WIDE, LARGE }
internal enum class WidgetHeightClass { STRIP, COMPACT, STANDARD, EXPANDED, LARGE }
internal enum class WidgetLayoutVariant { COMPACT, STRIP, MEDIUM, STANDARD, FULL_WIDTH, EXPANDED, LARGE }

internal data class WidgetBounds(
    val widthDp: Int,
    val heightDp: Int,
) {
    val widthClass: WidgetWidthClass = when (widthDp) {
        in 0..179 -> WidgetWidthClass.COMPACT
        in 180..249 -> WidgetWidthClass.MEDIUM
        in 250..319 -> WidgetWidthClass.WIDE
        in 320..399 -> WidgetWidthClass.EXTRA_WIDE
        else -> WidgetWidthClass.LARGE
    }
    val heightClass: WidgetHeightClass = when (heightDp) {
        in 0..79 -> WidgetHeightClass.STRIP
        in 80..139 -> WidgetHeightClass.COMPACT
        in 140..209 -> WidgetHeightClass.STANDARD
        in 210..299 -> WidgetHeightClass.EXPANDED
        else -> WidgetHeightClass.LARGE
    }
}

/** Selects a composition from the actual allocated width and height, never a grid-count assumption. */
internal fun widgetLayoutFor(kind: WidgetKind, bounds: WidgetBounds): WidgetLayoutVariant = when (kind) {
    WidgetKind.NEXT_PRAYER -> when {
        bounds.widthClass == WidgetWidthClass.COMPACT && bounds.heightClass != WidgetHeightClass.STRIP -> WidgetLayoutVariant.COMPACT
        bounds.heightClass >= WidgetHeightClass.EXPANDED -> WidgetLayoutVariant.EXPANDED
        bounds.widthClass == WidgetWidthClass.MEDIUM -> WidgetLayoutVariant.MEDIUM
        bounds.widthClass >= WidgetWidthClass.EXTRA_WIDE -> WidgetLayoutVariant.FULL_WIDTH
        else -> WidgetLayoutVariant.STANDARD
    }
    WidgetKind.SALAH_TRACKER -> when {
        // Some launchers allocate only ~85dp to a visually "2-row" slot. The overview
        // needs more vertical room, so keep this cutoff tied to measured bounds.
        bounds.heightDp <= 100 && bounds.widthDp >= 250 -> WidgetLayoutVariant.STRIP
        bounds.heightClass == WidgetHeightClass.LARGE -> WidgetLayoutVariant.LARGE
        bounds.heightClass == WidgetHeightClass.EXPANDED -> WidgetLayoutVariant.EXPANDED
        bounds.widthClass == WidgetWidthClass.MEDIUM -> WidgetLayoutVariant.MEDIUM
        bounds.widthClass >= WidgetWidthClass.EXTRA_WIDE -> WidgetLayoutVariant.FULL_WIDTH
        else -> WidgetLayoutVariant.STANDARD
    }
    WidgetKind.AYAH -> when {
        bounds.widthClass == WidgetWidthClass.COMPACT && bounds.heightClass <= WidgetHeightClass.COMPACT -> WidgetLayoutVariant.COMPACT
        bounds.heightClass == WidgetHeightClass.LARGE -> WidgetLayoutVariant.LARGE
        bounds.heightClass <= WidgetHeightClass.COMPACT && bounds.widthClass == WidgetWidthClass.MEDIUM -> WidgetLayoutVariant.MEDIUM
        bounds.widthClass >= WidgetWidthClass.EXTRA_WIDE -> WidgetLayoutVariant.FULL_WIDTH
        else -> WidgetLayoutVariant.STANDARD
    }
    WidgetKind.HADITH -> when {
        bounds.heightClass <= WidgetHeightClass.COMPACT -> WidgetLayoutVariant.COMPACT
        bounds.heightClass == WidgetHeightClass.LARGE -> WidgetLayoutVariant.LARGE
        bounds.widthClass >= WidgetWidthClass.EXTRA_WIDE -> WidgetLayoutVariant.FULL_WIDTH
        else -> WidgetLayoutVariant.STANDARD
    }
}

internal fun safeHadithExcerpt(text: String, limit: Int): Pair<String, Boolean> {
    if (text.length <= limit) return text to false
    val cut = text.take(limit).substringBeforeLast(' ').ifBlank { text.take(limit) }
    return "$cut… [Excerpt]" to true
}

internal fun safeAyahTranslation(text: String, limit: Int): Pair<String, Boolean> {
    if (text.length <= limit) return text to false
    val cut = text.take(limit).substringBeforeLast(' ').ifBlank { text.take(limit) }
    return "$cut…" to true
}

enum class TimeOfDayVariant {
    PRE_DAWN,
    MORNING,
    MIDDAY,
    AFTERNOON,
    SUNSET,
    NIGHT,
}

data class WidgetPrayer(
    val name: PrayerName,
    val time: LocalDateTime,
    val completed: Boolean,
    val start: Instant? = null,
)

data class WidgetAyah(
    val arabic: String,
    val translation: String,
    val reference: String,
    val source: String,
    val surahNumber: Int = 0,
    val ayahNumber: Int = 0,
)

data class WidgetHadith(
    val text: String,
    val reference: String,
    val source: String,
    val id: String = "",
)

internal fun WidgetAyah.readerRoute(): String? =
    if (surahNumber > 0 && ayahNumber > 0) "quran_reader/$surahNumber?ayah=$ayahNumber" else null

internal fun WidgetHadith.readerRoute(): String? = id.takeIf(String::isNotBlank)?.let {
    "hadith_reader/single/${java.net.URLEncoder.encode(it, "UTF-8")}"
}

data class NiyyahWidgetState(
    val date: LocalDate,
    val city: String = "",
    val themeMode: WidgetThemeMode = WidgetThemeMode.LIGHT,
    val prayers: List<WidgetPrayer> = emptyList(),
    val nextPrayer: WidgetPrayer? = null,
    val ayah: WidgetAyah? = null,
    val hadith: WidgetHadith? = null,
    val locationMissing: Boolean = false,
    val prayerDataStale: Boolean = false,
    val contentStale: Boolean = false,
    val generatedAtMs: Long = System.currentTimeMillis(),
    val zone: ZoneId = ZoneId.systemDefault(),
) {
    val completedCount: Int get() = prayers.count { it.completed }
}

internal fun dailyIndex(date: LocalDate, size: Int): Int {
    require(size > 0)
    return Math.floorMod(date.toEpochDay(), size.toLong()).toInt()
}

internal fun timeOfDayVariant(
    now: LocalDateTime,
    prayers: DailyPrayers?,
): TimeOfDayVariant {
    if (prayers == null) return fallbackTimeOfDayVariant(now.toLocalTime())
    return when {
        now.isBefore(prayers.fajr) -> TimeOfDayVariant.PRE_DAWN
        now.isBefore(prayers.sunrise) -> TimeOfDayVariant.MORNING
        now.isBefore(prayers.dhuhr) -> TimeOfDayVariant.MIDDAY
        now.isBefore(prayers.asr) -> TimeOfDayVariant.AFTERNOON
        now.isBefore(prayers.maghrib) -> TimeOfDayVariant.SUNSET
        now.isBefore(prayers.isha) -> TimeOfDayVariant.SUNSET
        else -> TimeOfDayVariant.NIGHT
    }
}

internal fun snapshotTimeOfDayVariant(
    now: LocalDateTime,
    prayers: List<WidgetPrayer>,
): TimeOfDayVariant {
    val byName = prayers.associateBy { it.name }
    fun before(name: PrayerName) = byName[name]?.time?.let(now::isBefore) == true
    return when {
        before(PrayerName.FAJR) -> TimeOfDayVariant.PRE_DAWN
        byName[PrayerName.FAJR] == null -> fallbackTimeOfDayVariant(now.toLocalTime())
        now.hour < 8 -> TimeOfDayVariant.MORNING
        before(PrayerName.DHUHR) -> TimeOfDayVariant.MIDDAY
        before(PrayerName.ASR) -> TimeOfDayVariant.AFTERNOON
        before(PrayerName.MAGHRIB) -> TimeOfDayVariant.SUNSET
        before(PrayerName.ISHA) -> TimeOfDayVariant.SUNSET
        else -> TimeOfDayVariant.NIGHT
    }
}

private fun fallbackTimeOfDayVariant(time: LocalTime): TimeOfDayVariant = when {
    time < LocalTime.of(5, 0) -> TimeOfDayVariant.PRE_DAWN
    time < LocalTime.of(8, 0) -> TimeOfDayVariant.MORNING
    time < LocalTime.of(13, 0) -> TimeOfDayVariant.MIDDAY
    time < LocalTime.of(17, 0) -> TimeOfDayVariant.AFTERNOON
    time < LocalTime.of(20, 0) -> TimeOfDayVariant.SUNSET
    else -> TimeOfDayVariant.NIGHT
}
