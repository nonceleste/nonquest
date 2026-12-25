package com.nonquest.app.discord

class TokenSignIn {
    private var token: String? = null
    private var judging = false
    private var attempt = 0

    fun start(clean: String): Int {
        token = clean
        judging = false
        return ++attempt
    }

    fun isCurrent(id: Int): Boolean = id == attempt && token != null

    fun take(url: String?): String? {
        if (url != DISCORD_SIGN_IN) return null
        return token?.also {
            token = null
            judging = true
        }
    }

    fun refused(message: PageMessage, next: SessionPhase): Boolean? {
        if (!judging) return null
        val result = when {
            next == SessionPhase.SIGNED_OUT -> true
            message is PageMessage.Quests -> false
            message is PageMessage.Error -> false
            else -> return null
        }
        judging = false
        return result
    }

    fun failInjection(): Boolean {
        if (!judging) return false
        judging = false
        return true
    }

    fun cancel() {
        token = null
        judging = false
        attempt++
    }
}
