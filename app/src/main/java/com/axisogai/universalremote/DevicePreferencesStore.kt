package com.axisogai.universalremote

import android.content.Context
import android.util.Base64

/**
 * Persistent user-facing preferences for discovered devices.
 * Device IDs are opaque discovery identities; values never affect pairing credentials.
 */
internal class DevicePreferencesStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "device_preferences", Context.MODE_PRIVATE
    )

    @Synchronized
    fun isFavorite(deviceId: String): Boolean =
        preferences.getBoolean(key("favorite", deviceId), false)

    @Synchronized
    fun setFavorite(deviceId: String, favorite: Boolean) {
        preferences.edit().putBoolean(key("favorite", deviceId), favorite).apply()
    }

    @Synchronized
    fun alias(deviceId: String): String? =
        preferences.getString(key("alias", deviceId), null)?.takeIf { it.isNotBlank() }

    @Synchronized
    fun setAlias(deviceId: String, alias: String?) {
        val editor = preferences.edit()
        if (alias.isNullOrBlank()) editor.remove(key("alias", deviceId))
        else editor.putString(key("alias", deviceId), alias.trim())
        editor.apply()
    }

    @Synchronized
    fun ignore(deviceId: String, originalName: String) {
        preferences.edit().putString(key("ignored", deviceId), originalName).apply()
    }

    @Synchronized
    fun restore(deviceId: String) {
        preferences.edit().remove(key("ignored", deviceId)).apply()
    }

    @Synchronized
    fun ignoredDevices(): Map<String, String> =
        preferences.all.entries.mapNotNull { (storedKey, value) ->
            if (!storedKey.startsWith("ignored:") || value !is String) return@mapNotNull null
            val id = decode(storedKey.removePrefix("ignored:")) ?: return@mapNotNull null
            id to value
        }.toMap()

    /** Remembers that this Fire TV has already been approved in the app UI. */
    @Synchronized
    fun isFireTvAuthorized(deviceId: String): Boolean =
        preferences.getBoolean(key("fire_tv_authorized", deviceId), false)

    @Synchronized
    fun setFireTvAuthorized(deviceId: String, authorized: Boolean) {
        val editor = preferences.edit()
        val preferenceKey = key("fire_tv_authorized", deviceId)
        if (authorized) editor.putBoolean(preferenceKey, true) else editor.remove(preferenceKey)
        check(editor.commit()) { "Could not persist Fire TV authorization state." }
    }

    @Synchronized
    fun clearFireTvAuthorizations() {
        val editor = preferences.edit()
        preferences.all.keys.filter { it.startsWith("fire_tv_authorized:") }.forEach(editor::remove)
        check(editor.commit()) { "Could not clear Fire TV authorization state." }
    }

    private fun key(kind: String, deviceId: String): String =
        "$kind:${Base64.encodeToString(deviceId.toByteArray(Charsets.UTF_8), Base64.NO_WRAP or Base64.URL_SAFE)}"

    private fun decode(value: String): String? =
        runCatching {
            String(Base64.decode(value, Base64.NO_WRAP or Base64.URL_SAFE), Charsets.UTF_8)
        }.getOrNull()
}
