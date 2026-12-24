package com.nonquest.app.i18n

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class AppLanguage(val code: String, val label: String) {
    ENGLISH("en", "English"),
    INDONESIAN("id", "Indonesia");

    companion object {
        // Compose state, so every visible text redraws when the language changes.
        var current by mutableStateOf(ENGLISH)

        fun fromCode(code: String?): AppLanguage = entries.find { it.code == code } ?: ENGLISH
    }
}

/** English is both the key and the fallback. Each %s takes the next argument. */
fun tr(text: String, vararg args: Any?): String {
    val template = if (AppLanguage.current == AppLanguage.INDONESIAN) indonesianStrings[text] ?: text else text
    return args.fold(template) { filled, arg -> filled.replaceFirst("%s", arg.toString()) }
}
