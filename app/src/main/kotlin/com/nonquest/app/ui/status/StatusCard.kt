package com.nonquest.app.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.ShownGame
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.status.StatusKind
import com.nonquest.app.status.StatusPhase
import com.nonquest.app.status.TimeSpan
import com.nonquest.app.status.cleanLink
import com.nonquest.app.status.seconds
import com.nonquest.app.status.span
import com.nonquest.app.ui.common.pressClickable
import com.nonquest.app.ui.quests.ConfirmDialog
import java.time.ZoneId
import kotlinx.coroutines.delay

/** The status on the profile page: what shows, and whether it shows. A tap opens its settings. */
@Composable
fun StatusCard(desk: StatusDesk, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val settings by desk.settings.collectAsStateWithLifecycle()
    val shown by desk.shown.collectAsStateWithLifecycle()
    val promoting by desk.promoting.collectAsStateWithLifecycle()
    Column(
        modifier.fillMaxWidth().pressClickable(onClick = onOpen).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Discord status"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            StatusSwitch(desk, onIncomplete = onOpen)
        }
        StatusPreview(shown, cleanLink(shown.game.image), settings.enabled || promoting, 52.dp)
    }
}

/** Turning it on the first time asks about the risk, once for each profile. */
@Composable
fun StatusSwitch(desk: StatusDesk, onIncomplete: () -> Unit = {}) {
    val settings by desk.settings.collectAsStateWithLifecycle()
    val promoting by desk.promoting.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    val label = tr("Discord status")
    fun turnOn() {
        desk.edit { it.copy(enabled = true, accepted = true) }
        if (desk.settings.value.run { !isComplete && !followsGames && !detectMusic }) onIncomplete()
    }
    Switch(settings.enabled || promoting, { on -> if (!on) desk.turnOff() else if (settings.accepted) turnOn() else asking = true }, Modifier.semantics { contentDescription = label })
    if (asking) ConfirmDialog(
        title = tr("Show a status on Discord?"),
        detail = tr("Discord does not support this and may restrict your account. Anyone who can see your profile sees the status. You accept this risk."),
        confirm = tr("Accept and turn on"),
        onConfirm = { asking = false; turnOn() },
        onDismiss = { asking = false }
    )
}

/** Everyone who sees the profile learns that it runs quests with nonquest, so the user decides once for each profile. */
@Composable
fun PromoteDialog(onAnswer: (Boolean) -> Unit) = ConfirmDialog(
    title = tr("Show nonquest while quests run?"),
    detail = tr("While quests run, your status shows Playing nonquest with a link. Others and Discord can see it, and Discord may restrict your account. You accept this risk."),
    confirm = tr("Accept and show"),
    onConfirm = { onAnswer(true) },
    onDismiss = { onAnswer(false) },
    dismissLabel = tr("No thanks")
)

@Composable
fun StatusPreview(shown: ShownGame, image: Any?, running: Boolean, picture: Dp, onPicture: (() -> Unit)? = null) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val scheme = MaterialTheme.colorScheme
    val game = shown.game
    Box(if (onPicture == null) Modifier else Modifier.pressClickable(onClick = onPicture)) {
        Box(Modifier.size(picture).clip(RoundedCornerShape(10.dp)).background(scheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
            if (image == null) Icon(if (game.kind == StatusKind.LISTENING) Icons.Rounded.MusicNote else Icons.Rounded.SportsEsports, contentDescription = null, tint = scheme.onSurface, modifier = Modifier.size(picture / 2))
            else AsyncImage(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (onPicture != null) Icon(
            Icons.Rounded.PhotoCamera, contentDescription = tr("Change the picture"), tint = scheme.onPrimary,
            modifier = Modifier.align(Alignment.BottomEnd).offset(5.dp, 5.dp).size(26.dp).background(scheme.primary, CircleShape).padding(5.dp)
        )
    }
    Column(Modifier.weight(1f)) {
        if (shown.until > 0) {
            SongLines(shown, running)
            return@Column
        }
        Text(tr(game.kind.label), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Text(game.name.ifBlank { tr("Nothing set yet") }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        listOf(game.first, game.second).filter { it.isNotBlank() }.forEach { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (running && game.name.isNotBlank()) clockText(game.span(shown.startedAt, ZoneId.systemDefault()))?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
    }
}

/** A song with the bar that Discord draws below it. */
@Composable
private fun SongLines(shown: ShownGame, running: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val song = shown.game
    Text(tr("Listening to %s", song.name), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(song.first, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (song.second.isNotBlank()) Text(song.second, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (!running) return
    val now by secondsClock(shown.startedAt)
    val length = (shown.until - shown.startedAt).coerceAtLeast(1)
    val place = (now - shown.startedAt).coerceIn(0, length)
    Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(clockLabel(place / 1000), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(scheme.surfaceContainerHighest)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(place.toFloat() / length).background(scheme.onSurface))
        }
        Text(clockLabel(length / 1000), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

/** The time now, renewed at every full second after [from]. */
@Composable
private fun secondsClock(from: Long) = produceState(System.currentTimeMillis(), from) {
    while (true) {
        value = System.currentTimeMillis()
        delay(1000 - (value - from).mod(1000L))
    }
}

private fun clockLabel(seconds: Long): String {
    val hours = seconds / 3600
    return if (hours > 0) "%d:%02d:%02d".format(hours, seconds / 60 % 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
private fun clockText(span: TimeSpan): String? {
    val now by secondsClock(span.start + span.end)
    return span.seconds(now)?.let(::clockLabel)
}

@Composable
fun phaseText(phase: StatusPhase): String = when (phase) {
    StatusPhase.OFF -> tr("Off")
    StatusPhase.INCOMPLETE -> tr("Fill in a name first.")
    StatusPhase.WAITING -> tr("Waiting for a game or music")
    StatusPhase.STARTING -> tr("Connecting to Discord")
    StatusPhase.SHOWN -> tr("Sent to Discord")
    StatusPhase.HIDDEN -> tr("Discord hides it. Turn on activity sharing in Discord\u2019s settings, and do not appear invisible.")
    StatusPhase.FAILED -> tr("Discord rejected this status. Try again later.")
}
