package com.mercotrace.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.UUID

/**
 * Tokens are stored with EncryptedSharedPreferences (AES-256, key kept in the Android Keystore).
 * The access token is also cached in memory for speed.
 */
class TokenStore(context: Context) {
    private val prefs: SharedPreferences = try {
        create(context)
    } catch (e: Exception) {
        // Keystore corruption (rare, e.g. after a backup restore): start clean.
        context.deleteSharedPreferences(FILE)
        create(context)
    }

    @Volatile var accessToken: String? = prefs.getString(KEY_ACCESS, null)
        private set

    val refreshToken: String? get() = prefs.getString(KEY_REFRESH, null)

    /** Stable per-install id sent as X-Client-Id, so this device can recognise its own realtime echoes. */
    val clientId: String = prefs.getString(KEY_CLIENT, null) ?: ("android-" + UUID.randomUUID().toString()).also {
        prefs.edit().putString(KEY_CLIENT, it).apply()
    }

    var cachedUserJson: String?
        get() = prefs.getString(KEY_USER, null)
        set(v) = prefs.edit().putString(KEY_USER, v).apply()

    var selectedMandiId: Int
        get() = prefs.getInt(KEY_MANDI, -1)
        set(v) = prefs.edit().putInt(KEY_MANDI, v).apply()

    var darkMode: Boolean?
        get() = if (prefs.contains(KEY_DARK)) prefs.getBoolean(KEY_DARK, false) else null
        set(v) {
            val ed = prefs.edit()
            if (v == null) ed.remove(KEY_DARK) else ed.putBoolean(KEY_DARK, v)
            ed.apply()
        }

    @Synchronized
    fun save(access: String, refresh: String?) {
        accessToken = access
        val ed = prefs.edit().putString(KEY_ACCESS, access)
        if (refresh != null) ed.putString(KEY_REFRESH, refresh)
        ed.commit()
    }

    @Synchronized
    fun clear() {
        accessToken = null
        prefs.edit().remove(KEY_ACCESS).remove(KEY_REFRESH).remove(KEY_USER).commit()
    }

    companion object {
        private const val FILE = "mercotrace_secure"
        private const val KEY_ACCESS = "access"
        private const val KEY_REFRESH = "refresh"
        private const val KEY_CLIENT = "client_id"
        private const val KEY_USER = "user"
        private const val KEY_MANDI = "mandi"
        private const val KEY_DARK = "dark"

        private fun create(context: Context): SharedPreferences {
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            return EncryptedSharedPreferences.create(
                context, FILE, key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
