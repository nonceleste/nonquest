package com.nonquest.app.accounts

import android.content.Context
import androidx.core.content.edit
import androidx.webkit.Profile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("app", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val _accounts = MutableStateFlow(load())
    val accounts: StateFlow<Accounts> = _accounts.asStateFlow()

    fun change(block: Accounts.() -> Accounts) {
        val next = _accounts.value.block()
        if (next == _accounts.value) return
        prefs.edit { putString(KEY, json.encodeToString(next)) }
        _accounts.value = next
    }

    // Version 0.1.0 had one account in WebView's default profile, so that profile becomes the first account.
    private fun load(): Accounts =
        prefs.getString(KEY, null)?.let { raw -> runCatching { json.decodeFromString<Accounts>(raw) }.getOrNull() }?.takeIf { it.isValid() }
            ?: Accounts.first(Profile.DEFAULT_PROFILE_NAME, signedIn = prefs.getBoolean("has_session", false))

    private companion object {
        const val KEY = "accounts"
    }
}
