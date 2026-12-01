package com.salahlock.app.data.repository

import androidx.room.withTransaction
import com.salahlock.app.data.db.AppDatabase
import com.salahlock.app.data.db.entity.PrayerRecord
import com.salahlock.app.data.db.entity.StreakEntity
import com.salahlock.app.data.db.entity.VerificationType
import com.salahlock.app.data.model.PrayerName
import com.salahlock.app.data.model.SpiritualRank
import com.salahlock.app.data.model.StreakInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

enum class PrayerCompletionResult { RECORDED, ALREADY_RECORDED, INELIGIBLE }

class StreakRepository(private val database: AppDatabase) {
    private val prayerRecordDao = database.prayerRecordDao()
    private val streakDao = database.streakDao()
    // Prayer tracking is DEVICE-LOCAL and auth-independent by design: it must survive
    // sign-in, sign-out, and every auth-state change. So streaks/records are always
    // scoped to the fixed local owner — never to the Clerk-driven ActiveOwnerProvider
    // (whose SignedOutNoUser scope resolves to "__none__" and would hide all rows).
    // Only cloud-synced data (Quran bookmarks/collections) is per-account.
    private val owner = com.salahlock.app.data.db.entity.OwnerIds.LOCAL

    fun observeStreakInfo(): Flow<StreakInfo> =
        streakDao.observeStreak(owner).map { entity ->
            val e = entity ?: StreakEntity()
            StreakInfo(
                currentStreak = e.currentStreak,
                bestStreak = e.bestStreak,
                rank = SpiritualRank.fromStreak(e.currentStreak),
            )
        }

    suspend fun recordVerification(
        date: String,
        prayer: PrayerName,
        verificationType: VerificationType = VerificationType.LOCK_VERIFIED,
    ): PrayerCompletionResult = database.withTransaction {
        if (prayer == PrayerName.SUNRISE) return@withTransaction PrayerCompletionResult.INELIGIBLE

        val existing = prayerRecordDao.getRecord(owner, date, prayer.name)
        if (existing?.verified == true) {
            return@withTransaction PrayerCompletionResult.ALREADY_RECORDED
        }

        val now = System.currentTimeMillis()
        val recorded = if (existing != null) {
            // A legacy unverified row may exist for this natural key. Upgrade that
            // exact row without creating a duplicate or discarding its identity.
            prayerRecordDao.upsert(
                existing.copy(
                    verified = true,
                    overrideUsed = false,
                    verificationType = verificationType.name,
                    timestampMs = now,
                    updatedAt = now,
                )
            )
            true
        } else {
            prayerRecordDao.insertIfAbsent(
                PrayerRecord(
                    date = date,
                    prayerName = prayer.name,
                    verified = true,
                    overrideUsed = false,
                    verificationType = verificationType.name,
                    timestampMs = now,
                    ownerId = owner,
                    updatedAt = now,
                )
            ) != -1L
        }

        if (!recorded) return@withTransaction PrayerCompletionResult.ALREADY_RECORDED

        recalculateStreak()
        android.util.Log.d("StreakRepo", "Recorded $prayer on $date as ${verificationType.name}")
        PrayerCompletionResult.RECORDED
    }

    private suspend fun recalculateStreak() {
        val today = LocalDate.now()
        val fromDate = today.minusDays(35).toString()
        val records = prayerRecordDao.getRecentRecords(owner, fromDate)
        val byDay = records.groupBy { it.date }

        val currentStreak = StreakCalculator.calculate(byDay, today)
        val existingStreak = streakDao.getStreak(owner) ?: StreakEntity(ownerId = owner)
        val bestStreak = maxOf(existingStreak.bestStreak, currentStreak)

        streakDao.upsert(
            existingStreak.copy(
                currentStreak = currentStreak,
                bestStreak = bestStreak,
                lastFullDay = today.toString(),
                ownerId = owner,
            )
        )
    }
}
