package com.nonquest.app.status

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class StatusStore(context: Context) {
    private val prefs = context.getSharedPreferences("status", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(accountId: String): StatusSettings =
        prefs.getString(accountId, null)?.let { runCatching { json.decodeFromString<StatusSettings>(it) }.getOrNull() } ?: StatusSettings()

    fun save(accountId: String, settings: StatusSettings) = prefs.edit { putString(accountId, json.encodeToString(settings)) }

    /** Deleted profiles leave nothing behind. */
    fun keepOnly(accountIds: Set<String>) = prefs.edit { (prefs.all.keys - accountIds).forEach(::remove) }
}
