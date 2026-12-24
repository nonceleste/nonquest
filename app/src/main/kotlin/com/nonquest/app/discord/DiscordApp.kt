package com.nonquest.app.discord

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** The official Discord app. It is where most people are signed in already, so claiming there needs the fewest steps. */
object DiscordApp {
    private const val PACKAGE = "com.discord"

    fun isInstalled(context: Context): Boolean = context.packageManager.getLaunchIntentForPackage(PACKAGE) != null

    /** Opens the quest itself when the app accepts the link, and otherwise just the app. */
    fun openQuest(context: Context, id: String): Boolean {
        val link = Intent(Intent.ACTION_VIEW, Uri.parse(questUrl(id))).setPackage(PACKAGE)
        return listOfNotNull(link, context.packageManager.getLaunchIntentForPackage(PACKAGE)).any { start(context, it) }
    }

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
