package com.salahlock.app.ui.lock

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salahlock.app.alarm.AlarmScheduler
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.theme.SalahLockTheme
import com.salahlock.app.theme.ThemeMode
import com.salahlock.app.ui.verification.VerificationFlowScreen
import java.time.LocalDate

/**
 * The full-screen lock overlay shown when a blacklisted app is detected.
 *
 * Production verification is handled by [VerificationFlowScreen] (swipe / text).
 */
class LockOverlayActivity : ComponentActivity() {

    private val viewModel: LockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWindowFlags()
        blockBackGesture()
        applyIntentState(intent)
        renderContent()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyIntentState(intent)
    }

    private fun configureWindowFlags() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }
    }

    private fun blockBackGesture() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                android.util.Log.d("LockOverlay", "Back press intercepted — lock active.")
            }
        })
    }

    private fun applyIntentState(intent: Intent) {
        val prayer = runCatching { PrayerName.valueOf(requireNotNull(intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_NAME))) }.getOrNull()
        val date = runCatching { LocalDate.parse(intent.getStringExtra(AlarmScheduler.EXTRA_PRAYER_DATE)) }.getOrNull()
        val lockEndMs = intent.getLongExtra(AlarmScheduler.EXTRA_LOCK_END_MS, 0L)
        if (prayer == null || date == null || lockEndMs <= System.currentTimeMillis()) {
            finish()
            return
        }
        viewModel.init(prayer, lockEndMs, date)
    }

    private fun renderContent() {
        setContent {
            SalahLockTheme(themeMode = ThemeMode.DARK) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                var inVerification by remember(state.prayer, state.prayerDate) { mutableStateOf(false) }
                LaunchedEffect(state.isLockSessionPresent, state.submissionState, inVerification) {
                    if (!state.isLockSessionPresent && !inVerification) finish()
                }

                if (inVerification) {
                    VerificationFlowScreen(
                        prayer = state.prayer,
                        verificationMethod = state.verificationMethod,
                        confirmCount = state.confirmCount,
                        reminderQuran = state.reminderQuran,
                        reminderHadith = state.reminderHadith,
                        reminderReflection = state.reminderReflection,
                        swipeState = state.swipeVerification,
                        submissionState = state.submissionState,
                        submissionError = state.submissionError,
                        hapticEvent = state.pendingHapticEvents.firstOrNull(),
                        onSwipeAccepted = viewModel::onSwipeAccepted,
                        onHapticConsumed = viewModel::consumeHapticEvent,
                        onSubmit = viewModel::submitVerification,
                        onRetry = viewModel::retryVerification,
                        onCompleted = { finish() },
                        onBack = {
                            viewModel.cancelVerification()
                            inVerification = false
                        },
                    )
                } else {
                    LockOverlayScreen(
                        onVerifyPrayer = {
                            if (viewModel.startVerificationSession()) inVerification = true
                        },
                        onOverrideGranted = { finish() },
                        onLockExpired = { finish() },
                        viewModel = viewModel,
                    )
                }
            }
        }
    }
}
