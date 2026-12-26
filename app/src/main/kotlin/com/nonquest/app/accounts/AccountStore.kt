package com.nonquest.app.accounts

import android.content.Context
import androidx.core.content.edit
import androidx.webkit.Profile
import com.nonquest.app.quests.ClaimPlace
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

    fun setClaimPlace(place: ClaimPlace?) = change { update(activeId) { it.copy(claimPlace = place) } }

    // Version 0.1.0 had one account in WebView's default profile, so that profile becomes the first account.
    private fun load(): Accounts =
        prefs.getString(KEY, null)?.let { raw -> runCatching { json.decodeFromString<Accounts>(raw) }.getOrNull() }?.takeIf { it.isValid() }
            ?: Accounts.first(Profile.DEFAULT_PROFILE_NAME, signedIn = prefs.getBoolean("has_session", false))

    private fun sharedClaimPlace(): ClaimPlace? = ClaimPlace.entries.find { it.name == prefs.getString(OLD_PLACE, null) }
        // Version 0.0.1 had a switch, which only counts when the user touched it.
        ?: if (OLD_SWITCH !in prefs) null else if (prefs.getBoolean(OLD_SWITCH, false)) ClaimPlace.HERE else ClaimPlace.APP

    init {
        sharedClaimPlace()?.let { shared -> change { withClaimPlace(shared) } }
        if (OLD_PLACE in prefs || OLD_SWITCH in prefs) prefs.edit { remove(OLD_PLACE).remove(OLD_SWITCH) }
    }

    private companion object {
        const val KEY = "accounts"
        const val OLD_PLACE = "claim_place"
        const val OLD_SWITCH = "claim_here"
    }
}
