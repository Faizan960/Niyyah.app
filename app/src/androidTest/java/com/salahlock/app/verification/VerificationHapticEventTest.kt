package com.salahlock.app.verification

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.ui.lock.LockViewModel
import com.salahlock.app.ui.lock.VerificationSubmissionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VerificationHapticEventTest {
    @Test
    fun finalHapticIsQueuedOnceOnlyAfterPersistenceSuccess() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<SalahLockApplication>()
        val viewModel = LockViewModel(app)
        withTimeout(5_000) { viewModel.state.first { it.verificationPreferencesLoaded } }
        viewModel.init(PrayerName.DHUHR, 0L)
        assertTrue(viewModel.startVerificationSession())

        viewModel.onSwipeAccepted()
        assertEquals(listOf(VerificationHapticKind.LIGHT), viewModel.state.value.pendingHapticEvents.map { it.kind })
        viewModel.consumeHapticEvent(viewModel.state.value.pendingHapticEvents.single().id)

        viewModel.onSwipeAccepted()
        assertEquals(listOf(VerificationHapticKind.MEDIUM), viewModel.state.value.pendingHapticEvents.map { it.kind })
        viewModel.consumeHapticEvent(viewModel.state.value.pendingHapticEvents.single().id)

        viewModel.onSwipeAccepted()
        assertEquals(VerificationSubmissionState.SUBMITTING, viewModel.state.value.submissionState)
        assertTrue("third threshold must not emit a success haptic", viewModel.state.value.pendingHapticEvents.isEmpty())

        val committed = withTimeout(5_000) {
            viewModel.state.first { it.submissionState == VerificationSubmissionState.SUCCESS }
        }
        assertEquals(listOf(VerificationHapticKind.SUCCESS), committed.pendingHapticEvents.map { it.kind })

        viewModel.onSwipeAccepted()
        assertEquals(1, viewModel.state.value.pendingHapticEvents.count { it.kind == VerificationHapticKind.SUCCESS })
    }
}
