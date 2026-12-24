package com.nonquest.app.discord

import android.content.Context
import android.view.View
import android.webkit.WebView

/**
 * Chromium stops the timers and network of a page it thinks nobody can see, and a running quest needs both.
 * It judges that by the window alone, and a page taken out of its window stays paused for good. So a closed page
 * is parked off screen in the same window, and a running queue hides the fact that the window itself went away.
 */
internal class DiscordWebView(context: Context) : WebView(context) {
    private var windowState = View.VISIBLE

    var keepRunning = false
        set(value) {
            if (field == value) return
            field = value
            super.onWindowVisibilityChanged(if (value) View.VISIBLE else windowState)
        }

    override fun onWindowVisibilityChanged(visibility: Int) {
        windowState = visibility
        super.onWindowVisibilityChanged(if (keepRunning) View.VISIBLE else visibility)
    }
}
