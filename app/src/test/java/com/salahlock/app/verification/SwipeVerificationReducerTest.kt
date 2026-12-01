package com.salahlock.app.verification

import com.salahlock.app.data.model.PrayerName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeVerificationReducerTest {
    private fun initial() = SwipeVerificationReducer.initial(PrayerName.ASR)

    @Test fun initialStateIsRememberWithNoProgress() {
        val state = initial()
        assertEquals(SwipeVerificationStage.REMEMBER, state.stage)
        assertEquals(0, state.completedSwipes)
        assertEquals(0f, state.progress)
    }

    @Test fun threeAcceptedSwipesAdvanceInOrderAndRequestSubmission() {
        val reflect = SwipeVerificationReducer.acceptSwipe(initial())
        assertEquals(SwipeVerificationStage.RECOGNISE, reflect.stage)
        assertEquals(1, reflect.completedSwipes)

        val confirm = SwipeVerificationReducer.acceptSwipe(reflect)
        assertEquals(SwipeVerificationStage.REAFFIRM, confirm.stage)
        assertEquals(2, confirm.completedSwipes)

        val submitting = SwipeVerificationReducer.acceptSwipe(confirm)
        assertEquals(SwipeVerificationStage.SUBMITTING, submitting.stage)
        assertEquals(3, submitting.completedSwipes)
        assertTrue(submitting.isSubmitting)
    }

    @Test fun duplicateEventDuringSubmissionIsIgnored() {
        val submitting = (1..3).fold(initial()) { state, _ -> SwipeVerificationReducer.acceptSwipe(state) }
        assertSame(submitting, SwipeVerificationReducer.acceptSwipe(submitting))
    }

    @Test fun cancellationPreventsFurtherProgressAndCompletion() {
        val cancelled = SwipeVerificationReducer.cancel(SwipeVerificationReducer.acceptSwipe(initial()))
        assertEquals(SwipeVerificationStage.CANCELLED, cancelled.stage)
        assertSame(cancelled, SwipeVerificationReducer.acceptSwipe(cancelled))
        assertSame(cancelled, SwipeVerificationReducer.submissionSucceeded(cancelled))
    }

    @Test fun failedSubmissionDoesNotClaimSuccessAndCanRetrySafely() {
        val submitting = (1..3).fold(initial()) { state, _ -> SwipeVerificationReducer.acceptSwipe(state) }
        val failed = SwipeVerificationReducer.submissionFailed(submitting, "database unavailable")
        assertEquals(SwipeVerificationStage.REAFFIRM, failed.stage)
        assertFalse(failed.isSubmitting)
        assertEquals(3, failed.completedSwipes)
        assertEquals("database unavailable", failed.errorMessage)

        val retry = SwipeVerificationReducer.retrySubmission(failed)
        assertEquals(SwipeVerificationStage.SUBMITTING, retry.stage)
        assertTrue(retry.isSubmitting)
    }

    @Test fun completedStateRejectsAdditionalEvents() {
        val submitting = (1..3).fold(initial()) { state, _ -> SwipeVerificationReducer.acceptSwipe(state) }
        val completed = SwipeVerificationReducer.submissionSucceeded(submitting)
        assertEquals(SwipeVerificationStage.COMPLETED, completed.stage)
        assertEquals(1f, completed.progress)
        assertSame(completed, SwipeVerificationReducer.acceptSwipe(completed))
    }
}
