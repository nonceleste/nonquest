package com.nonquest.app.discord

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** The official Discord app. It is where most people are signed in already, so claiming there needs the fewest steps. */
object DiscordApp {
    private const val PACKAGE = "com.discord"

    fun isInstalled(context: Context): Boolean = context.packageManager.getLaunchIntentForPackage(PACKAGE) != null

    /** Opens the quest directly in the Discord app, falling back to the web link or app launch. */
    fun openQuest(context: Context, id: String): Boolean {
        val deep = if (id.isNotEmpty() && id.all(Char::isDigit)) Intent(Intent.ACTION_VIEW, Uri.parse(questDeepLink(id))).setPackage(PACKAGE) else null
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(questUrl(id))).setPackage(PACKAGE)
        return listOfNotNull(deep, web, context.packageManager.getLaunchIntentForPackage(PACKAGE)).any { start(context, it) }
    }

    /** The first address skips the question which of two Discord apps to use. */
    fun openServer(context: Context): Boolean =
        listOf("discord://app/invite/$SERVER_CODE", SERVER_PAGE).any { start(context, Intent(Intent.ACTION_VIEW, Uri.parse(it)).setPackage(PACKAGE)) }

    fun open(context: Context): Boolean = context.packageManager.getLaunchIntentForPackage(PACKAGE)?.let { start(context, it) } == true

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
