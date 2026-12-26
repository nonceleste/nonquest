package com.nonquest.app.quests

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

class GlobalQuestStore(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("global_quests", Context.MODE_PRIVATE)

    var seeded: Boolean
        get() = prefs.getBoolean("seeded", false)
        set(value) = prefs.edit { putBoolean("seeded", value) }

    var seenIds: Set<String>
        get() = prefs.getStringSet("seen_ids", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("seen_ids", value) }

    var syncedAt: Long
        get() = prefs.getLong("synced_at", 0)
        set(value) = prefs.edit { putLong("synced_at", value) }

    /** Ordered newest-first so capping never evicts recently notified active quests. */
    var notifiedIds: List<String>
        get() = prefs.getString("notified_order", null)
            ?.split(',')
            ?.filter { it.isNotBlank() }
            ?: prefs.getStringSet("notified_ids", emptySet()).orEmpty().toList()
        set(value) = prefs.edit {
            putString("notified_order", value.distinct().take(MAX_TRACKED).joinToString(","))
            remove("notified_ids")
        }

    fun accountSeeded(accountId: String): Boolean = prefs.getBoolean("$SEED_PREFIX$accountId", false)

    fun setAccountSeeded(accountId: String, value: Boolean) = prefs.edit { putBoolean("$SEED_PREFIX$accountId", value) }

    fun accountSeenIds(accountId: String): Set<String> = prefs.getStringSet("$SEEN_PREFIX$accountId", emptySet()).orEmpty().toSet()

    fun setAccountSeenIds(accountId: String, value: Set<String>) = prefs.edit { putStringSet("$SEEN_PREFIX$accountId", value.take(MAX_TRACKED).toSet()) }

    fun clearAccount(accountId: String) = prefs.edit {
        remove("$SEED_PREFIX$accountId")
        remove("$SEEN_PREFIX$accountId")
    }

    /** Deleted profiles leave no per-account tracking keys behind. */
    fun keepOnlyAccounts(accountIds: Set<String>) = prefs.edit {
        prefs.all.keys.forEach { key ->
            val id = when {
                key.startsWith(SEED_PREFIX) -> key.removePrefix(SEED_PREFIX)
                key.startsWith(SEEN_PREFIX) -> key.removePrefix(SEEN_PREFIX)
                else -> null
            }
            if (id != null && id !in accountIds) remove(key)
        }
    }

    /** Forces pending writes to disk before a short-lived background receiver finishes. */
    fun flush() {
        prefs.edit(commit = true) {}
    }

    private companion object {
        const val MAX_TRACKED = 500
        const val SEED_PREFIX = "acct_seeded_"
        const val SEEN_PREFIX = "acct_seen_"
    }
}
