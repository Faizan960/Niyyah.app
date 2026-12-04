package com.salahlock.app.data.preferences

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.salahlock.app.data.model.PrayerLocation
import java.time.ZoneId
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.security.GeneralSecurityException

class SecurePreferences(
    context: Context,
    private val preferencesFileName: String = SECURE_PREFS_FILE,
    private val masterKeyAlias: String = MasterKey.DEFAULT_MASTER_KEY_ALIAS,
) {

    private val sharedPreferences: SharedPreferences = openEncryptedPreferences(context)

    companion object {
        private const val TAG = "SecurePreferences"
        private const val SECURE_PREFS_FILE = "secure_user_prefs"
        private const val KEY_USER_LAT = "user_lat"
        private const val KEY_USER_LNG = "user_user_lng"
        private const val KEY_CITY_NAME = "city_name"
        private const val KEY_LOCATION_MODE = "location_mode"
        private const val KEY_LOCATION_LAT = "location_lat_exact"
        private const val KEY_LOCATION_LNG = "location_lng_exact"
        private const val KEY_LOCATION_ZONE = "location_zone_id"
        private const val KEY_LOCATION_COUNTRY = "location_country_code"
    }

    /**
     * EncryptedSharedPreferences files are device-bound. If Android restores or a
     * user copies the file without its Keystore key, Tink throws AEADBadTagException
     * during Application startup. Recover by deleting only the unreadable secure
     * location preferences; Room and regular DataStore data remain untouched.
     */
    private fun openEncryptedPreferences(context: Context): SharedPreferences {
        return try {
            createEncryptedPreferences(context)
        } catch (error: GeneralSecurityException) {
            recoverUnreadablePreferences(context, error)
        } catch (error: IOException) {
            recoverUnreadablePreferences(context, error)
        }
    }

    private fun recoverUnreadablePreferences(context: Context, error: Exception): SharedPreferences {
        Log.e(TAG, "Secure preferences could not be decrypted; resetting device-bound values", error)
        if (!context.deleteSharedPreferences(preferencesFileName)) {
            context.getSharedPreferences(preferencesFileName, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }
        return createEncryptedPreferences(context)
    }

    private fun createEncryptedPreferences(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context, masterKeyAlias)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            preferencesFileName,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    private fun readCoordinate(newKey: String, oldKey: String): Double =
        sharedPreferences.getString(newKey, null)?.toDoubleOrNull()
            ?: sharedPreferences.getFloat(oldKey, 0f).toDouble()

    private fun readLocation(): PrayerLocation? {
        val lat = readCoordinate(KEY_LOCATION_LAT, KEY_USER_LAT)
        val lng = readCoordinate(KEY_LOCATION_LNG, KEY_USER_LNG)
        if (!PrayerLocation.validCoordinates(lat, lng)) return null
        if (lat == 0.0 && lng == 0.0 && !sharedPreferences.contains(KEY_LOCATION_LAT)) return null
        return PrayerLocation(
            lat,
            lng,
            sharedPreferences.getString(KEY_CITY_NAME, "").orEmpty(),
            sharedPreferences.getString(KEY_LOCATION_MODE, "GPS") ?: "GPS",
            sharedPreferences.getString(KEY_LOCATION_ZONE, null),
            sharedPreferences.getString(KEY_LOCATION_COUNTRY, null),
        )
    }

    private val _prayerLocation = MutableStateFlow(readLocation())
    val prayerLocation: StateFlow<PrayerLocation?> = _prayerLocation.asStateFlow()

    private val _userLat = MutableStateFlow(_prayerLocation.value?.lat ?: 0.0)
    val userLat: StateFlow<Double> = _userLat.asStateFlow()

    private val _userLng = MutableStateFlow(_prayerLocation.value?.lng ?: 0.0)
    val userLng: StateFlow<Double> = _userLng.asStateFlow()

    private val _cityName = MutableStateFlow(sharedPreferences.getString(KEY_CITY_NAME, "") ?: "")
    val cityName: StateFlow<String> = _cityName.asStateFlow()

    private val _locationMode = MutableStateFlow(sharedPreferences.getString(KEY_LOCATION_MODE, "GPS") ?: "GPS")
    val locationMode: StateFlow<String> = _locationMode.asStateFlow()

    @Synchronized
    fun setLocation(
        lat: Double,
        lng: Double,
        city: String,
        mode: String,
        zoneId: String? = null,
        countryCode: String? = null,
        onlyIfGps: Boolean = false,
    ): Boolean {
        if (onlyIfGps && _locationMode.value != "GPS") return false
        require(PrayerLocation.validCoordinates(lat, lng))
        val zone = zoneId?.let { ZoneId.of(it).id }
        sharedPreferences.edit()
            .putFloat(KEY_USER_LAT, lat.toFloat())
            .putFloat(KEY_USER_LNG, lng.toFloat())
            .putString(KEY_CITY_NAME, city)
            .putString(KEY_LOCATION_MODE, mode)
            .putString(KEY_LOCATION_LAT, lat.toString())
            .putString(KEY_LOCATION_LNG, lng.toString())
            .putString(KEY_LOCATION_ZONE, zone)
            .putString(KEY_LOCATION_COUNTRY, countryCode)
            .apply()

        _userLat.value = lat
        _userLng.value = lng
        _cityName.value = city
        _locationMode.value = mode
        _prayerLocation.value = PrayerLocation(lat, lng, city, mode, zone, countryCode)
        return true
    }
}
