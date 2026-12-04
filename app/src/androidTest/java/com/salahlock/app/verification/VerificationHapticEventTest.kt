package com.salahlock.app.verification

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.salahlock.app.SalahLockApplication
import com.salahlock.app.data.db.AppDatabase
import com.salahlock.app.data.db.entity.OwnerIds
import com.salahlock.app.data.model.PrayerCalculationConfig
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.model.PrayerWindow
import com.salahlock.app.data.repository.StreakRepository
import com.salahlock.app.ui.lock.LockViewModel
import com.salahlock.app.ui.lock.VerificationSubmissionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class VerificationHapticEventTest {
    @Test
    fun finalHapticIsQueuedOnceOnlyAfterPersistenceSuccess() = runBlocking {
        withPrayerWindow(secondsAfterStart = 60) { viewModel, window, database ->
            withContext(Dispatchers.Main) {
                assertTrue(viewModel.startVerificationSession())
                viewModel.onSwipeAccepted()
                val first = viewModel.state.value.pendingHapticEvents.single()
                assertEquals(VerificationHapticKind.LIGHT, first.kind)
                viewModel.consumeHapticEvent(first.id)

                viewModel.onSwipeAccepted()
                val second = viewModel.state.value.pendingHapticEvents.single()
                assertEquals(VerificationHapticKind.MEDIUM, second.kind)
                viewModel.consumeHapticEvent(second.id)

                viewModel.onSwipeAccepted()
                assertEquals(VerificationSubmissionState.SUBMITTING, viewModel.state.value.submissionState)
                assertTrue("third threshold must not emit a success haptic", viewModel.state.value.pendingHapticEvents.isEmpty())
            }

            val committed = withTimeout(5_000) {
                viewModel.state.first { it.submissionState == VerificationSubmissionState.SUCCESS }
            }
            assertEquals(listOf(VerificationHapticKind.SUCCESS), committed.pendingHapticEvents.map { it.kind })
            assertTrue(database.prayerRecordDao().getRecord(OwnerIds.LOCAL, window.date.toString(), window.name.name)?.verified == true)

            viewModel.onSwipeAccepted()
            assertEquals(1, viewModel.state.value.pendingHapticEvents.count { it.kind == VerificationHapticKind.SUCCESS })
        }
    }

    @Test
    fun verificationCannotStartOrPersistBeforeTheCalculatedBoundary() = runBlocking {
        withPrayerWindow(secondsAfterStart = -1) { viewModel, window, database ->
            assertFalse(viewModel.startVerificationSession())
            viewModel.submitVerification()
            assertEquals(VerificationSubmissionState.ERROR, viewModel.state.value.submissionState)
            assertNull(database.prayerRecordDao().getRecord(OwnerIds.LOCAL, window.date.toString(), window.name.name))
        }
    }

    private suspend fun withPrayerWindow(
        secondsAfterStart: Long,
        test: suspend (LockViewModel, PrayerWindow, AppDatabase) -> Unit,
    ) {
        val app = ApplicationProvider.getApplicationContext<SalahLockApplication>()
        val date = LocalDate.of(2026, 12, 3)
        val config = PrayerCalculationConfig(17.385, 78.4867, ZoneId.of("Asia/Kolkata"))
        val day = app.prayerTimesRepository.getSchedule(config, date, date).single()
        val window = requireNotNull(day.window(PrayerName.DHUHR))
        val clock = Clock.fixed(window.start.plusSeconds(secondsAfterStart), config.zone)
        val database = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).build()
        val store = ViewModelStore()
        try {
            val viewModel = withContext(Dispatchers.Main) {
                val factory = viewModelFactory {
                    initializer { LockViewModel(app, clock, flowOf(config), StreakRepository(database)) }
                }
                ViewModelProvider.create(store, factory)[LockViewModel::class].also {
                    it.init(window.name, lockEndMs = 0L, prayerDate = window.date)
                }
            }
            withTimeout(5_000) {
                viewModel.state.first { it.verificationPreferencesLoaded && it.prayerWindowLoaded }
            }
            test(viewModel, window, database)
        } finally {
            withContext(Dispatchers.Main) { store.clear() }
            database.close()
        }
    }
}
