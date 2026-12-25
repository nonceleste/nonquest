package com.nonquest.app.discord

enum class DiagEvent {
    SIGN_IN_START,
    WIPED,
    TOKEN_GIVEN,
    TOKEN_INJECT_FAILED,
    TOKEN_REFUSED,
    TOKEN_OK,
    PAGE_LOADED,
    PAGE_ERROR,
    SESSION,
    DISCORD_ERROR,
    RENDERER_GONE
}

class Diagnostics(
    private val now: () -> Long = System::currentTimeMillis,
    private val size: Int = 200,
    private val mirror: ((String) -> Unit)? = null
) {
    private val lines = ArrayDeque<String>(size)

    fun record(event: DiagEvent, code: Int = 0) {
        val line = "${now()} ${event.name} $code"
        synchronized(lines) {
            if (lines.size >= size) lines.removeFirst()
            lines.addLast(line)
        }
        mirror?.invoke(line)
    }

    fun export(): String = synchronized(lines) { lines.joinToString("\n") }
}
