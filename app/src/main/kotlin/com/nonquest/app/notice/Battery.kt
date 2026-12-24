package com.nonquest.app.notice

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/** Many phones close apps soon after the screen turns off, unless the user exempts them. */
object Battery {
    fun isExempt(context: Context): Boolean = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    // Google Play limits this request, but nonquest is not on Play, and a queue is a long task the user started.
    @SuppressLint("BatteryLife")
    fun ask(context: Context) {
        val app = Uri.parse("package:${context.packageName}")
        listOf(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app)
        ).any { open(context, it) }
    }

    private fun open(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
