package com.nonquest.app

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.quests.ClaimPlace
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPrefs(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    private val _welcomed = MutableStateFlow(store.getBoolean("welcomed", false))
    val welcomed = _welcomed.asStateFlow()

    private val _darkTheme = MutableStateFlow(store.getBoolean("dark_theme", true))
    val darkTheme = _darkTheme.asStateFlow()

    private val _followSystem = MutableStateFlow(store.getBoolean("follow_system", false))
    val followSystem = _followSystem.asStateFlow()

    private val _claimPlace = MutableStateFlow(ClaimPlace.entries.find { it.name == store.getString("claim_place", null) } ?: oldClaimPlace())
    val claimPlace = _claimPlace.asStateFlow()

    // Version 0.0.1 had a switch, which only counts when the user touched it.
    private fun oldClaimPlace(): ClaimPlace? =
        if ("claim_here" !in store) null else if (store.getBoolean("claim_here", false)) ClaimPlace.HERE else ClaimPlace.APP

    var updateCheckedAt: Long
        get() = store.getLong("update_checked_at", 0)
        set(value) = store.edit { putLong("update_checked_at", value) }

    /** Android's own question comes at the first queue. After that it is a row under More, Quests. */
    var noticesAsked: Boolean
        get() = store.getBoolean("notices_asked", false)
        set(value) = store.edit { putBoolean("notices_asked", value) }

    /** The battery question comes once. After that it is a row under More, Quests. */
    var batteryAsked: Boolean
        get() = store.getBoolean("battery_asked", false)
        set(value) = store.edit { putBoolean("battery_asked", value) }

    val language: AppLanguage get() = AppLanguage.fromCode(store.getString("language", null) ?: Locale.getDefault().language.replace("in", "id"))

    fun setLanguage(language: AppLanguage) {
        store.edit { putString("language", language.code) }
        AppLanguage.current = language
    }

    fun setWelcomed(value: Boolean = true) = save("welcomed", value, _welcomed)

    /** Null asks again at the next claim. */
    fun setClaimPlace(value: ClaimPlace?) {
        store.edit {
            remove("claim_here")
            putString("claim_place", value?.name)
        }
        _claimPlace.value = value
    }

    fun setDarkTheme(value: Boolean) = save("dark_theme", value, _darkTheme)
    fun setFollowSystem(value: Boolean) = save("follow_system", value, _followSystem)

    fun isGuideSeen(id: String): Boolean = id in store.getStringSet("seen_guides", emptySet()).orEmpty()

    fun markGuideSeen(id: String) {
        val seen = store.getStringSet("seen_guides", emptySet()).orEmpty()
        store.edit { putStringSet("seen_guides", seen + id) }
    }

    private fun save(key: String, value: Boolean, flow: MutableStateFlow<Boolean>) {
        if (flow.value == value) return
        store.edit { putBoolean(key, value) }
        flow.value = value
    }
}
