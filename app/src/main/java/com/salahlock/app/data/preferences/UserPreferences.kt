package com.salahlock.app.data.preferences

import android.content.Context
import com.salahlock.app.alarm.LockTriggerMode
import com.salahlock.app.alarm.SalahLockConfig
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import com.salahlock.app.verification.VerificationMethod
import com.salahlock.app.data.model.IshaEndRule
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerCalculationPreferences
import com.salahlock.app.data.model.PrayerHighLatitudeRule
import com.salahlock.app.data.model.PrayerName
import kotlinx.coroutines.flow.distinctUntilChanged

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "user_prefs")

class UserPreferences(private val context: Context) {

    enum class ThemePreference {
        SYSTEM, LIGHT, DARK, AMOLED
    }

    companion object {
        val KEY_THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val KEY_CALC_METHOD = stringPreferencesKey("calc_method") // AUTO or PrayerCalculationMethod name
        val KEY_MADHAB = stringPreferencesKey("madhab") // AUTO | HANAFI | SHAFI
        private val KEY_ISHA_END_RULE = stringPreferencesKey("isha_end_rule")
        private val KEY_HIGH_LATITUDE_RULE = stringPreferencesKey("high_latitude_rule")
        private val prayerAdjustmentKeys = PrayerName.entries.associateWith {
            intPreferencesKey("prayer_adjustment_" + it.name.lowercase(java.util.Locale.ROOT))
        }
        val KEY_LOCK_DURATION_MIN = intPreferencesKey("lock_duration_min") // 15/30/45/60
        private val KEY_LOCK_TRIGGER_MODE = stringPreferencesKey("lock_trigger_mode")
        private val KEY_JAMAAT_PREPARATION_MIN = intPreferencesKey("jamaat_preparation_min")
        private val KEY_PRAYER_END_REMINDER_MIN = intPreferencesKey("prayer_end_reminder_min")
        val KEY_FAJR_GENTLE_MODE = booleanPreferencesKey("fajr_gentle_mode")
        val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val KEY_EMAIL_NEWSLETTER = booleanPreferencesKey("email_newsletter_enabled")
        val KEY_ADHAN_ENABLED = booleanPreferencesKey("adhan_enabled")
        // Missed prayer reminder delay (minutes)
        val KEY_MISSED_PRAYER_DELAY_MIN = intPreferencesKey("missed_prayer_delay_min")
        // Per-prayer lock enable/disable — all on by default
        val KEY_LOCK_FAJR = booleanPreferencesKey("lock_prayer_fajr")
        val KEY_LOCK_DHUHR = booleanPreferencesKey("lock_prayer_dhuhr")
        val KEY_LOCK_ASR = booleanPreferencesKey("lock_prayer_asr")
        val KEY_LOCK_MAGHRIB = booleanPreferencesKey("lock_prayer_maghrib")
        val KEY_LOCK_ISHA = booleanPreferencesKey("lock_prayer_isha")
        // Active block profile name (MINIMAL | BALANCED | STRICT | CUSTOM)
        val KEY_BLOCK_PROFILE = stringPreferencesKey("block_profile")

        // Sprint E.2 — local backup
        val KEY_LAST_BACKUP_MS = longPreferencesKey("last_backup_ms")
        val KEY_AUTO_BACKUP_FREQ = stringPreferencesKey("auto_backup_frequency")

        // Sprint E.1 — local masjid prayer source
        val KEY_PRAYER_SOURCE = stringPreferencesKey("prayer_source")

        // BM-QURAN-PAGES — Quran reading-mode + page-view display prefs (device-local)
        val KEY_QURAN_READING_MODE = stringPreferencesKey("quran_reading_mode") // SURAH | PAGES
        val KEY_QURAN_PAGE_TRANSLATION = booleanPreferencesKey("quran_page_translation")

        // Sprint E — spiritual accountability verification
        val KEY_VERIFICATION_METHOD = stringPreferencesKey("verification_method")
        val KEY_VERIFICATION_CONFIRM_COUNT = intPreferencesKey("verification_confirm_count")
        val KEY_REMINDER_QURAN = booleanPreferencesKey("reminder_quran_enabled")
        val KEY_REMINDER_HADITH = booleanPreferencesKey("reminder_hadith_enabled")
        val KEY_REMINDER_REFLECTION = booleanPreferencesKey("reminder_reflection_enabled")

        // Sprint N.3 — temporary pause of the lock engine (epoch millis; 0 = not paused)
        val KEY_PAUSE_UNTIL_MS = longPreferencesKey("pause_until_ms")

        // Sprint A.1 — last time the daily interstitial ad was shown (epoch millis)
        val KEY_LAST_INTERSTITIAL_MS = longPreferencesKey("last_interstitial_ms")

        // SL-004 — Local Masjid Jumma (Friday) times, "HH:mm" (blank = not set).
        // Stored in DataStore, NOT Room — avoids a schema migration for display-only data.
        val KEY_JUMMA_1 = stringPreferencesKey("local_masjid_jumma1")
        val KEY_JUMMA_2 = stringPreferencesKey("local_masjid_jumma2")

        // Alarm schedule identity. Generation changes only when the effective
        // calculated schedule changes, so repeated refreshes stay idempotent.
        val KEY_ALARM_SCHEDULE_FINGERPRINT = stringPreferencesKey("alarm_schedule_fingerprint")
        val KEY_ALARM_SCHEDULE_GENERATION = longPreferencesKey("alarm_schedule_generation")
    }

    private val securePreferences = SecurePreferences(context)

    val themePreference: Flow<ThemePreference> = context.dataStore.data
        .map { prefs ->
            val name = prefs[KEY_THEME_PREFERENCE] ?: ThemePreference.SYSTEM.name
            try {
                ThemePreference.valueOf(name)
            } catch (e: Exception) {
                ThemePreference.SYSTEM
            }
        }

    val onboardingDone: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_ONBOARDING_DONE] ?: false }

    val calculationPreferences: Flow<PrayerCalculationPreferences> = context.dataStore.data
        .map { values ->
            PrayerCalculationPreferences(
                calcMethod = values[KEY_CALC_METHOD] ?: "AUTO",
                madhab = values[KEY_MADHAB] ?: "AUTO",
                ishaEndRule = IshaEndRule.entries.firstOrNull { it.name == values[KEY_ISHA_END_RULE] }
                    ?: IshaEndRule.NEXT_FAJR,
                highLatitudeRule = PrayerHighLatitudeRule.entries.firstOrNull {
                    it.name == values[KEY_HIGH_LATITUDE_RULE]
                } ?: PrayerHighLatitudeRule.AUTO,
                adjustments = prayerAdjustmentKeys.mapNotNull { (name, key) ->
                    values[key]?.takeIf { it in PrayerCalculationConfig.ADJUSTMENT_MINUTES && it != 0 }
                        ?.let { name to it }
                }.toMap(),
            )
        }.distinctUntilChanged()

    val calcMethod: Flow<String> = calculationPreferences.map { it.calcMethod }.distinctUntilChanged()

    val madhab: Flow<String> = calculationPreferences.map { it.madhab }.distinctUntilChanged()

    val lockDurationMin: Flow<Int> = context.dataStore.data
        .map { it[KEY_LOCK_DURATION_MIN] ?: 30 }

    val salahLockConfig: Flow<SalahLockConfig> = context.dataStore.data.map { values ->
        SalahLockConfig(
            mode = LockTriggerMode.entries.firstOrNull { it.name == values[KEY_LOCK_TRIGGER_MODE] }
                ?: LockTriggerMode.CALCULATED_START,
            preparationMinutes = values[KEY_JAMAAT_PREPARATION_MIN]?.takeIf { it in setOf(5, 10, 15) } ?: 10,
            durationMinutes = values[KEY_LOCK_DURATION_MIN]?.takeIf { it in setOf(15, 30, 45, 60) } ?: 30,
            enabledPrayers = lockPrayerKeys.filterValues { values[it] ?: true }.keys,
            endingReminderMinutes = values[KEY_PRAYER_END_REMINDER_MIN]?.takeIf { it in setOf(5, 10, 15) },
        )
    }

    suspend fun setSalahLockSchedule(config: SalahLockConfig) {
        val (mode, preparationMinutes, durationMinutes, enabledPrayers) = config
        require(preparationMinutes in setOf(5, 10, 15))
        require(durationMinutes in setOf(15, 30, 45, 60))
        context.dataStore.edit { values ->
            values[KEY_LOCK_TRIGGER_MODE] = mode.name
            values[KEY_JAMAAT_PREPARATION_MIN] = preparationMinutes
            values[KEY_LOCK_DURATION_MIN] = durationMinutes
            lockPrayerKeys.forEach { (prayer, key) -> values[key] = prayer in enabledPrayers }
        }
    }

    suspend fun setPrayerEndingReminder(minutes: Int?) {
        require(minutes == null || minutes in setOf(5, 10, 15))
        context.dataStore.edit { values ->
            if (minutes == null) values.remove(KEY_PRAYER_END_REMINDER_MIN)
            else values[KEY_PRAYER_END_REMINDER_MIN] = minutes
        }
    }

    val fajrGentleMode: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_FAJR_GENTLE_MODE] ?: true }

    // Read directly from SecurePreferences StateFlows
    val userLat: Flow<Double> = securePreferences.userLat
    val userLng: Flow<Double> = securePreferences.userLng
    val cityName: Flow<String> = securePreferences.cityName
    val locationMode: Flow<String> = securePreferences.locationMode
    val prayerLocation = securePreferences.prayerLocation

    val adhanEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_ADHAN_ENABLED] ?: true }

    /** Master switch for announcement/reminder notifications (Settings). */
    val notificationsEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_NOTIFICATIONS_ENABLED] ?: true }

    /** Email newsletter opt-in (Settings). Off by default — never pre-consented. */
    val emailNewsletterEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_EMAIL_NEWSLETTER] ?: false }

    suspend fun setEmailNewsletterEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_EMAIL_NEWSLETTER] = enabled }
    }

    /** Lock engine is paused until this epoch-millis. 0 (or past) = not paused. */
    val pauseUntil: Flow<Long> = context.dataStore.data
        .map { it[KEY_PAUSE_UNTIL_MS] ?: 0L }

    /** Epoch-millis the daily interstitial ad was last shown (0 = never). */
    val lastInterstitialShown: Flow<Long> = context.dataStore.data
        .map { it[KEY_LAST_INTERSTITIAL_MS] ?: 0L }

    /** SL-004 — Jumma (Friday) prayer times for the local masjid. Blank = not set. */
    val jumma1: Flow<String> = context.dataStore.data.map { it[KEY_JUMMA_1] ?: "" }
    val jumma2: Flow<String> = context.dataStore.data.map { it[KEY_JUMMA_2] ?: "" }
    val alarmScheduleGeneration: Flow<Long> = context.dataStore.data
        .map { it[KEY_ALARM_SCHEDULE_GENERATION] ?: 0L }
    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[KEY_THEME_PREFERENCE] = theme.name }
        com.salahlock.app.widget.NiyyahWidgetRefreshWorker.enqueue(context, "theme_changed")
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[KEY_ONBOARDING_DONE] = done }
    }
    suspend fun setCalcMethod(method: String) {
        context.dataStore.edit { it[KEY_CALC_METHOD] = method }
    }
    suspend fun setMadhab(madhab: String) {
        context.dataStore.edit { it[KEY_MADHAB] = madhab }
    }

    suspend fun setIshaEndRule(rule: IshaEndRule) {
        context.dataStore.edit { it[KEY_ISHA_END_RULE] = rule.name }
    }

    suspend fun setHighLatitudeRule(rule: PrayerHighLatitudeRule) {
        context.dataStore.edit { it[KEY_HIGH_LATITUDE_RULE] = rule.name }
    }

    suspend fun setPrayerAdjustments(adjustments: Map<PrayerName, Int>) {
        require(adjustments.values.all { it in PrayerCalculationConfig.ADJUSTMENT_MINUTES })
        context.dataStore.edit { values ->
            prayerAdjustmentKeys.forEach { (name, key) ->
                val adjustment = adjustments[name] ?: 0
                if (adjustment == 0) values.remove(key) else values[key] = adjustment
            }
        }
    }

    suspend fun resetPrayerAdjustments() = setPrayerAdjustments(emptyMap())
    suspend fun setLockDuration(minutes: Int) {
        context.dataStore.edit { it[KEY_LOCK_DURATION_MIN] = minutes }
    }
    suspend fun setFajrGentleMode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_FAJR_GENTLE_MODE] = enabled }
    }
    /** Pause the lock engine until [untilMs] (epoch millis). Pass 0 to resume now. */
    suspend fun setPauseUntil(untilMs: Long) {
        context.dataStore.edit { it[KEY_PAUSE_UNTIL_MS] = untilMs }
    }
    /** Records when the daily interstitial ad was shown. */
    suspend fun setLastInterstitialShown(ms: Long) {
        context.dataStore.edit { it[KEY_LAST_INTERSTITIAL_MS] = ms }
    }
    /** SL-004 — saves Jumma times ("HH:mm", blank clears). */
    suspend fun setJummaTimes(jumma1: String, jumma2: String) {
        context.dataStore.edit {
            it[KEY_JUMMA_1] = jumma1.trim()
            it[KEY_JUMMA_2] = jumma2.trim()
        }
    }
    suspend fun setLocation(
        lat: Double,
        lng: Double,
        city: String,
        mode: String,
        zoneId: String? = null,
        countryCode: String? = null,
        onlyIfGps: Boolean = false,
    ): Boolean = securePreferences.setLocation(lat, lng, city, mode, zoneId, countryCode, onlyIfGps)
    suspend fun setAdhanEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_ADHAN_ENABLED] = enabled }
    }
    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_NOTIFICATIONS_ENABLED] = enabled }
    }

    /**
     * Atomically activates [fingerprint] and returns its stable generation.
     * The generation advances only when actual trigger times/configuration change.
     */
    suspend fun activateAlarmSchedule(
        fingerprint: String,
        isSameGeneration: (String, String) -> Boolean = { previous, current -> previous == current },
    ): Long {
        var activeGeneration = 0L
        context.dataStore.edit { values ->
            val oldFingerprint = values[KEY_ALARM_SCHEDULE_FINGERPRINT]
            val oldGeneration = values[KEY_ALARM_SCHEDULE_GENERATION] ?: 0L
            activeGeneration = if (
                oldFingerprint != null &&
                oldGeneration > 0L &&
                isSameGeneration(oldFingerprint, fingerprint)
            ) {
                oldGeneration
            } else {
                oldGeneration + 1L
            }
            values[KEY_ALARM_SCHEDULE_FINGERPRINT] = fingerprint
            values[KEY_ALARM_SCHEDULE_GENERATION] = activeGeneration
        }
        return activeGeneration
    }

    // --- Per-Prayer Lock Enable/Disable ---
    private val lockPrayerKeys = mapOf(
        com.salahlock.app.data.model.PrayerName.FAJR to KEY_LOCK_FAJR,
        com.salahlock.app.data.model.PrayerName.DHUHR to KEY_LOCK_DHUHR,
        com.salahlock.app.data.model.PrayerName.ASR to KEY_LOCK_ASR,
        com.salahlock.app.data.model.PrayerName.MAGHRIB to KEY_LOCK_MAGHRIB,
        com.salahlock.app.data.model.PrayerName.ISHA to KEY_LOCK_ISHA,
    )
    val lockFajr: Flow<Boolean> = context.dataStore.data.map { it[KEY_LOCK_FAJR] ?: true }
    val lockDhuhr: Flow<Boolean> = context.dataStore.data.map { it[KEY_LOCK_DHUHR] ?: true }
    val lockAsr: Flow<Boolean> = context.dataStore.data.map { it[KEY_LOCK_ASR] ?: true }
    val lockMaghrib: Flow<Boolean> = context.dataStore.data.map { it[KEY_LOCK_MAGHRIB] ?: true }
    val lockIsha: Flow<Boolean> = context.dataStore.data.map { it[KEY_LOCK_ISHA] ?: true }

    fun isPrayerLockEnabled(prayer: com.salahlock.app.data.model.PrayerName): Flow<Boolean> = when (prayer) {
        com.salahlock.app.data.model.PrayerName.FAJR -> lockFajr
        com.salahlock.app.data.model.PrayerName.DHUHR -> lockDhuhr
        com.salahlock.app.data.model.PrayerName.ASR -> lockAsr
        com.salahlock.app.data.model.PrayerName.MAGHRIB -> lockMaghrib
        com.salahlock.app.data.model.PrayerName.ISHA -> lockIsha
        else -> kotlinx.coroutines.flow.flowOf(false)
    }

    suspend fun setPrayerLockEnabled(prayer: com.salahlock.app.data.model.PrayerName, enabled: Boolean) {
        context.dataStore.edit { prefs ->
            val key = when (prayer) {
                com.salahlock.app.data.model.PrayerName.FAJR -> KEY_LOCK_FAJR
                com.salahlock.app.data.model.PrayerName.DHUHR -> KEY_LOCK_DHUHR
                com.salahlock.app.data.model.PrayerName.ASR -> KEY_LOCK_ASR
                com.salahlock.app.data.model.PrayerName.MAGHRIB -> KEY_LOCK_MAGHRIB
                com.salahlock.app.data.model.PrayerName.ISHA -> KEY_LOCK_ISHA
                else -> return@edit
            }
            prefs[key] = enabled
        }
    }

    // --- Block Profile ---
    val blockProfile: Flow<String> = context.dataStore.data.map { it[KEY_BLOCK_PROFILE] ?: "CUSTOM" }

    suspend fun setBlockProfile(profile: String) {
        context.dataStore.edit { it[KEY_BLOCK_PROFILE] = profile }
    }

    // --- Sprint E.2: Local Backup ---
    val lastBackupMs: Flow<Long> = context.dataStore.data.map { it[KEY_LAST_BACKUP_MS] ?: 0L }
    val autoBackupFrequency: Flow<String> = context.dataStore.data.map { it[KEY_AUTO_BACKUP_FREQ] ?: "DISABLED" }

    suspend fun setLastBackupMs(ms: Long) {
        context.dataStore.edit { it[KEY_LAST_BACKUP_MS] = ms }
    }
    suspend fun setAutoBackupFrequency(freq: String) {
        context.dataStore.edit { it[KEY_AUTO_BACKUP_FREQ] = freq }
    }

    // --- Sprint E.1: Prayer Source ---
    val prayerSource: Flow<String> = context.dataStore.data
        .map { it[KEY_PRAYER_SOURCE] ?: "API" }

    suspend fun setPrayerSource(source: String) {
        context.dataStore.edit { it[KEY_PRAYER_SOURCE] = source }
    }

    // --- BM-QURAN-PAGES: Quran reading mode + page translation (device-local) ---
    val quranReadingMode: Flow<String> = context.dataStore.data
        .map { it[KEY_QURAN_READING_MODE] ?: "SURAH" }

    suspend fun setQuranReadingMode(mode: String) {
        context.dataStore.edit { it[KEY_QURAN_READING_MODE] = mode }
    }

    val quranPageTranslation: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_QURAN_PAGE_TRANSLATION] ?: false }

    suspend fun setQuranPageTranslation(enabled: Boolean) {
        context.dataStore.edit { it[KEY_QURAN_PAGE_TRANSLATION] = enabled }
    }

    // --- Sprint E: Verification Preferences ---
    val verificationMethod: Flow<String> = context.dataStore.data
        .map { values ->
            VerificationMethod.resolve(
                persistedValue = values[KEY_VERIFICATION_METHOD],
                onboardingDone = values[KEY_ONBOARDING_DONE] ?: false,
            ).name
        }

    val verificationConfirmCount: Flow<Int> = context.dataStore.data
        .map { it[KEY_VERIFICATION_CONFIRM_COUNT] ?: 3 }

    val reminderQuranEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_REMINDER_QURAN] ?: true }

    val reminderHadithEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_REMINDER_HADITH] ?: true }

    val reminderReflectionEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[KEY_REMINDER_REFLECTION] ?: true }

    suspend fun setVerificationMethod(method: String) {
        context.dataStore.edit { it[KEY_VERIFICATION_METHOD] = method }
    }

    suspend fun setVerificationConfirmCount(count: Int) {
        context.dataStore.edit { it[KEY_VERIFICATION_CONFIRM_COUNT] = count.coerceIn(1, 3) }
    }

    suspend fun setReminderQuranEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_REMINDER_QURAN] = enabled }
    }

    suspend fun setReminderHadithEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_REMINDER_HADITH] = enabled }
    }

    suspend fun setReminderReflectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_REMINDER_REFLECTION] = enabled }
    }

    // --- Hadith Reading Position Persistence ---
    fun getHadithPosition(key: String): Flow<Int> {
        val prefKey = intPreferencesKey("hadith_pos_$key")
        return context.dataStore.data.map { it[prefKey] ?: 0 }
    }

    suspend fun saveHadithPosition(key: String, index: Int) {
        val prefKey = intPreferencesKey("hadith_pos_$key")
        context.dataStore.edit { it[prefKey] = index }
    }
}
