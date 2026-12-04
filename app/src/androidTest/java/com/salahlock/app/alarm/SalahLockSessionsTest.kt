package com.salahlock.app.alarm

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.service.SalahLockSessions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SalahLockSessionsTest {
    private val context = object : ContextWrapper(ApplicationProvider.getApplicationContext<Context>()) {
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
            super.getSharedPreferences("${name}_test", mode)
    }
    private val date = LocalDate.of(2090, 12, 3)
    private val now = Instant.parse("2090-12-03T16:58:00Z")
    private val keyAsr = SalahLockSessions.key(PrayerName.ASR, date)
    private val asr = SalahLockSchedule(
        PrayerName.ASR, date, Instant.parse("2090-12-03T16:35:00Z"),
        Instant.parse("2090-12-03T17:15:00Z"), Instant.parse("2090-12-03T16:45:00Z"),
        Instant.parse("2090-12-03T16:25:00Z"),
    )
    private val other = asr.copy(prayer = PrayerName.MAGHRIB)

    @After
    fun cleanUp() {
        SalahLockSessions.release(context, asr.prayer, date)
        SalahLockSessions.release(context, other.prayer, date)
    }

    @Test
    fun duplicateAndRebootReadsRetainDeadlineAndVerificationReleasesOnlyTheMatchingPrayer() {
        assertTrue(SalahLockSessions.start(context, asr, now))
        assertTrue(SalahLockSessions.start(context, other, now))
        assertTrue(SalahLockSessions.start(context, asr.copy(end = asr.end.plusSeconds(60)), now))
        val resumed = SalahLockSessions.current(context).associateBy { it.key }
        assertEquals(asr.end, resumed.getValue(keyAsr).end)

        SalahLockSessions.release(context, PrayerName.ASR, date)
        assertFalse(SalahLockSessions.current(context).any { it.key == keyAsr })
        assertTrue(SalahLockSessions.current(context).any { it.prayer == other.prayer && it.date == date })
    }

    @Test
    fun settingsCannotExtendActiveSessionsAndDisabledLocksAreRemoved() {
        assertTrue(SalahLockSessions.start(context, asr, now))
        assertTrue(SalahLockSessions.start(context, other, now))
        SalahLockSessions.reconcile(context, listOf(asr.copy(end = asr.end.plusSeconds(30 * 60))), now)
        val sessions = SalahLockSessions.current(context).filter { it.date == date }
        assertEquals(asr.end, sessions.single().end)
        assertFalse(SalahLockSessions.start(context, asr, asr.end))
    }

    @Test
    fun expiryUsingAnOlderPollTickPreservesANewlyStartedSession() {
        assertTrue(SalahLockSessions.start(context, asr, now))
        SalahLockSessions.expire(context, asr.start.minusMillis(1))
        assertEquals(asr.end, SalahLockSessions.current(context).single { it.key == keyAsr }.end)

        SalahLockSessions.expire(context, asr.end)
        assertFalse(SalahLockSessions.current(context).any { it.key == keyAsr })
    }
}
