package com.trialfetch.app.data

import android.content.Context
import com.trialfetch.app.core.UserScript

/**
 * Menyimpan userscript Jjaptoon hasil unduhan GitHub / impor manual.
 * Disimpan sebagai teks di SharedPreferences (bukan file yang bisa dieksekusi).
 */
class UserScriptStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("trialfetch_userscript", Context.MODE_PRIVATE)

    fun load(): UserScript? = prefs.getString(KEY_SCRIPT, null)?.let { UserScript.parse(it) }

    fun save(script: UserScript) {
        prefs.edit()
            .putString(KEY_SCRIPT, script.source)
            .putString(KEY_HASH, script.sha256)
            .putString(KEY_VERSION, script.version)
            .putLong(KEY_SAVED_AT, System.currentTimeMillis())
            .apply()
    }

    /** Mode: "auto" (GitHub) atau "manual" (file diimpor). */
    fun mode(): String = prefs.getString(KEY_MODE, "auto") ?: "auto"

    fun setMode(value: String) = prefs.edit().putString(KEY_MODE, value).apply()

    fun customUrl(): String = prefs.getString(KEY_URL, "") ?: ""

    fun setCustomUrl(value: String) = prefs.edit().putString(KEY_URL, value).apply()

    fun clear() = prefs.edit().clear().apply()

    fun savedAt(): Long = prefs.getLong(KEY_SAVED_AT, 0L)

    private companion object {
        const val KEY_SCRIPT = "script"
        const val KEY_HASH = "hash"
        const val KEY_VERSION = "version"
        const val KEY_SAVED_AT = "saved_at"
        const val KEY_MODE = "mode"
        const val KEY_URL = "url"
    }
}
