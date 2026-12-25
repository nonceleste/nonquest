package com.nonquest.app.ui.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.discord.tokenConsoleSnippet
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.SubPageScaffold

private class GuideTopic(val icon: ImageVector, val title: String, val summary: String, val steps: List<String>, val snippet: String? = null)

private fun guideTopics() = listOf(
    GuideTopic(Icons.Outlined.Key, tr("Sign in"), tr("On Discord\u2019s own page"), listOf(
        tr("Tap your profile, then Sign in. Discord\u2019s own page opens."),
        tr("Your password manager can fill in the fields. Tap a field to see what it offers."),
        tr("With Discord on another phone, tap QR code and scan it there."),
        tr("Passkeys work only in Discord\u2019s own app, because Discord allows no other app to use them."),
        tr("After signing in, tap See quests at the bottom."),
        tr("nonquest does not store your password or token.")
    )),
    GuideTopic(Icons.Outlined.Password, tr("Sign in with a token"), tr("When Discord\u2019s page does not work for you"), listOf(
        tr("A token opens the whole account, so never share it."),
        tr("On a PC or laptop, open discord.com in a browser and sign in. Press F12 (or Ctrl+Shift+I), open Console, type allow pasting if asked, and run the command below to copy your token."),
        tr("Or open Network in F12, pick an api request, and copy the authorization header."),
        tr("Tokens from Discord\u2019s computer app starting with dQw4w9WgXcQ: are locked to that computer and do not work here.")
    ), snippet = tokenConsoleSnippet()),
    GuideTopic(Icons.Outlined.Person, tr("Profiles"), tr("Separate accounts that never mix"), listOf(
        tr("Tap the add button at the top right, then sign in with your own account."),
        tr("One profile is active at a time. The others stay signed in."),
        tr("Tap a profile to see the quests of that account."),
        tr("The three dots on the page of a profile let you rename it, sign out, or delete it.")
    )),
    GuideTopic(Icons.Outlined.PlayCircle, tr("Run quests"), tr("Watch, Play, and Stream quests"), listOf(
        tr("Tap Start on a quest, or tap Pick on several and start them together."),
        tr("They run one after another in real time, also with the screen off when your phone allows it."),
        tr("nonquest joins all of them first. The Queue tab then shows the quest that runs now and the ones after it."),
        tr("Discord warns accounts for unusual quest activity and may then limit their quests. If you get that message, stop using nonquest."),
        tr("Play and Stream quests can get your account signed out or restricted. Playing on your computer is the safer way.")
    )),
    GuideTopic(Icons.Outlined.CardGiftcard, tr("Claim rewards"), tr("In the Discord app or here"), listOf(
        tr("Tap Claim on a finished quest before the date shown there. Discord opens at that quest."),
        tr("Press the marked button there. If a captcha shows, solve it yourself."),
        tr("nonquest shows when the reward is yours, and Next takes you to the next one."),
        tr("Rewards you already have are under Claimed. Tap one to see it on Discord, for example to copy a code."),
        tr("With the Discord app installed, nonquest asks once where to claim. Change it under More, Quests.")
    )),
    GuideTopic(Icons.Outlined.Tune, tr("Sort and filter"), tr("Find the quest you want"), listOf(
        tr("Quests are grouped by what you can do with them."),
        tr("The button at the top right opens search, the order, the checklist to pick several quests, and Filter."),
        tr("Use Filter to choose rewards, tasks, and status.")
    )),
    GuideTopic(Icons.Outlined.Schedule, tr("Join limit"), tr("Discord limits how many quests you can join"), listOf(
        tr("The countdown shows when you can join again."),
        tr("With nonquest open, the queue then goes on by itself. Otherwise a notification brings you back."),
        tr("Quests you already joined still run.")
    )),
    GuideTopic(Icons.Outlined.BatteryAlert, tr("The queue stops with the screen off"), tr("Battery settings of your phone"), listOf(
        tr("Open More, then Quests, and allow it to run with the screen off."),
        tr("Infinix, Xiaomi, OPPO, vivo and similar phones also need autostart. Look for it in the settings under Apps or Battery."),
        tr("Do not swipe nonquest away while quests run.")
    )),
    GuideTopic(Icons.Outlined.CloudOff, tr("Discord does not load"), tr("Connection and WebView"), listOf(
        tr("Check your connection, then tap the refresh button."),
        tr("Update Android System WebView from the Play Store.")
    )),
    GuideTopic(Icons.Outlined.NewReleases, tr("Updates"), tr("Install new versions over the old one"), listOf(
        tr("nonquest looks for a new version once a day and marks the Updates tab."),
        tr("Open Updates and tap Download and install. Your profiles stay."),
        tr("Deleting the app first removes every profile and login.")
    )),
    GuideTopic(Icons.Outlined.DesktopWindows, tr("Play on PC?"), tr("How to finish game quests on a computer"), listOf(
        tr("Join the quest here, then play the game with Discord open on your computer."),
        tr("Open More, then Play on PC, for every step.")
    ))
)

@Composable
fun HelpPage(onBack: () -> Unit) {
    var open by rememberSaveable { mutableIntStateOf(-1) }
    SubPageScaffold(tr("Help & Guide"), onBack) {
        guideTopics().forEachIndexed { index, topic ->
            GuideRow(topic, expanded = index == open) { open = if (index == open) -1 else index }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun GuideRow(topic: GuideTopic, expanded: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (expanded) 180f else 0f, label = "guideArrow")
    ListItem(
        modifier = Modifier.clickable(onClick = onToggle),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(topic.icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
        headlineContent = { Text(topic.title, fontWeight = FontWeight.Medium) },
        supportingContent = { Text(topic.summary) },
        trailingContent = {
            Icon(
                Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) tr("Collapse") else tr("Expand"),
                modifier = Modifier.graphicsLayer { rotationZ = turn }
            )
        }
    )
    AnimatedVisibility(visible = expanded, enter = Motion.folderEnter(), exit = Motion.folderExit()) {
        Column(
            Modifier.fillMaxWidth().padding(start = 56.dp, end = 24.dp, top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            topic.steps.forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${index + 1}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    Text(step, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            topic.snippet?.let { code ->
                val clipboard = LocalClipboardManager.current
                var copied by remember { mutableStateOf(false) }
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(code, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.onSurface)
                    ActionButton({ clipboard.setText(AnnotatedString(code)); copied = true }, primary = false, icon = Icons.Outlined.ContentCopy) {
                        Text(if (copied) tr("Copied") else tr("Copy"))
                    }
                }
            }
        }
    }
}
