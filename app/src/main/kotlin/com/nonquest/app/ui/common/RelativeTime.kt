package com.nonquest.app.ui.common

import com.nonquest.app.i18n.AppLanguage
import com.nonquest.app.i18n.tr
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun formatRelativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val diff = now - timestamp
    return when {
        diff < 60_000 -> tr("Just now")
        diff < 3_600_000 -> tr("%sm ago", diff / 60_000)
        diff < 86_400_000 -> tr("%sh ago", diff / 3_600_000)
        else -> SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag(AppLanguage.current.code)).format(Date(timestamp))
    }
}
