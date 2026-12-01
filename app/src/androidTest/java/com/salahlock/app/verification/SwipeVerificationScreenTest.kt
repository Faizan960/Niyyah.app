package com.salahlock.app.verification

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.ui.verification.SwipeVerificationScreen
import com.salahlock.app.ui.verification.VerificationSuccessScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SwipeVerificationScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun prayerAndInitialProgressRender() {
        render()
        compose.onNodeWithTag("swipe_step_text").assertTextEquals("Step 1 of 3")
        compose.onNodeWithText("Have you prayed Maghrib?").assertExists()
        compose.onNodeWithText("Remember").assertExists()
        compose.onNodeWithText("Bring to mind the Salah you are confirming.").assertExists()
        assertTrue(
            compose.onNodeWithTag("swipe_verification_control")
                .fetchSemanticsNode().config.contains(SemanticsActions.CustomActions)
        )
    }

    @Test
    fun completeSwipeAdvancesAndIncompleteSwipeDoesNot() {
        render()
        compose.onNodeWithTag("swipe_verification_control").performTouchInput {
            swipe(
                start = Offset(32f, centerY),
                end = Offset(width * 0.45f, centerY),
                durationMillis = 250,
            )
        }
        compose.onNodeWithTag("swipe_step_text").assertTextEquals("Step 1 of 3")

        compose.onNodeWithTag("swipe_verification_control").performTouchInput {
            swipe(
                start = Offset(32f, centerY),
                end = Offset(width - 16f, centerY),
                durationMillis = 400,
            )
        }
        compose.onNodeWithTag("swipe_step_text").assertTextEquals("Step 2 of 3")
        compose.onNodeWithText("Recognise").assertExists()
    }

    @Test
    fun ambientCompletionRendersCommittedPrayerContent() {
        compose.setContent {
            MaterialTheme {
                VerificationSuccessScreen(
                    prayer = PrayerName.ISHA,
                    onDismiss = {},
                )
            }
        }
        compose.onNodeWithTag("completion_progress").assertExists()
        compose.onNodeWithText("Alhamdulillah").assertExists()
        compose.onNodeWithText("Isha verified").assertExists()
        compose.onNodeWithText("Your Salah has been recorded.").assertExists()
    }

    private fun render() {
        var state by mutableStateOf(SwipeVerificationReducer.initial(PrayerName.MAGHRIB))
        compose.setContent {
            MaterialTheme {
                SwipeVerificationScreen(
                    state = state,
                    onSwipeAccepted = { state = SwipeVerificationReducer.acceptSwipe(state) },
                    onRetry = {},
                    onBack = {},
                )
            }
        }
    }
}
