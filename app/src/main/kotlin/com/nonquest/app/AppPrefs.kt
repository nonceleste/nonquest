package com.nonquest.app

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.nonquest.app.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class AppPrefs(context: Context) {
    private val store: SharedPreferences = context.getSharedPreferences("app", Context.MODE_PRIVATE)

    private val _welcomed = MutableStateFlow(store.getBoolean("welcomed", false))
    val welcomed = _welcomed.asStateFlow()

    private val _darkTheme = MutableStateFlow(store.getBoolean("dark_theme", true))
    val darkTheme = _darkTheme.asStateFlow()

    private val _followSystem = MutableStateFlow(store.getBoolean("follow_system", false))
    val followSystem = _followSystem.asStateFlow()

    private val _claimHere = MutableStateFlow(store.getBoolean("claim_here", false))
    val claimHere = _claimHere.asStateFlow()

    /** True once GitHub showed the repository, so its links open a real page. */
    private val _repoPublic = MutableStateFlow(store.getBoolean("repo_public", false))
    val repoPublic = _repoPublic.asStateFlow()

    var updateCheckedAt: Long
        get() = store.getLong("update_checked_at", 0)
        set(value) = store.edit { putLong("update_checked_at", value) }

    val language: AppLanguage get() = AppLanguage.fromCode(store.getString("language", null) ?: Locale.getDefault().language.replace("in", "id"))

    fun setLanguage(language: AppLanguage) {
        store.edit { putString("language", language.code) }
        AppLanguage.current = language
    }

    fun setWelcomed(value: Boolean = true) = save("welcomed", value, _welcomed)
    fun setClaimHere(value: Boolean) = save("claim_here", value, _claimHere)
    fun setRepoPublic(value: Boolean) = save("repo_public", value, _repoPublic)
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
