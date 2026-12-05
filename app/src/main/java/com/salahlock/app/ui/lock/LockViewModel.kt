package com.salahlock.app.ui.lock

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.model.PrayerWindow
import com.salahlock.app.service.SalahLockSessions
import com.salahlock.app.data.repository.OverrideReason
import com.salahlock.app.data.repository.OverrideResult
import com.salahlock.app.data.repository.PrayerCompletionResult
import com.salahlock.app.data.repository.StreakRepository
import com.salahlock.app.verification.SwipeVerificationReducer
import com.salahlock.app.verification.SwipeVerificationState
import com.salahlock.app.verification.VerificationHapticEvent
import com.salahlock.app.verification.VerificationHapticKind
import com.salahlock.app.verification.VerificationMethod
import com.salahlock.app.verification.VerificationMethod.Companion.fromString
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

enum class VerificationSubmissionState { IDLE, SUBMITTING, SUCCESS, ERROR, CANCELLED }

data class LockUiState(
    val prayer: PrayerName = PrayerName.FAJR,
    val lockEndMs: Long = 0L,
    val prayerDate: LocalDate? = null,
    val prayerWindow: PrayerWindow? = null,
    val prayerWindowLoaded: Boolean = false,
    val isLockOverlay: Boolean = false,
    val isLockSessionPresent: Boolean = true,
    val showOverrideSheet: Boolean = false,
    val currentTimeMs: Long = System.currentTimeMillis(),
    // Sprint E — verification preferences (loaded from UserPreferences)
    val verificationMethod: VerificationMethod = VerificationMethod.SWIPE,
    val confirmCount: Int = 3,
    val reminderQuran: Boolean = true,
    val reminderHadith: Boolean = true,
    val reminderReflection: Boolean = true,
    val swipeVerification: SwipeVerificationState = SwipeVerificationReducer.initial(PrayerName.FAJR),
    val submissionState: VerificationSubmissionState = VerificationSubmissionState.IDLE,
    val submissionError: String? = null,
    val sessionInitialized: Boolean = false,
    val verificationPreferencesLoaded: Boolean = false,
    val verificationSessionStarted: Boolean = false,
    val pendingHapticEvents: List<VerificationHapticEvent> = emptyList(),
    val hapticEventSequence: Long = 0L,
) {
    val verificationAvailable: Boolean get() = prayerWindow?.contains(Instant.ofEpochMilli(currentTimeMs)) == true
}

class LockViewModel internal constructor(
    private val app: SalahLockApplication,
    private val clock: Clock,
    private val calculationConfig: Flow<PrayerCalculationConfig?>,
    private val streakRepository: StreakRepository,
) : AndroidViewModel(app) {
    constructor(application: Application) : this(application as SalahLockApplication)

    private constructor(app: SalahLockApplication) : this(
        app, Clock.systemUTC(), app.prayerTimesRepository.calculationConfig, app.streakRepository,
    )

    private val _state = MutableStateFlow(LockUiState(currentTimeMs = clock.millis()))
    val state: StateFlow<LockUiState> = _state.asStateFlow()

    private var sessionRequest: Pair<PrayerName, LocalDate?>? = null
    private var windowJob: Job? = null

    init {
        observeVerificationPrefs()
        viewModelScope.launch {
            while (isActive) {
                _state.update { it.copy(currentTimeMs = clock.millis()) }
                delay(1000)
            }
        }
        viewModelScope.launch {
            combine(SalahLockSessions.observe(app), app.userPreferences.pauseUntil) { sessions, pauseUntil ->
                sessions to pauseUntil
            }.collect { (sessions, pauseUntil) ->
                _state.update { current ->
                    if (!current.isLockOverlay) return@update current
                    val now = clock.instant()
                    val active = sessions.firstOrNull {
                        it.prayer == current.prayer && it.date == current.prayerDate && it.isActive(now)
                    }
                    current.copy(
                        isLockSessionPresent = active != null && now.toEpochMilli() >= pauseUntil,
                        lockEndMs = active?.end?.toEpochMilli() ?: current.lockEndMs,
                    )
                }
            }
        }
    }

    fun init(prayer: PrayerName, lockEndMs: Long, prayerDate: LocalDate? = null) {
        val request = prayer to prayerDate
        if (sessionRequest == request) return
        sessionRequest = request
        val isOverlay = lockEndMs > 0
        _state.update { current ->
            current.copy(
                prayer = prayer,
                prayerDate = prayerDate,
                lockEndMs = lockEndMs,
                isLockOverlay = isOverlay,
                isLockSessionPresent = !isOverlay || SalahLockSessions.current(app).any {
                    it.date == prayerDate && it.prayer == prayer && it.isActive(clock.instant())
                },
                prayerWindow = null,
                prayerWindowLoaded = false,
                swipeVerification = SwipeVerificationReducer.initial(prayer),
                submissionState = VerificationSubmissionState.IDLE,
                submissionError = null,
                sessionInitialized = true,
                verificationSessionStarted = false,
                pendingHapticEvents = emptyList(),
            )
        }
        windowJob?.cancel()
        windowJob = viewModelScope.launch {
            calculationConfig.collectLatest { config ->
                _state.update { it.copy(prayerWindowLoaded = false, prayerWindow = null) }
                val now = clock.instant()
                val window = config?.let {
                    val today = now.atZone(it.zone).toLocalDate()
                    app.prayerTimesRepository
                        .getSchedule(it, prayerDate ?: today.minusDays(1), prayerDate ?: today)
                        .mapNotNull { daily -> daily.window(prayer) }
                        .let { windows ->
                            if (prayerDate != null) windows.firstOrNull()
                            else windows.firstOrNull { window -> window.contains(now) }
                        }
                }
                _state.update { current ->
                    current.copy(prayerWindow = window, prayerWindowLoaded = true, prayerDate = prayerDate ?: window?.date)
                }
            }
        }
    }

    private fun observeVerificationPrefs() {
        viewModelScope.launch {
            combine(
                app.userPreferences.verificationMethod,
                app.userPreferences.verificationConfirmCount,
                app.userPreferences.reminderQuranEnabled,
                app.userPreferences.reminderHadithEnabled,
                app.userPreferences.reminderReflectionEnabled,
            ) { method, count, quran, hadith, reflection ->
                val vm = fromString(method)
                _state.update { current ->
                    if (current.verificationSessionStarted) {
                        current.copy(verificationPreferencesLoaded = true)
                    } else {
                        current.copy(
                            verificationMethod = vm,
                            confirmCount = count,
                            reminderQuran = quran,
                            reminderHadith = hadith,
                            reminderReflection = reflection,
                            verificationPreferencesLoaded = true,
                        )
                    }
                }
            }.collect {}
        }
    }

    fun showOverrideSheet() {
        _state.update { it.copy(showOverrideSheet = true) }
    }

    fun dismissOverrideSheet() {
        _state.update { it.copy(showOverrideSheet = false) }
    }

    fun startVerificationSession(): Boolean {
        if (!_state.value.verificationPreferencesLoaded || !_state.value.verificationAvailable) return false
        _state.update { current ->
            if (current.submissionState == VerificationSubmissionState.CANCELLED) {
                current.copy(
                    swipeVerification = SwipeVerificationReducer.initial(current.prayer),
                    submissionState = VerificationSubmissionState.IDLE,
                    submissionError = null,
                    verificationSessionStarted = true,
                )
            } else current.copy(verificationSessionStarted = true)
        }
        return true
    }

    /** Advances exactly one swipe stage; the third accepted event starts persistence. */
    fun onSwipeAccepted() {
        var shouldSubmit = false
        _state.update { current ->
            if (current.submissionState in setOf(
                    VerificationSubmissionState.SUBMITTING,
                    VerificationSubmissionState.SUCCESS,
                    VerificationSubmissionState.CANCELLED,
                )
            ) return@update current

            val next = SwipeVerificationReducer.acceptSwipe(current.swipeVerification)
            shouldSubmit = !current.swipeVerification.isSubmitting && next.isSubmitting
            val hapticKind = if (next.completedSwipes > current.swipeVerification.completedSwipes) {
                VerificationHapticKind.forAcceptedSwipe(current.swipeVerification.completedSwipes)
            } else null
            val nextSequence = if (hapticKind != null) current.hapticEventSequence + 1 else current.hapticEventSequence
            current.copy(
                swipeVerification = next,
                submissionState = if (shouldSubmit) VerificationSubmissionState.SUBMITTING else current.submissionState,
                submissionError = null,
                pendingHapticEvents = if (hapticKind != null) {
                    current.pendingHapticEvents + VerificationHapticEvent(nextSequence, hapticKind)
                } else current.pendingHapticEvents,
                hapticEventSequence = nextSequence,
            )
        }
        if (shouldSubmit) persistCurrentPrayer()
    }

    /** Called only after the typed phrase passes its existing validation rules. */
    fun submitVerification() {
        var shouldSubmit = false
        _state.update { current ->
            if (current.submissionState in setOf(
                    VerificationSubmissionState.SUBMITTING,
                    VerificationSubmissionState.SUCCESS,
                    VerificationSubmissionState.CANCELLED,
                )
            ) current else {
                shouldSubmit = true
                current.copy(
                    submissionState = VerificationSubmissionState.SUBMITTING,
                    submissionError = null,
                )
            }
        }
        if (shouldSubmit) persistCurrentPrayer()
    }

    fun retryVerification() {
        var shouldSubmit = false
        _state.update { current ->
            if (current.submissionState != VerificationSubmissionState.ERROR) return@update current
            val swipe = if (current.verificationMethod == VerificationMethod.SWIPE) {
                SwipeVerificationReducer.retrySubmission(current.swipeVerification)
            } else current.swipeVerification
            shouldSubmit = current.verificationMethod != VerificationMethod.SWIPE || swipe.isSubmitting
            current.copy(
                swipeVerification = swipe,
                submissionState = if (shouldSubmit) VerificationSubmissionState.SUBMITTING else current.submissionState,
                submissionError = null,
            )
        }
        if (shouldSubmit) persistCurrentPrayer()
    }

    fun cancelVerification() {
        _state.update { current ->
            if (current.submissionState == VerificationSubmissionState.SUCCESS) current else current.copy(
                swipeVerification = SwipeVerificationReducer.cancel(current.swipeVerification),
                submissionState = VerificationSubmissionState.CANCELLED,
                submissionError = null,
                verificationSessionStarted = false,
                pendingHapticEvents = emptyList(),
            )
        }
    }

    fun consumeHapticEvent(eventId: Long) {
        _state.update { current ->
            current.copy(pendingHapticEvents = current.pendingHapticEvents.filterNot { it.id == eventId })
        }
    }

    private fun persistCurrentPrayer() {
        val submission = _state.value
        val window = submission.prayerWindow
        if (window == null || !window.contains(clock.instant())) {
            _state.update { completionFailed(it, "This prayer window is no longer open for verification.") }
            return
        }
        val prayer = submission.prayer
        val date = window.date
        viewModelScope.launch {
            try {
                val result = streakRepository.recordVerification(
                    date = date.toString(),
                    prayer = prayer,
                )
                if (result != PrayerCompletionResult.INELIGIBLE) {
                    com.salahlock.app.widget.NiyyahWidgetRefreshWorker.enqueue(app, "prayer_verified")
                }
                _state.update { current ->
                    if (current.prayer != prayer || current.prayerDate != date || current.submissionState == VerificationSubmissionState.CANCELLED) {
                        current
                    } else if (result == PrayerCompletionResult.INELIGIBLE) {
                        completionFailed(current, "This prayer is not eligible for verification.")
                    } else {
                        val eventSequence = current.hapticEventSequence + 1
                        current.copy(
                            swipeVerification = SwipeVerificationReducer.submissionSucceeded(current.swipeVerification),
                            submissionState = VerificationSubmissionState.SUCCESS,
                            submissionError = null,
                            pendingHapticEvents = current.pendingHapticEvents + VerificationHapticEvent(
                                id = eventSequence,
                                kind = VerificationHapticKind.SUCCESS,
                            ),
                            hapticEventSequence = eventSequence,
                        )
                    }
                }
                if (result != PrayerCompletionResult.INELIGIBLE) SalahLockSessions.release(app, prayer, date)
            } catch (_: Exception) {
                _state.update { current ->
                    if (current.prayer != prayer || current.prayerDate != date || current.submissionState == VerificationSubmissionState.CANCELLED) current
                    else completionFailed(current, "We couldn't record this Salah. Please try again.")
                }
            }
        }
    }

    private fun completionFailed(current: LockUiState, message: String): LockUiState = current.copy(
        swipeVerification = SwipeVerificationReducer.submissionFailed(current.swipeVerification, message),
        submissionState = VerificationSubmissionState.ERROR,
        submissionError = message,
    )

    /**
     * Appends a device-local emergency event for the currently locked prayer. It never
     * writes prayer completion or streak state.
     */
    suspend fun useOverride(reason: OverrideReason): OverrideResult {
        val current = _state.value
        val date = checkNotNull(current.prayerDate)
        val result = app.overrideRepository.useOverrideForPrayer(
            date = date.toString(),
            prayer = current.prayer,
            reason = reason,
        )
        SalahLockSessions.release(app, current.prayer, date)
        return result
    }
}
