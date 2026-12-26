package com.nonquest.app.ui.queue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.AppPrefs
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.ValueRow
import com.nonquest.app.ui.common.ValueSheet
import com.nonquest.app.ui.quests.QuestView
import com.nonquest.app.ui.theme.alert

/** The speed stands where its effect shows: with the quest that runs and the ones after it. */
@Composable
fun VideoSpeedRow(view: QuestView, modifier: Modifier = Modifier, onChoose: () -> Unit) = ValueRow(
    Icons.Outlined.Speed, tr("Video speed"),
    when {
        view.slowed -> tr("Discord refused %sx. This video runs at 1x.", view.speed)
        view.videos == 0 -> tr("Only for Watch quests")
        view.videos == 1 -> tr("For 1 video in the queue")
        else -> tr("For %s videos in the queue", view.videos)
    },
    "${view.speed}x", marked = view.speed > 1, changeLabel = tr("Change the speed"), modifier = modifier, onClick = onChoose
)

@Composable
fun VideoSpeedSheet(view: QuestView, onDismiss: () -> Unit) = ValueSheet(tr("Video speed"), tr("Only for Watch quests. Play and Stream quests run at normal speed."), onDismiss) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AppPrefs.VIDEO_SPEEDS.forEach { value -> SpeedChoice(value, value == view.speed, Modifier.weight(1f)) { view.onSpeed(value) } }
    }
    AnimatedVisibility(view.speed > 1, enter = Motion.folderEnter(), exit = Motion.folderExit()) {
        Row(Modifier.padding(top = 18.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = scheme.alert, modifier = Modifier.size(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("Higher risk for your account"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = scheme.alert)
                Text(tr("If Discord refuses the speed, nonquest goes back to 1x by itself."), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SpeedChoice(value: Int, picked: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (picked) scheme.onPrimary else scheme.onSurface
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(if (picked) scheme.primary else scheme.surfaceContainerHighest).selectable(picked, role = Role.RadioButton, onClick = onClick).padding(vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("${value}x", color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(if (value == 1) tr("Normal") else if (value == 2) tr("Faster") else tr("Fastest"), color = ink, style = MaterialTheme.typography.bodySmall)
    }
}
