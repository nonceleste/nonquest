package com.nonquest.app.quests

import android.content.Context
import androidx.core.content.edit
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** A permission that may still be on a Discord account. [profile] is only for the text on the screen. */
@Serializable
data class OpenPermission(val accountId: String, val profile: String, val appId: String, val activity: String) {
    fun sameAs(other: OpenPermission) = accountId == other.accountId && appId == other.appId
}

interface ActivityMemory {
    var open: List<OpenPermission>
}

/** Written before a permission is given, so a killed app still knows what it may have left behind. */
class ActivityStore(context: Context) : ActivityMemory {
    private val prefs = context.getSharedPreferences("activities", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    override var open: List<OpenPermission>
        get() = prefs.getString("open", null)?.let { runCatching { json.decodeFromString<List<OpenPermission>>(it) }.getOrNull() }.orEmpty()
        set(value) = prefs.edit(commit = true) { putString("open", json.encodeToString(value)) }
}
