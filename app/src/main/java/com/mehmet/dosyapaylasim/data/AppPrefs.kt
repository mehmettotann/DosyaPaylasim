package com.mehmet.dosyapaylasim.data

import android.content.Context
import android.net.Uri

enum class StorageMode {
    SAF,
    DIRECT_DOWNLOADS
}

data class SavedSettings(
    val storageMode: StorageMode = StorageMode.SAF,
    val safTreeUri: String? = null,
    val port: Int = 8890,
    val pinEnabled: Boolean = true
)

class AppPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("dosya_paylasim_prefs", Context.MODE_PRIVATE)

    fun load(): SavedSettings {
        val modeName = prefs.getString(KEY_STORAGE_MODE, StorageMode.SAF.name)
        val mode = runCatching { StorageMode.valueOf(modeName ?: StorageMode.SAF.name) }
            .getOrDefault(StorageMode.SAF)
        return SavedSettings(
            storageMode = mode,
            safTreeUri = prefs.getString(KEY_SAF_URI, null),
            port = prefs.getInt(KEY_PORT, 8890).coerceIn(1024, 65535),
            pinEnabled = prefs.getBoolean(KEY_PIN_ENABLED, true)
        )
    }

    fun saveSafUri(uri: Uri) {
        prefs.edit()
            .putString(KEY_STORAGE_MODE, StorageMode.SAF.name)
            .putString(KEY_SAF_URI, uri.toString())
            .apply()
    }

    fun saveDirectDownloadsMode() {
        prefs.edit()
            .putString(KEY_STORAGE_MODE, StorageMode.DIRECT_DOWNLOADS.name)
            .apply()
    }

    fun savePort(port: Int) {
        prefs.edit().putInt(KEY_PORT, port.coerceIn(1024, 65535)).apply()
    }

    fun savePinEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PIN_ENABLED, enabled).apply()
    }

    companion object {
        private const val KEY_STORAGE_MODE = "storage_mode"
        private const val KEY_SAF_URI = "saf_uri"
        private const val KEY_PORT = "port"
        private const val KEY_PIN_ENABLED = "pin_enabled"
    }
}
