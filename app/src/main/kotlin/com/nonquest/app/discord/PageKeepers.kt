package com.nonquest.app.discord

/** What needs Discord's page to run while nobody looks at it. */
enum class PageKeeper { QUEUE, STATUS, ACTIVITY }

/** The page rests only when nothing needs it any more, so one feature cannot stop the page under another. */
class PageKeepers(private val onChange: (Boolean) -> Unit) {
    private val active = mutableSetOf<PageKeeper>()
    val any: Boolean get() = active.isNotEmpty()

    fun set(keeper: PageKeeper, on: Boolean) {
        val before = any
        if (on) active += keeper else active -= keeper
        if (any != before) onChange(any)
    }
}
