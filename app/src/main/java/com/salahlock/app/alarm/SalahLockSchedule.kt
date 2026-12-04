package com.salahlock.app.alarm

import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.model.PrayerWindow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

enum class LockTriggerMode { CALCULATED_START, BEFORE_JAMAAT }

data class SalahLockConfig(
    val mode: LockTriggerMode = LockTriggerMode.CALCULATED_START,
    val preparationMinutes: Int = 10,
    val durationMinutes: Int = 30,
    val enabledPrayers: Set<PrayerName> = PrayerName.entries.filterNot { it == PrayerName.SUNRISE }.toSet(),
    val endingReminderMinutes: Int? = null,
)

data class SalahLockSchedule(
    val prayer: PrayerName,
    val date: LocalDate,
    val start: Instant,
    val end: Instant,
    val jamaat: Instant?,
    val prayerStart: Instant,
) {
    fun contains(now: Instant): Boolean = now >= start && now < end

    companion object {
        private val jamaatFormat = DateTimeFormatter.ofPattern("H:mm", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT)
        fun forPrayer(
            daily: DailyPrayers,
            prayer: PrayerName,
            masjid: LocalMasjidEntity?,
            config: SalahLockConfig,
        ): SalahLockSchedule? {
            if (prayer == PrayerName.SUNRISE || prayer !in config.enabledPrayers) return null
            val window = daily.window(prayer) ?: return null
            val prayerStart = window.start
            val jamaat = if (config.mode == LockTriggerMode.BEFORE_JAMAAT) {
                validJamaat(window, masjid)
            } else null
            val preparation = config.preparationMinutes.takeIf { it in listOf(5, 10, 15) } ?: 10
            val duration = config.durationMinutes.takeIf { it in listOf(15, 30, 45, 60) } ?: 30
            return SalahLockSchedule(
                prayer = prayer,
                date = window.date,
                start = jamaat?.minusSeconds(preparation * 60L) ?: prayerStart,
                end = (jamaat ?: prayerStart).plusSeconds(duration * 60L),
                jamaat = jamaat,
                prayerStart = prayerStart,
            )
        }

        fun validJamaat(window: PrayerWindow, masjid: LocalMasjidEntity?): Instant? =
            masjid?.savedJamaat(window.name)?.let { validJamaat(window, it) }

        fun validJamaat(window: PrayerWindow, savedTime: String): Instant? {
            val time = runCatching { LocalTime.parse(savedTime.trim(), jamaatFormat) }.getOrNull() ?: return null
            val lastDate = window.end.atZone(window.zone).toLocalDate()
            return sequenceOf(window.date, window.date.plusDays(1))
                .filter { it <= lastDate }
                .flatMap { date ->
                    val local = date.atTime(time)
                    window.zone.rules.getValidOffsets(local).asSequence().map(local::toInstant)
                }
                .firstOrNull(window::contains)
        }
    }
}

fun LocalMasjidEntity.savedJamaat(prayer: PrayerName): String? = when (prayer) {
    PrayerName.FAJR -> fajr
    PrayerName.DHUHR -> dhuhr
    PrayerName.ASR -> asr
    PrayerName.MAGHRIB -> maghrib
    PrayerName.ISHA -> isha
    PrayerName.SUNRISE -> null
}
