package com.salahlock.app.widget

import android.content.Context
import android.content.res.Configuration
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.db.entity.OwnerIds
import com.salahlock.app.data.db.entity.fullCitation
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.preferences.UserPreferences.ThemePreference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.Instant
import java.time.ZoneId

internal class NiyyahWidgetDataProvider(context: Context) {
    private val app = context.applicationContext as SalahLockApplication
    private val cache = WidgetContentCache(app)

    suspend fun load(now: Instant = Instant.now()): NiyyahWidgetState {
        val repository = app.prayerTimesRepository
        val config = withTimeoutOrNull(DATA_TIMEOUT_MS) { repository.calculationConfig.first() }
        val zone = config?.zone ?: ZoneId.systemDefault()
        val date = now.atZone(zone).toLocalDate()
        val city = withTimeoutOrNull(DATA_TIMEOUT_MS) { app.userPreferences.cityName.first() }.orEmpty()
        val days = config?.let {
            withTimeoutOrNull(DATA_TIMEOUT_MS) { repository.getSchedule(it, date, date.plusDays(1)) }
        }.orEmpty()
        val today = days.firstOrNull { it.date == date.toString() }
        val records = runCatching {
            app.database.prayerRecordDao().getRecordsForDate(OwnerIds.LOCAL, date.toString())
        }.getOrDefault(emptyList())
        val completed = records.filter { it.verified }.mapTo(mutableSetOf()) { it.prayerName }
        val prayers = today?.toList().orEmpty().map { prayer ->
            WidgetPrayer(prayer.name, prayer.time, prayer.name.name in completed)
        }
        val next = days.firstNotNullOfOrNull { day ->
            day.nextPrayer(now)?.let { prayer ->
                WidgetPrayer(
                    name = prayer.name,
                    time = prayer.time,
                    completed = day == today && prayer.name.name in completed,
                    start = day.startInstant(prayer.name),
                )
            }
        }

        val currentAyah = loadAyah(date)
        val currentHadith = loadHadith(date)
        val cachedAyah = cache.readAyah()
        val cachedHadith = cache.readHadith()

        if (currentAyah != null) cache.writeAyah(date, currentAyah)
        if (currentHadith != null) cache.writeHadith(date, currentHadith)

        return NiyyahWidgetState(
            date = date,
            city = city,
            themeMode = resolveTheme(),
            prayers = prayers,
            nextPrayer = next,
            ayah = currentAyah ?: cachedAyah?.value,
            hadith = currentHadith ?: cachedHadith?.value,
            locationMissing = config == null,
            prayerDataStale = today == null,
            zone = zone,
            contentStale = (currentAyah == null && cachedAyah?.date != date) ||
                (currentHadith == null && cachedHadith != null && cachedHadith.date != date),
        )
    }

    private suspend fun loadAyah(date: LocalDate): WidgetAyah? = runCatching {
        val surahs = app.quranRepository.getSurahs()
        val candidates = surahs.flatMap { surah ->
            surah.ayahs.map { ayah -> surah to ayah }
        }
        if (candidates.isEmpty()) return@runCatching null
        val start = dailyIndex(date, candidates.size)
        val selected = (candidates.indices)
            .asSequence()
            .map { candidates[(start + it) % candidates.size] }
            .firstOrNull { (surah, ayah) ->
                ayah.arabic.length in 20..220 && ayah.english.length in 20..260 &&
                    !(ayah.numberInSurah == 1 && surah.number != 1 && surah.number != 9)
            } ?: candidates[start]
        val (surah, ayah) = selected
        WidgetAyah(
            arabic = ayah.arabic.trim(),
            translation = ayah.english.trim(),
            reference = "${surah.transliteration} · ${surah.number}:${ayah.numberInSurah}",
            source = "Al-Quran Cloud · Saheeh International",
            surahNumber = surah.number,
            ayahNumber = ayah.numberInSurah,
        )
    }.getOrNull()

    private suspend fun loadHadith(date: LocalDate): WidgetHadith? = runCatching {
        val topic = app.knowledgeRepository.getHadithsByTopic("Salah", "eng", limit = 100, offset = 0)
        val candidates = topic.ifEmpty {
            app.knowledgeRepository.getHadithsByBook("bukhari", "8", "eng", limit = 100, offset = 0)
        }.filter { it.translationText.isNotBlank() }
        if (candidates.isEmpty()) return@runCatching null
        val start = dailyIndex(date, candidates.size)
        val selected = (candidates.indices)
            .asSequence()
            .map { candidates[(start + it) % candidates.size] }
            .firstOrNull { it.translationText.length in 55..420 }
            ?: candidates[start]
        WidgetHadith(
            text = selected.translationText.trim(),
            reference = selected.fullCitation,
            source = "fawazahmed0 Hadith API",
            id = selected.id,
        )
    }.getOrNull()

    private suspend fun resolveTheme(): WidgetThemeMode {
        val preference = withTimeoutOrNull(DATA_TIMEOUT_MS) { app.userPreferences.themePreference.first() }
            ?: ThemePreference.SYSTEM
        return when (preference) {
            ThemePreference.LIGHT -> WidgetThemeMode.LIGHT
            ThemePreference.DARK -> WidgetThemeMode.DARK
            ThemePreference.AMOLED -> WidgetThemeMode.AMOLED
            ThemePreference.SYSTEM -> {
                val night = app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                if (night == Configuration.UI_MODE_NIGHT_YES) WidgetThemeMode.DARK
                else WidgetThemeMode.LIGHT
            }
        }
    }

    companion object {
        private const val DATA_TIMEOUT_MS = 6_000L
    }
}

private data class CachedContent<T>(val date: LocalDate, val value: T)

private class WidgetContentCache(context: Context) {
    private val prefs = context.getSharedPreferences("niyyah_widget_content", Context.MODE_PRIVATE)

    fun writeAyah(date: LocalDate, ayah: WidgetAyah) = prefs.edit()
        .putString("ayah_date", date.toString())
        .putString("ayah_arabic", ayah.arabic)
        .putString("ayah_translation", ayah.translation)
        .putString("ayah_reference", ayah.reference)
        .putString("ayah_source", ayah.source)
        .putInt("ayah_surah", ayah.surahNumber)
        .putInt("ayah_number", ayah.ayahNumber)
        .apply()

    fun readAyah(): CachedContent<WidgetAyah>? {
        val date = prefs.getString("ayah_date", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val arabic = prefs.getString("ayah_arabic", null) ?: return null
        val translation = prefs.getString("ayah_translation", null) ?: return null
        val reference = prefs.getString("ayah_reference", null) ?: return null
        val source = prefs.getString("ayah_source", null) ?: return null
        return CachedContent(
            date,
            WidgetAyah(
                arabic,
                translation,
                reference,
                source,
                prefs.getInt("ayah_surah", 0),
                prefs.getInt("ayah_number", 0),
            ),
        )
    }

    fun writeHadith(date: LocalDate, hadith: WidgetHadith) = prefs.edit()
        .putString("hadith_date", date.toString())
        .putString("hadith_text", hadith.text)
        .putString("hadith_reference", hadith.reference)
        .putString("hadith_source", hadith.source)
        .putString("hadith_id", hadith.id)
        .apply()

    fun readHadith(): CachedContent<WidgetHadith>? {
        val date = prefs.getString("hadith_date", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: return null
        val text = prefs.getString("hadith_text", null) ?: return null
        val reference = prefs.getString("hadith_reference", null) ?: return null
        val source = prefs.getString("hadith_source", null) ?: return null
        return CachedContent(date, WidgetHadith(text, reference, source, prefs.getString("hadith_id", "").orEmpty()))
    }
}
