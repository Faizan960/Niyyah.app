package com.salahlock.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.db.entity.PrayerRecord
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.DailyPrayers
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.alarm.SalahLockConfig
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.StreakInfo
import com.salahlock.app.util.PermissionHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class LockSummary(
    val blockedAppCount: Int = 0,
    val todayBlockedCount: Int = 0,
    val activeProfile: String = "Custom",
    val lastVerificationLabel: String = "None today",
)

data class HomeUiState(
    val todayPrayers: DailyPrayers? = null,
    val yesterdayPrayers: DailyPrayers? = null,
    val tomorrowPrayers: DailyPrayers? = null,
    val calculationConfig: PrayerCalculationConfig? = null,
    val lockConfig: SalahLockConfig? = null,
    val streakInfo: StreakInfo = StreakInfo(),
    val isLockActive: Boolean = false,
    val currentTimeMs: Long = System.currentTimeMillis(),
    val prayerDataLoaded: Boolean = false,
    val cityName: String = "",
    val userName: String = "",
    val today: String = LocalDate.now().toString(),
    val recordsByDate: Map<String, Map<PrayerName, PrayerRecord>> = emptyMap(),
    /** Missing critical permissions (overlay + usage stats) */
    val missingCriticalPermissions: Boolean = false,
    /** Missing battery optimization exemption */
    val batteryOptimizationNeeded: Boolean = false,
    /** Compact lock summary for the home dashboard card */
    val lockSummary: LockSummary = LockSummary(),
    /** Sprint N.3 — lock engine paused until this epoch-millis (0 = not paused) */
    val pauseUntilMs: Long = 0L,
    /** Sprint N.3 — Qibla bearing in whole degrees for the Home dashboard card */
    val qiblaBearing: Int = 0,
    /** SL-004 — Jumma 1 time "HH:mm" for the masjid card (blank = not set) */
    val jummaTime: String = "",
    val localMasjid: LocalMasjidEntity? = null,
) {
    val isPaused: Boolean get() = pauseUntilMs > currentTimeMs
}

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SalahLockApplication

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        observeCityName()
        observeTodayPrayers()
        observeStreak()
        observeTodayRecords()
        tickClock()
        checkLockStatus()
        checkPermissions()
        observeCalculationSettings()
        observeLockSummary()
        observeUserIdentity()
        observeMasjid()
        observePause()
        observeQiblaBearing()
    }

    private fun observePause() {
        viewModelScope.launch {
            app.userPreferences.pauseUntil.collect { until ->
                _uiState.update { it.copy(pauseUntilMs = until) }
            }
        }
        viewModelScope.launch {
            app.userPreferences.jumma1.collect { j ->
                _uiState.update { it.copy(jummaTime = j) }
            }
        }
    }

    private fun observeQiblaBearing() {
        viewModelScope.launch {
            combine(app.userPreferences.userLat, app.userPreferences.userLng) { lat, lng ->
                lat to lng
            }.collect { (lat, lng) ->
                if (lat != 0.0 || lng != 0.0) {
                    val bearing = com.batoulapps.adhan2.Qibla(
                        com.batoulapps.adhan2.Coordinates(lat, lng)
                    ).direction.toInt()
                    _uiState.update { it.copy(qiblaBearing = bearing) }
                }
            }
        }
    }

    // ── Pause SalahLock ───────────────────────────────────────────────────────
    // BM-011: pause *initiation* moved to the Lock Apps tab (BlacklistViewModel).
    // Home only needs to resume, surfaced via the "paused" hairline alert.
    /** Resumes the lock engine immediately. */
    fun resumePause() {
        viewModelScope.launch { app.userPreferences.setPauseUntil(0L) }
    }

    private fun observeMasjid() {
        viewModelScope.launch {
            app.prayerSourceRepository.getLocalMasjid().collect { masjid ->
                _uiState.update { it.copy(localMasjid = masjid) }
            }
        }
    }

    private fun observeCalculationSettings() {
        viewModelScope.launch {
            app.prayerTimesRepository.calculationConfig.collect { config ->
                _uiState.update { it.copy(calculationConfig = config) }
            }
        }
        viewModelScope.launch {
            app.userPreferences.salahLockConfig.collect { config ->
                _uiState.update { it.copy(lockConfig = config) }
            }
        }
    }

    fun timetable(startDate: LocalDate, days: Int) =
        app.prayerTimesRepository.getTimetable(startDate, days)

    private fun observeUserIdentity() {
        // BM-AUTH-001: greeting name comes from the Clerk-backed single auth state.
        viewModelScope.launch {
            app.authRepository.state.collect { state ->
                val name = (state as? com.salahlock.app.auth.AuthState.SignedIn)?.user?.name ?: ""
                _uiState.update { it.copy(userName = name) }
            }
        }
    }

    private fun observeCityName() {
        viewModelScope.launch {
            app.userPreferences.cityName.collect { city ->
                _uiState.update { it.copy(cityName = city) }
            }
        }
    }

    private fun observeTodayPrayers() {
        viewModelScope.launch {
            combine(
                app.prayerTimesRepository.getYesterdayPrayers(),
                app.prayerTimesRepository.getTodayPrayers(),
                app.prayerTimesRepository.getTomorrowPrayers(),
                ::Triple,
            ).collect { (yesterday, today, tomorrow) ->
                _uiState.update {
                    it.copy(
                        yesterdayPrayers = yesterday,
                        todayPrayers = today,
                        tomorrowPrayers = tomorrow,
                        prayerDataLoaded = true,
                    )
                }
            }
        }
    }
    private fun observeStreak() {
        viewModelScope.launch {
            app.streakRepository.observeStreakInfo().collect { info ->
                _uiState.update { it.copy(streakInfo = info) }
            }
        }
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun observeTodayRecords() {
        viewModelScope.launch {
            val owner = com.salahlock.app.data.db.entity.OwnerIds.LOCAL
            val dao = app.database.prayerRecordDao()
            _uiState.map { it.today }.distinctUntilChanged().flatMapLatest { today ->
                val yesterday = LocalDate.parse(today).minusDays(1).toString()
                combine(
                    dao.observeRecordsForDate(owner, yesterday),
                    dao.observeRecordsForDate(owner, today),
                ) { yesterdayRecords, todayRecords ->
                    mapOf(
                        yesterday to yesterdayRecords.associateBy { PrayerName.valueOf(it.prayerName) },
                        today to todayRecords.associateBy { PrayerName.valueOf(it.prayerName) },
                    )
                }
            }.collect { recordsByDate ->
                _uiState.update { it.copy(recordsByDate = recordsByDate) }
            }
        }
    }

    /**
     * SL-021: suspends until the UI is actually collecting [uiState]. HomeScreen
     * collects with collectAsStateWithLifecycle, so subscriptions drop to zero
     * when the app is backgrounded — parking every polling loop here stops all
     * timer work (and its battery cost) while nothing is on screen.
     */
    private suspend fun awaitUiVisible() {
        _uiState.subscriptionCount.first { it > 0 }
    }

    private fun tickClock() {
        viewModelScope.launch {
            while (true) {
                awaitUiVisible()
                _uiState.update { state ->
                    val zone = state.calculationConfig?.zone ?: ZoneId.systemDefault()
                    state.copy(
                        currentTimeMs = System.currentTimeMillis(),
                        today = LocalDate.now(zone).toString(),
                    )
                }
                // SL-002/SL-014: countdowns display seconds, so the shared clock must
                // tick every second — 10s caused visible 00:50→00:30 jumps. This state
                // (currentTimeMs) is the single timer source for all Home countdowns.
                delay(1_000L)
            }
        }
    }

    private fun checkLockStatus() {
        viewModelScope.launch {
            while (true) {
                awaitUiVisible()
                _uiState.update {
                    it.copy(isLockActive = com.salahlock.app.service.UsageStatsPollingService.isRunning)
                }
                delay(5_000L)
            }
        }
    }

    private fun checkPermissions() {
        viewModelScope.launch {
            while (true) {
                awaitUiVisible()
                val ctx = app.applicationContext
                _uiState.update {
                    it.copy(
                        missingCriticalPermissions = !PermissionHelper.hasCriticalPermissions(ctx),
                        batteryOptimizationNeeded = !PermissionHelper.isBatteryOptimizationIgnored(ctx),
                    )
                }
                delay(30_000L) // Check every 30 seconds — infrequent enough not to be expensive
            }
        }
    }

    private fun observeLockSummary() {
        viewModelScope.launch {
            combine(
                app.blacklistRepository.observeBlockedCount(),
                app.blacklistRepository.observeBlockedPackages(),
                app.userPreferences.blockProfile,
            ) { blockedCount, _, profile -> Pair(blockedCount, profile) }
                .collect { (blockedCount, profileName) ->
                    val today = LocalDate.now().toString()
                    // Prayer records are device-local & auth-independent — always read __local__.
                    val owner = com.salahlock.app.data.db.entity.OwnerIds.LOCAL
                    val todayRecords = app.database.prayerRecordDao().getRecordsForDate(owner, today)
                    val verifiedToday = todayRecords.filter { it.verified }
                    val lastVerifiedLabel = if (verifiedToday.isEmpty()) "None today"
                        else "${verifiedToday.last().prayerName.lowercase().replaceFirstChar { it.uppercase() }} verified"
                    _uiState.update {
                        it.copy(
                            lockSummary = LockSummary(
                                blockedAppCount = blockedCount,
                                todayBlockedCount = verifiedToday.size,
                                activeProfile = com.salahlock.app.data.model.BlockProfile.fromName(profileName).displayName,
                                lastVerificationLabel = lastVerifiedLabel,
                            )
                        )
                    }
                }
        }
    }
}
