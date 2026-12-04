package com.salahlock.app.ui.verification

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.preferences.UserPreferences.ThemePreference
import com.salahlock.app.theme.SalahLockTheme
import com.salahlock.app.theme.ThemeMode
import com.salahlock.app.ui.lock.LockViewModel
import java.time.LocalDate

/**
 * BM-HOME-PRAYER-UX — voluntary verification launched from Home / Today's Prayers.
 *
 * Hosts the SAME canonical [VerificationFlowScreen] the lock overlay uses (typing /
 * voice, reminder, success), for a specific [PrayerName] passed at launch. On success
 * it records completion through the single ViewModel → StreakRepository → Room authority
 * and returns [RESULT_OK]. There is no second completion path.
 *
 * The prayer is fixed at [onCreate] via [LockViewModel.init] and is never re-inferred
 * from the wall clock during the flow — so verifying "Asr" always records ASR.
 */
class PrayerVerificationActivity : ComponentActivity() {

    private val viewModel: LockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prayer = runCatching {
            PrayerName.valueOf(intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "")
        }.getOrNull()

        if (prayer == null) {
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        val date = intent.getStringExtra(EXTRA_PRAYER_DATE)?.let { value ->
            runCatching { LocalDate.parse(value) }.getOrNull()
        }
        viewModel.init(prayer, lockEndMs = 0L, prayerDate = date)

        setContent {
            val app = applicationContext as SalahLockApplication
            val themePreference by app.userPreferences.themePreference
                .collectAsStateWithLifecycle(initialValue = ThemePreference.SYSTEM)
            val themeMode = when (themePreference) {
                ThemePreference.SYSTEM ->
                    if (androidx.compose.foundation.isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT
                ThemePreference.LIGHT -> ThemeMode.LIGHT
                ThemePreference.DARK -> ThemeMode.DARK
                ThemePreference.AMOLED -> ThemeMode.AMOLED
            }

            SalahLockTheme(themeMode = themeMode) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                LaunchedEffect(state.verificationPreferencesLoaded, state.verificationAvailable) {
                    if (state.verificationAvailable && state.verificationPreferencesLoaded) {
                        viewModel.startVerificationSession()
                    }
                }
                BackHandler {
                    if (state.submissionState != com.salahlock.app.ui.lock.VerificationSubmissionState.SUBMITTING) {
                        viewModel.cancelVerification()
                        setResult(RESULT_CANCELED)
                        finish()
                    }
                }
                if (state.verificationPreferencesLoaded && state.verificationSessionStarted) VerificationFlowScreen(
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
                    onCompleted = {
                        setResult(RESULT_OK)
                        finish()
                    },
                    onBack = {
                        viewModel.cancelVerification()
                        setResult(RESULT_CANCELED)
                        finish()
                    },
                ) else Column(
                    Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (!state.prayerWindowLoaded || !state.verificationPreferencesLoaded) {
                        CircularProgressIndicator()
                    } else {
                        Text("Verification is available during the ${prayer.displayName} prayer window.")
                        TextButton(onClick = { finish() }) { Text("Back") }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        private const val EXTRA_PRAYER_DATE = "extra_prayer_date"

        fun intent(context: Context, prayer: PrayerName, date: LocalDate? = null): Intent =
            Intent(context, PrayerVerificationActivity::class.java)
                .putExtra(EXTRA_PRAYER_NAME, prayer.name)
                .putExtra(EXTRA_PRAYER_DATE, date?.toString())
    }
}
