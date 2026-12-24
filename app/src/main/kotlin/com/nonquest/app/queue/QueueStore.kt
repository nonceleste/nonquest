package com.nonquest.app.queue

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** One queue per profile, so switching back finds the queue where it was left. */
class QueueStore(context: Context) {
    private val prefs = context.getSharedPreferences("queues", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun load(accountId: String): QueueState =
        prefs.getString(accountId, null)?.let { runCatching { json.decodeFromString<QueueState>(it) }.getOrNull() } ?: QueueState()

    fun save(accountId: String, state: QueueState) = prefs.edit {
        if (state == QueueState()) remove(accountId) else putString(accountId, json.encodeToString(state))
    }
}
