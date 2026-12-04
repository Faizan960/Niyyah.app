package com.salahlock.app.alarm

import android.content.Context
import com.salahlock.app.data.db.entity.LocalMasjidEntity
import java.security.MessageDigest

internal data class AlarmRegistration(
    val generation: Long,
    val identity: String,
    val armed: Boolean = false,
    val delivered: Boolean = false,
) {
    fun matches(generation: Long, identity: String): Boolean =
        AlarmEventValidator.isCurrent(generation, this.generation) && this.identity == identity && !delivered
}

internal class AlarmRegistrations(context: Context) {
    private val prefs = context.getSharedPreferences("niyyah_prayer_events", Context.MODE_PRIVATE)

    fun all(): Map<Int, AlarmRegistration> = prefs.all.mapNotNull { (key, value) ->
        val requestCode = key.toIntOrNull() ?: return@mapNotNull null
        val registration = parse(value as? String) ?: return@mapNotNull null
        requestCode to registration
    }.toMap()

    fun get(requestCode: Int): AlarmRegistration? = parse(prefs.getString(requestCode.toString(), null))

    fun replace(entries: Map<Int, AlarmRegistration>) {
        val editor = prefs.edit().clear()
        for ((requestCode, registration) in entries) {
            editor.putString(requestCode.toString(), registration.serialized())
        }
        check(editor.commit()) { "Could not persist prayer alarm registrations" }
    }

    fun set(requestCode: Int, registration: AlarmRegistration) {
        check(
            prefs.edit().putString(requestCode.toString(), registration.serialized()).commit(),
        ) { "Could not persist prayer alarm registration" }
    }

    private fun parse(value: String?): AlarmRegistration? {
        val parts = value?.split('|') ?: return null
        if (parts.size != 4) return null
        val generation = parts[0].toLongOrNull() ?: return null
        return AlarmRegistration(generation, parts[1], parts[2] == "true", parts[3] == "true")
    }

    private fun AlarmRegistration.serialized() = "$generation|$identity|$armed|$delivered"
}

internal fun scheduleDigest(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }

internal fun registrationIdentity(
    configIdentity: String,
    event: ScheduledPrayerEvent,
    lockConfig: SalahLockConfig = SalahLockConfig(),
    masjid: LocalMasjidEntity? = null,
): String {
    val lock = event.lock
    val lockInputs = lock?.let {
        val jamaatMode = lockConfig.mode == LockTriggerMode.BEFORE_JAMAAT
        listOf(
            lockConfig.mode, lockConfig.durationMinutes, it.prayer in lockConfig.enabledPrayers,
            lockConfig.preparationMinutes.takeIf { jamaatMode },
            masjid?.savedJamaat(it.prayer)?.trim()?.takeIf { jamaatMode },
            it.start.toEpochMilli(), it.end.toEpochMilli(), it.jamaat?.toEpochMilli(), it.prayerStart.toEpochMilli(),
        )
    }
    return scheduleDigest(
        "$configIdentity|${event.requestCode}|${event.at.toEpochMilli()}|${event.validUntil.toEpochMilli()}|$lockInputs",
    )
}
