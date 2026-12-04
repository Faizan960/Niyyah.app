package com.salahlock.app.data.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

enum class PrayerName(val displayName: String, val arabicName: String) {
    FAJR("Fajr", "الفجر"),
    SUNRISE("Sunrise", "الشروق"),
    DHUHR("Dhuhr", "الظهر"),
    ASR("Asr", "العصر"),
    MAGHRIB("Maghrib", "المغرب"),
    ISHA("Isha", "العشاء"),
}

data class PrayerTime(
    val name: PrayerName,
    val time: LocalDateTime,
)

data class DailyPrayers(
    val date: String, // "2025-06-04"
    val fajr: LocalDateTime,
    val sunrise: LocalDateTime,
    val dhuhr: LocalDateTime,
    val asr: LocalDateTime,
    val maghrib: LocalDateTime,
    val isha: LocalDateTime,
    val zone: ZoneId = ZoneId.systemDefault(),
    val astronomicalFajr: Instant? = null,
    val astronomicalSunrise: Instant? = null,
    val astronomicalSunset: Instant? = null,
    val islamicMidnight: Instant? = null,
    val nextFajrBoundary: Instant? = null,
    val ishaEndRule: IshaEndRule = IshaEndRule.NEXT_FAJR,
    val highLatitudeAdjusted: Boolean = false,
    private val calculatedStarts: Map<PrayerName, Instant> = emptyMap(),
) {
    fun toList(): List<PrayerTime> = listOf(
        PrayerTime(PrayerName.FAJR, fajr),
        PrayerTime(PrayerName.DHUHR, dhuhr),
        PrayerTime(PrayerName.ASR, asr),
        PrayerTime(PrayerName.MAGHRIB, maghrib),
        PrayerTime(PrayerName.ISHA, isha),
    )

    fun toFullList(): List<PrayerTime> = listOf(
        PrayerTime(PrayerName.FAJR, fajr),
        PrayerTime(PrayerName.SUNRISE, sunrise),
        PrayerTime(PrayerName.DHUHR, dhuhr),
        PrayerTime(PrayerName.ASR, asr),
        PrayerTime(PrayerName.MAGHRIB, maghrib),
        PrayerTime(PrayerName.ISHA, isha),
    )

    /**
     * Returns the next upcoming prayer for today.
     * Returns null if all today's prayers have passed (use [nextPrayerWithTomorrow] instead).
     */
    fun nextPrayer(now: LocalDateTime): PrayerTime? =
        nextPrayer(now.atZone(zone).toInstant())

    /**
     * Returns the next upcoming prayer; if all today's prayers have passed,
     * [tomorrowFajr] is returned so the UI always has a "next prayer".
     */
    fun nextPrayerWithTomorrow(now: LocalDateTime, tomorrowFajr: LocalDateTime?): PrayerTime? =
        nextPrayer(now) ?: tomorrowFajr?.let { PrayerTime(PrayerName.FAJR, it) }

    val hasCalculatedStarts: Boolean get() = calculatedStarts.isNotEmpty()

    fun startInstant(name: PrayerName): Instant = calculatedStarts[name]
        ?: toFullList().first { it.name == name }.time.atZone(zone).toInstant()

    val windows: List<PrayerWindow> by lazy {
        val prayerDate = LocalDate.parse(date)
        val fajrEnd = astronomicalSunrise ?: startInstant(PrayerName.SUNRISE)
        val asrEnd = astronomicalSunset ?: startInstant(PrayerName.MAGHRIB)
        val ishaEnd = when (ishaEndRule) {
            IshaEndRule.ISLAMIC_MIDNIGHT -> islamicMidnight
            IshaEndRule.NEXT_FAJR -> nextFajrBoundary
        }
        val ishaBoundary = when (ishaEndRule) {
            IshaEndRule.ISLAMIC_MIDNIGHT -> PrayerEndingRule.ISLAMIC_MIDNIGHT
            IshaEndRule.NEXT_FAJR -> PrayerEndingRule.NEXT_FAJR
        }
        listOf(
            Triple(PrayerName.FAJR, fajrEnd, PrayerEndingRule.SUNRISE),
            Triple(PrayerName.DHUHR, startInstant(PrayerName.ASR), PrayerEndingRule.ASR),
            Triple(PrayerName.ASR, asrEnd, PrayerEndingRule.SUNSET),
            Triple(PrayerName.MAGHRIB, startInstant(PrayerName.ISHA), PrayerEndingRule.ISHA),
            Triple(PrayerName.ISHA, ishaEnd, ishaBoundary),
        ).mapNotNull { (name, end, rule) ->
            val start = startInstant(name)
            end?.takeIf { it > start }?.let { PrayerWindow(name, prayerDate, start, it, zone, rule) }
        }
    }

    fun window(name: PrayerName): PrayerWindow? = windows.firstOrNull { it.name == name }

    fun nextPrayer(now: Instant): PrayerTime? =
        toList().firstOrNull {
            startInstant(it.name) > now && (!hasCalculatedStarts || window(it.name) != null)
        }

    fun currentPrayer(now: Instant): PrayerTime? =
        windows.firstOrNull { it.contains(now) }?.let { active ->
            PrayerTime(active.name, active.start.atZone(zone).toLocalDateTime())
        }

    fun currentPrayer(now: LocalDateTime): PrayerTime? = currentPrayer(now.atZone(zone).toInstant())

    fun isWithinWindow(prayer: PrayerName, now: LocalDateTime): Boolean =
        window(prayer)?.contains(now.atZone(zone).toInstant()) == true
}

data class LockWindowState(
    val isActive: Boolean = false,
    val prayer: PrayerName? = null,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L,
)


data class StreakInfo(
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val rank: SpiritualRank = SpiritualRank.AL_MUBTADI,
)

enum class SpiritualRank(
    val arabicName: String,
    val translation: String,
    val minDays: Int,
    val icon: String,
) {
    AL_MUBTADI("المبتدئ", "The Beginner", 0, "🌱"),
    AL_MUNTAZIM("المنتظم", "The Regular", 7, "🌙"),
    AL_MUWAZZAF("الموظف", "The Committed", 30, "⭐"),
    AL_HAFIZ("الحافظ", "The Guardian", 90, "✨");

    companion object {
        fun fromStreak(days: Int): SpiritualRank =
            values().reversed().firstOrNull { days >= it.minDays } ?: AL_MUBTADI
    }
}
