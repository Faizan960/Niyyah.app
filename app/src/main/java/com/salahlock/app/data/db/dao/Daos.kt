package com.salahlock.app.data.db.dao

import androidx.room.*
import com.salahlock.app.data.db.entity.AppBlacklistItem
import com.salahlock.app.data.db.entity.EmergencyOverrideEvent
import com.salahlock.app.data.db.entity.PrayerRecord
import com.salahlock.app.data.db.entity.StreakEntity
import kotlinx.coroutines.flow.Flow

// ── Prayer Records ──────────────────────────────────────────────────────────
@Dao
interface PrayerRecordDao {
    // BM-013 — all reads/deletes owner-scoped (WHERE ownerId = :owner). Writes carry
    // ownerId on the entity; REPLACE keys on the owner-aware unique index.
    @Query("SELECT * FROM prayer_records WHERE ownerId = :owner AND date = :date ORDER BY prayerName ASC")
    fun observeRecordsForDate(owner: String, date: String): Flow<List<PrayerRecord>>

    @Query("SELECT * FROM prayer_records WHERE ownerId = :owner AND date = :date ORDER BY prayerName ASC")
    suspend fun getRecordsForDate(owner: String, date: String): List<PrayerRecord>

    @Query("SELECT * FROM prayer_records WHERE ownerId = :owner AND date = :date AND prayerName = :prayerName LIMIT 1")
    suspend fun getRecord(owner: String, date: String, prayerName: String): PrayerRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: PrayerRecord)

    /** Conflict-safe completion insert; the natural unique index is the final idempotency guard. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(record: PrayerRecord): Long

    @Query("SELECT * FROM prayer_records WHERE ownerId = :owner AND date >= :fromDate ORDER BY date DESC LIMIT 150")
    suspend fun getRecentRecords(owner: String, fromDate: String): List<PrayerRecord>

    @Query("DELETE FROM prayer_records WHERE ownerId = :owner AND date < :cutoffDate")
    suspend fun deleteOlderThan(owner: String, cutoffDate: String)

    /** Monthly Reflection: all records inside one calendar month (ISO dates sort lexically). */
    @Query("SELECT * FROM prayer_records WHERE ownerId = :owner AND date BETWEEN :fromDate AND :toDate ORDER BY date ASC")
    suspend fun getRecordsBetween(owner: String, fromDate: String, toDate: String): List<PrayerRecord>

    /** Monthly Reflection: first day of recorded history, to know which months to generate. */
    @Query("SELECT MIN(date) FROM prayer_records WHERE ownerId = :owner")
    suspend fun getEarliestDate(owner: String): String?

    /** Full export for backup (active owner). */
    @Query("SELECT * FROM prayer_records WHERE ownerId = :owner ORDER BY date ASC, timestampMs ASC")
    suspend fun getAll(owner: String): List<PrayerRecord>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<PrayerRecord>)

    /** Owner-scoped clear (backup restore / future logout purge). */
    @Query("DELETE FROM prayer_records WHERE ownerId = :owner")
    suspend fun deleteAllForOwner(owner: String)
}

// ── Streak ──────────────────────────────────────────────────────────────────
@Dao
interface StreakDao {
    // BM-013 — one streak row per owner (WHERE ownerId = :owner).
    @Query("SELECT * FROM streaks WHERE ownerId = :owner LIMIT 1")
    fun observeStreak(owner: String): Flow<StreakEntity?>

    @Query("SELECT * FROM streaks WHERE ownerId = :owner LIMIT 1")
    suspend fun getStreak(owner: String): StreakEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(streak: StreakEntity)
}

// ── Emergency Override ──────────────────────────────────────────────────────
@Dao
interface EmergencyOverrideDao {
    /** Append-only insert: duplicate event IDs are rejected rather than overwritten. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: EmergencyOverrideEvent)

    @Query("SELECT * FROM emergency_override_events WHERE ownerId = :owner ORDER BY timestampMs ASC, eventId ASC")
    suspend fun getAll(owner: String): List<EmergencyOverrideEvent>

    @Query("SELECT * FROM emergency_override_events WHERE eventId = :eventId LIMIT 1")
    suspend fun getById(eventId: String): EmergencyOverrideEvent?

    @Query("SELECT COUNT(*) FROM emergency_override_events WHERE ownerId = :owner AND date = :date AND prayerIdentifier = :prayerIdentifier")
    suspend fun countForPrayer(owner: String, date: String, prayerIdentifier: String): Int

    @Query("SELECT COUNT(*) FROM emergency_override_events WHERE ownerId = :owner AND date = :date AND prayerIdentifier = :prayerIdentifier")
    fun observeCountForPrayer(owner: String, date: String, prayerIdentifier: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(events: List<EmergencyOverrideEvent>)
}

// ── App Blacklist ───────────────────────────────────────────────────────────
@Dao
interface AppBlacklistDao {
    @Query("SELECT * FROM app_blacklist ORDER BY isBlocked DESC, appLabel ASC")
    fun observeAll(): Flow<List<AppBlacklistItem>>

    @Query("SELECT * FROM app_blacklist WHERE appLabel LIKE '%' || :query || '%' ORDER BY isBlocked DESC, appLabel ASC")
    fun observeFiltered(query: String): Flow<List<AppBlacklistItem>>

    @Query("SELECT * FROM app_blacklist ORDER BY appLabel ASC")
    suspend fun getAllSync(): List<AppBlacklistItem>

    @Query("SELECT * FROM app_blacklist WHERE isBlocked = 1 ORDER BY appLabel ASC")
    suspend fun getBlockedPackages(): List<AppBlacklistItem>

    @Query("SELECT packageName FROM app_blacklist WHERE isBlocked = 1")
    fun observeBlockedPackageNames(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<AppBlacklistItem>)

    /** Replace-insert — updates existing rows (by unique packageName index) or inserts new. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<AppBlacklistItem>)

    @Update
    suspend fun update(item: AppBlacklistItem)

    /** Batch-set isBlocked for specific packages. */
    @Query("UPDATE app_blacklist SET isBlocked = :blocked WHERE packageName IN (:packages)")
    suspend fun setBlockedForPackages(packages: List<String>, blocked: Boolean)

    /** Unblock every non-whitelisted app (used when switching profiles). */
    @Query("UPDATE app_blacklist SET isBlocked = 0")
    suspend fun unblockAll()

    @Query("DELETE FROM app_blacklist")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM app_blacklist WHERE isBlocked = 1")
    fun observeBlockedCount(): Flow<Int>
}
