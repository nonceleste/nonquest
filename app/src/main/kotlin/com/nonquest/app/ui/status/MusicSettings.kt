package com.nonquest.app.ui.status

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.nonquest.app.discord.DiscordApp
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.MusicApp
import com.nonquest.app.status.SPOTIFY
import com.nonquest.app.status.SpotifyWay
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.status.StatusSettings
import com.nonquest.app.status.follows
import com.nonquest.app.status.withMusicApp
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.PickRow
import com.nonquest.app.ui.common.TileIcon
import com.nonquest.app.ui.common.TileLine
import com.nonquest.app.ui.common.ValueSheet
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.common.discordIcon
import com.nonquest.app.ui.quests.DoneGreen
import kotlinx.coroutines.delay

/** The song that plays on this phone as the status: the switch, the access it needs, and which apps count. */
@Composable
fun MusicSettings(desk: StatusDesk, account: String) {
    val settings by desk.settings.collectAsStateWithLifecycle()
    val allowed by desk.music.allowed.collectAsStateWithLifecycle()
    var asking by rememberSaveable { mutableStateOf(false) }
    var asked by rememberSaveable { mutableStateOf(false) }
    LifecycleResumeEffect(desk) {
        desk.music.refreshAccess()
        onPauseOrDispose {}
    }
    Toggle(
        tr("Follow the music I play"),
        if (settings.detectMusic && !allowed) tr("Notification access is still off, so no song is detected yet.") else tr("The status changes with every song and goes away when you pause."),
        settings.detectMusic
    ) { on ->
        desk.edit { it.copy(detectMusic = on) }
        asking = on && !allowed
    }
    if (settings.detectMusic && !allowed) {
        WideButton(tr("Allow notification access"), primary = false) { asking = true }
        if (asked) Blocked(desk.music::openAppInfo)
    }
    if (settings.detectMusic && allowed) MusicApps(desk, settings, account)
    if (asking) AccessDialog(onOpen = { asking = false; asked = true; desk.music.askAccess() }, onDismiss = { asking = false })
}

/** Android 13 and newer keep this switch gray for apps from outside the Play Store until the user frees it. */
@Composable
private fun Blocked(onOpenInfo: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
        tr("Is the switch gray, or does Android talk about a restricted setting? Open the app info, tap the three dots at the top, then Allow restricted settings. After that, try again."),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    TextButton(onOpenInfo) { Text(tr("Open the app info"), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold) }
}

@Composable
private fun AccessDialog(onOpen: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(tr("Allow notification access?")) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Android asks for this before an app may know which song is playing."))
            Point(Icons.Rounded.Check, tr("nonquest reads only the title, artist, album, and length from the music player."))
            Point(Icons.Rounded.Check, tr("nonquest does not read, store, or send your notifications."))
            Point(Icons.Outlined.Language, tr("The title and artist go to Apple to find the cover, and the song goes to Discord."))
        }
    },
    confirmButton = { ActionButton(onOpen, primary = true) { Text(tr("Open settings")) } },
    dismissButton = { TextButton(onDismiss) { Text(tr("Not now"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
)

@Composable
private fun Point(icon: ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(icon, contentDescription = null, tint = if (icon == Icons.Rounded.Check) DoneGreen else MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
    Text(text)
}

@Composable
private fun MusicApps(desk: StatusDesk, settings: StatusSettings, account: String) {
    val lifecycle = LocalLifecycleOwner.current
    val apps by produceState<List<MusicApp>?>(null, desk, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = desk.music.apps()
                delay(3_000)
            }
        }
    }
    var linking by rememberSaveable { mutableStateOf(false) }
    if (linking) SpotifySheet(settings.spotify, account, onPick = { way -> desk.edit { it.copy(spotify = way) } }, onDismiss = { linking = false })
    Text(tr("Music apps on this phone"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (apps?.isEmpty() == true) Text(tr("No music app was found. Play a song, and its app shows here."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    var all by rememberSaveable { mutableStateOf(false) }
    val found = apps.orEmpty().sortedBy { !it.playing && !(it.packageName == SPOTIFY && settings.spotify == null) }
    val long = found.size > SHORT_LIST + 1
    (if (long && !all) found.take(SHORT_LIST) else found).forEach { app ->
        val detail = when {
            app.packageName == SPOTIFY && settings.spotify == SpotifyWay.DISCORD -> tr("Left to Discord")
            app.packageName == SPOTIFY && settings.spotify == SpotifyWay.OFF -> tr("Off")
            app.playing -> tr("Playing now")
            app.packageName == SPOTIFY && settings.spotify == null -> tr("Can be linked through Discord")
            app.known -> tr("Music app")
            else -> tr("Plays sound, but is not a music app")
        }
        val on = settings.follows(app.packageName, app.known)
        if (app.packageName == SPOTIFY) AppRow(app, detail, Modifier) {
            val label = if (settings.spotify == null) tr("Link") else tr("Change")
            ActionButton({ linking = true }, Modifier.semantics { contentDescription = "$label, ${app.label}" }, primary = settings.spotify == null) { Text(label) }
        }
        else AppRow(app, detail, Modifier.toggleable(on, role = Role.Switch) { value -> desk.edit { it.withMusicApp(app.packageName, value) } }) { Switch(on, onCheckedChange = null) }
    }
    if (long) TextButton({ all = !all }) { Text(if (all) tr("Show less") else tr("Show all %s", found.size), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold) }
}

private const val SHORT_LIST = 4

@Composable
private fun AppRow(app: MusicApp, detail: String, modifier: Modifier, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().then(modifier).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
) {
    val packages = LocalContext.current.packageManager
    val icon = remember(app.packageName) { runCatching { packages.getApplicationIcon(app.packageName).toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull() }
    if (icon == null) Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(40.dp)) else Image(icon, contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)))
    Column(Modifier.weight(1f)) {
        Text(app.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    end()
}

private const val ICON_PX = 120

/** Discord's own link is the official way, and it needs nothing from nonquest after that. */
@Composable
private fun SpotifySheet(way: SpotifyWay?, account: String, onPick: (SpotifyWay) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val installed = remember { DiscordApp.isInstalled(context) }
    ValueSheet(tr("Spotify is on this phone"), tr("Link it once, and Discord shows your songs by itself."), onDismiss) {
        Column(Modifier.selectableGroup()) {
            PickRow(tr("Through Discord"), tr("Discord\u2019s own way. nonquest then leaves Spotify out, so it does not show twice."), way == SpotifyWay.DISCORD, art = { TileIcon(Icons.Rounded.Link) }) { onPick(SpotifyWay.DISCORD) }
            TileLine()
            PickRow(tr("Only nonquest"), tr("Without linking an account, the same as other music apps."), way == SpotifyWay.NONQUEST, art = { TileIcon(Icons.Rounded.MusicNote) }) { onPick(SpotifyWay.NONQUEST) }
            TileLine()
            PickRow(tr("Do not show"), tr("Spotify stays out of your status."), way == SpotifyWay.OFF, art = { TileIcon(Icons.Rounded.MusicOff) }) { onPick(SpotifyWay.OFF) }
        }
        if (way == SpotifyWay.DISCORD) {
            Text(tr("In the Discord app, signed in as %s: open Settings, then Connections, tap Add, and pick Spotify. nonquest never sees that password.", account), Modifier.padding(vertical = 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (installed) WideButton(tr("Open the Discord app"), icon = discordIcon()) { onDismiss(); DiscordApp.open(context) } else WideButton(tr("Done"), onClick = onDismiss)
        } else if (way != null) WideButton(tr("Done"), Modifier.padding(top = 10.dp), onClick = onDismiss)
    }
}
