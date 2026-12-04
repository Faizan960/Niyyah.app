package com.salahlock.app.data.repository

import com.salahlock.app.data.db.dao.LocalMasjidDao
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import com.salahlock.app.data.model.PrayerSource
import com.salahlock.app.data.preferences.UserPreferences
import kotlinx.coroutines.flow.Flow

/** Stores user-entered congregation times independently of the prayer calculation engine. */
class PrayerSourceRepository(
    private val prefs: UserPreferences,
    private val localMasjidDao: LocalMasjidDao,
) {
    fun getLocalMasjid(): Flow<LocalMasjidEntity?> = localMasjidDao.observe()

    suspend fun getLocalMasjidOnce(): LocalMasjidEntity? = localMasjidDao.get()

    suspend fun saveLocalMasjid(entity: LocalMasjidEntity) {
        localMasjidDao.upsert(entity.copy(id = 1, updatedAt = System.currentTimeMillis()))
    }

    suspend fun clearLocalMasjid() {
        localMasjidDao.delete()
        prefs.setPrayerSource(PrayerSource.API.name)
    }
}
