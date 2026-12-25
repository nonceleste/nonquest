package com.nonquest.app.ui.quests

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import kotlinx.coroutines.delay

/** The milliseconds until [until], counted down every second, or 0 when it has passed. */
@Composable
fun millisUntil(until: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        now = System.currentTimeMillis()
        while (until > now) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    return (until - now).coerceAtLeast(0)
}

fun waitLabel(millis: Long): String {
    val seconds = millis / 1000
    return when {
        seconds >= 3600 -> tr("%s h %s min", seconds / 3600, seconds % 3600 / 60)
        seconds >= 60 -> tr("%s min", seconds / 60)
        else -> tr("%s sec", seconds)
    }
}

/** When Discord lets this account join again. It stands only beside the quests that need it. */
@Composable
fun JoinClock(until: Long) {
    val left = millisUntil(until)
    if (left == 0L) return
    val label = waitLabel(left)
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = tr("You can join new quests in %s.", label)
    Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}
