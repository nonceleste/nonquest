package com.nonquest.app.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.GameStatus
import com.nonquest.app.status.MAX_HOURS
import com.nonquest.app.status.MAX_LINE_CHARS
import com.nonquest.app.status.PhotoPhase
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.status.StatusKind
import com.nonquest.app.status.TimeKind
import com.nonquest.app.status.cleanLink
import com.nonquest.app.ui.common.SubPageScaffold
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.quests.ConfirmDialog

@Composable
fun StatusPage(desk: StatusDesk, onPickGame: () -> Unit, onBack: () -> Unit) {
    val settings by desk.settings.collectAsStateWithLifecycle()
    val shown by desk.shown.collectAsStateWithLifecycle()
    val allowed by desk.watcher.allowed.collectAsStateWithLifecycle()
    val photo by desk.photo.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    var askingToPromote by remember { mutableStateOf(false) }
    val promoting by desk.promoting.collectAsStateWithLifecycle()
    var resetting by remember { mutableStateOf(false) }
    var picturing by rememberSaveable { mutableStateOf(false) }
    var resetCount by remember { mutableIntStateOf(0) }
    val phase by desk.phase.collectAsStateWithLifecycle()
    val report by desk.report.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    LifecycleResumeEffect(desk) {
        desk.watcher.refreshAccess()
        onPauseOrDispose {}
    }
    fun edit(change: GameStatus.() -> GameStatus) = desk.edit { it.copy(game = it.game.change()) }
    SubPageScaffold(tr("Discord status"), onBack) {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().background(scheme.surfaceContainer, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StatusPreview(shown, cleanLink(shown.game.image), settings.enabled || promoting, 72.dp, onPicture = if (shown.detected || promoting) null else ({ picturing = true }))
                if (!promoting) StatusButtons(settings.game) { changed -> edit { changed } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(phaseText(phase), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    StatusSwitch(desk)
                }
                when {
                    photo == PhotoPhase.SENDING -> tr("Uploading the photo")
                    photo == PhotoPhase.FAILED -> tr("The photo was not sent. Try again.")
                    report?.imageRefused == true -> tr("Discord did not take the picture.")
                    else -> null
                }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
            }
            Text(tr("Keep nonquest in your recent apps. Swiping it away ends the status."), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Toggle(
                tr("Show nonquest while quests run"),
                tr("Your status says Playing nonquest, with the logo and a link. Your own game comes first when the status is on."),
                settings.promote == true
            ) { on -> if (on) askingToPromote = true else desk.edit { it.copy(promote = false) } }
            Toggle(
                tr("Follow the game I play"),
                if (settings.detectGames && !allowed) tr("Usage access is still off, so nothing is detected yet.") else tr("On: the status changes by itself when you open a game. Off: only the game you fill in below shows."),
                settings.detectGames
            ) { on ->
                desk.edit { it.copy(detectGames = on) }
                asking = on && !allowed
            }
            if (settings.detectGames && !allowed) WideButton(tr("Allow usage access"), primary = false) { asking = true }
            Text(tr("Your own game"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            WideButton(tr("Pick a game"), icon = Icons.Rounded.Search, onClick = onPickGame)
            key(resetCount) {
                Menu(tr("Kind"), settings.game.kind, StatusKind.entries, { it.label }) { edit { copy(kind = it) } }
                Line(tr("Name of the game"), settings.game.name) { edit { copy(name = it) } }
                Line(tr("First line"), settings.game.first) { edit { copy(first = it) } }
                Line(tr("Second line"), settings.game.second) { edit { copy(second = it) } }
                Menu(tr("Time"), settings.game.time, TimeKind.entries, { it.label }) { edit { copy(time = it) } }
                if (settings.game.time == TimeKind.PLAYED || settings.game.time == TimeKind.LEFT) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Number(tr("Hours"), settings.game.hours, MAX_HOURS, Modifier.weight(1f)) { edit { copy(hours = it) } }
                    Number(tr("Minutes"), settings.game.minutes, 59, Modifier.weight(1f)) { edit { copy(minutes = it) } }
                }
            }
            WideButton(tr("Reset"), Modifier.padding(top = 8.dp), primary = false, enabled = settings.game != GameStatus(), icon = Icons.Rounded.RestartAlt) { resetting = true }
        }
    }
    if (resetting) ConfirmDialog(
        title = tr("Reset your own game?"),
        detail = tr("This clears the name, lines, picture, time, and buttons. The switches stay as they are."),
        confirm = tr("Reset"),
        onConfirm = { resetting = false; resetCount++; desk.reset() },
        onDismiss = { resetting = false },
        danger = true
    )
    if (askingToPromote) PromoteDialog { yes -> askingToPromote = false; if (yes) desk.edit { it.copy(accepted = true, promote = true) } }
    if (picturing) PictureSheet(desk, settings.game.image, onDismiss = { picturing = false })
    if (asking) ConfirmDialog(
        title = tr("Allow usage access?"),
        detail = tr("Android needs this so nonquest can see which game is open. nonquest looks only for games. The list of your apps stays on this phone, and only the name and picture of the open game go to Discord."),
        confirm = tr("Open settings"),
        onConfirm = { asking = false; desk.watcher.askAccess() },
        onDismiss = { asking = false },
        dismissLabel = tr("Not now")
    )
}

@Composable
private fun Toggle(title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onCheckedChange = null)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Menu(title: String, picked: T, choices: List<T>, label: (T) -> String, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(open, { open = it }) {
        OutlinedTextField(
            tr(label(picked)), {}, Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable), readOnly = true, singleLine = true, label = { Text(title) },
            shape = RoundedCornerShape(12.dp), trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) }
        )
        ExposedDropdownMenu(open, { open = false }, shape = RoundedCornerShape(14.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 0.dp, shadowElevation = 0.dp) {
            choices.forEach { choice -> DropdownMenuItem({ Text(tr(label(choice))) }, { open = false; onPick(choice) }) }
        }
    }
}

@Composable
private fun Number(label: String, saved: Int, max: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    var value by rememberSaveable { mutableStateOf(if (saved == 0) "" else saved.toString()) }
    OutlinedTextField(
        value, { typed -> typed.filter(Char::isDigit).take(3).let { if ((it.toIntOrNull() ?: 0) <= max) { value = it; onChange(it.toIntOrNull() ?: 0) } } }, modifier, label = { Text(label) }, placeholder = { Text("0") },
        singleLine = true, shape = RoundedCornerShape(12.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

/** Keeps its own copy of the text, because a value that comes back late would move the cursor. */
@Composable
private fun Line(label: String, saved: String, onChange: (String) -> Unit) {
    var value by rememberSaveable { mutableStateOf(saved) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(saved) { if (!typing) value = saved }
    OutlinedTextField(
        value, { value = it.take(MAX_LINE_CHARS); onChange(value) }, Modifier.fillMaxWidth().onFocusChanged { typing = it.isFocused }, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(12.dp)
    )
}
