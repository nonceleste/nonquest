package com.nonquest.app.ui.quests

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.discord.DiscordApp
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.QuestCategory
import com.nonquest.app.quests.QuestFilter
import com.nonquest.app.quests.QuestSort
import com.nonquest.app.quests.byCategory
import com.nonquest.app.quests.category
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.orbsFor
import com.nonquest.app.quests.sortedFor
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.visibleAt
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.queue.QueueState
import com.nonquest.app.ui.common.PillButton
import com.nonquest.app.ui.common.QuestImage
import com.nonquest.app.ui.common.WideButton
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay

/** Everything the quest lists show, read once for the Quests tab, the Queue tab, and the panel over Discord. */
class QuestView(
    val state: SessionState,
    val queue: QueueState,
    val selected: Set<String>,
    val sort: QuestSort,
    val filter: QuestFilter,
    val desk: QuestDesk,
    val onStarted: () -> Unit,
    onOpen: (Quest) -> Unit,
    onClaim: (Quest) -> Unit,
    onExplain: (Quest) -> Unit,
    val onOpenPc: () -> Unit
) {
    val actions = QuestRowActions(desk::toggle, onOpen, onClaim, onExplain)
    val picked = state.quests.filter { it.id in selected && it.canRun }
    /** How far the running quest is, or null when nothing runs. */
    val runningShare: Float? = (queue.running ?: queue.waiting.firstOrNull())?.takeIf { queue.isOpen }?.let { item ->
        state.quests.find { it.id == item.id }?.takeIf { it.target > 0 }?.let { (maxOf(item.value, it.progress) / it.target).toFloat() } ?: 0f
    }
    fun queued(quest: Quest) = queue.items.find { it.id == quest.id }?.takeIf { quest.canRun && (queue.isOpen || it.status == ItemStatus.FAILED) }
}

/** [onOpen] shows a quest on Discord's page inside nonquest. Claims go to the Discord app unless the user prefers that page. */
@Composable
fun rememberQuestView(state: SessionState, desk: QuestDesk, prefs: AppPrefs, onStarted: () -> Unit, onOpenPc: () -> Unit, onOpen: (Quest) -> Unit): QuestView {
    val context = LocalContext.current
    val queue by desk.queue.state.collectAsStateWithLifecycle()
    val selected by desk.selected.collectAsStateWithLifecycle()
    val sort by desk.sort.collectAsStateWithLifecycle()
    val filter by desk.filter.collectAsStateWithLifecycle()
    val claimHere by prefs.claimHere.collectAsStateWithLifecycle()
    var explained by remember { mutableStateOf<Quest?>(null) }
    explained?.let { quest ->
        ElsewhereDialog(quest, onOpen = { explained = null; onOpen(quest) }, onOpenPc = { explained = null; onOpenPc() }, onDismiss = { explained = null })
    }
    return QuestView(
        state, queue, selected, sort, filter, desk, onStarted, onOpen,
        onClaim = { quest -> if (claimHere || !DiscordApp.isInstalled(context) || !DiscordApp.openQuest(context, quest.id)) onOpen(quest) },
        onExplain = { explained = it },
        onOpenPc = onOpenPc
    )
}

/** Discord counts play time only from its own desktop app or a console, so the phone can join such a quest but not run it. */
@Composable
private fun ElsewhereDialog(quest: Quest, onOpen: () -> Unit, onOpenPc: () -> Unit, onDismiss: () -> Unit) {
    val computer = quest.category == QuestCategory.COMPUTER
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(if (computer) tr("This quest needs a computer") else tr("This quest needs a console or the game")) },
        text = {
            Text(
                if (computer) tr("Discord counts this only from its app on a computer, so a phone cannot run it. Join it here, then play with Discord open on your computer. The progress shows here too.")
                else tr("Discord counts this only from the console or the game itself, so a phone cannot run it. You can join it here. The progress shows here too.")
            )
        },
        confirmButton = { PillButton(onOpen, primary = true) { Text(if (quest.enrolled) tr("Open on Discord") else tr("Join on Discord")) } },
        dismissButton = {
            if (computer) TextButton(onOpenPc) { Text(tr("Play on PC"), color = MaterialTheme.colorScheme.secondary) }
            else TextButton(onDismiss) { Text(tr("Close"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    )
}

@Composable
fun rememberVisibleQuests(state: SessionState): List<Quest> = remember(state.quests) { state.quests.visibleAt(System.currentTimeMillis()) }

private const val SHORT_SECTION = 3

/** Quests grouped by what can be done with them. A long group starts short, so it never hides the ones below it. */
fun LazyListScope.questSections(view: QuestView, quests: List<Quest>, key: String, open: SnapshotStateMap<QuestCategory, Boolean>) {
    quests.filter(view.filter::accepts).sortedFor(view.sort).byCategory().forEach { (category, group) ->
        val all = open[category] == true || group.size <= SHORT_SECTION + 1
        item(key = "$key-title-$category") {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 4.dp).animateItem(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr(category.label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(group.size.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (category == QuestCategory.COMPUTER) {
            item(key = "$key-pc") {
                Row(
                    Modifier.animateItem().fillMaxWidth().padding(top = 6.dp, bottom = 4.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer).clickable(role = Role.Button, onClick = view.onOpenPc).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Outlined.DesktopWindows, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
                    Text(tr("Join here, then play on your PC"), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        questRows(view, if (all) group else group.take(SHORT_SECTION), key)
        if (group.size > SHORT_SECTION + 1) {
            item(key = "$key-more-$category") {
                TextButton({ open[category] = !all }, Modifier.animateItem()) {
                    Text(if (all) tr("Show less") else tr("Show all %s", group.size), color = MaterialTheme.colorScheme.secondary)
                }
            }
        }
    }
}

@Composable
fun rememberOpenSections(): SnapshotStateMap<QuestCategory, Boolean> = remember { mutableStateMapOf() }

fun LazyListScope.questRows(view: QuestView, quests: List<Quest>, key: String) {
    items(quests, key = { "$key-${it.id}" }) { quest ->
        QuestRow(
            quest, view.state.nitro, view.actions, Modifier.animateItem(),
            selected = quest.id in view.selected, queued = view.queued(quest)
        )
    }
}

/** Shown while quests are picked: what they give, how long they take, and the button that starts them. */
@Composable
fun StartBar(view: QuestView, modifier: Modifier = Modifier) {
    val picked = view.picked
    if (picked.isEmpty()) return
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val orbs = picked.sumOf { it.orbsFor(view.state.nitro) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("%s selected", picked.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(if (orbs > 0) tr("%s Orbs", formatCount(orbs)) else null, tr("about %s", durationLabel(picked.sumOf { it.secondsLeft }))).joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(view.desk::clear) { Text(tr("Clear"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        WideButton(if (view.queue.isOpen) tr("Add to the queue") else tr("Start")) { view.desk.start(); view.onStarted() }
    }
}

/** Limits that come from Discord. The countdown runs every second so the wait is never a mystery. */
@Composable
fun DiscordLimits(state: SessionState, modifier: Modifier = Modifier) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val until = maxOf(state.enrollBlockedUntil, state.suspendedUntil)
    LaunchedEffect(until) {
        while (until > now) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    when {
        state.suspendedUntil > now -> Notice(
            tr("Discord paused quests for this account"),
            tr("Quests are off until %s. nonquest cannot change this.", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(state.suspendedUntil))),
            modifier
        )
        state.enrollBlockedUntil > now -> Notice(
            tr("Discord\u2019s join limit is reached"),
            tr("You can join new quests in %s. Quests you already joined still run.", countdown(state.enrollBlockedUntil - now)),
            modifier
        )
    }
}

private fun countdown(millis: Long): String {
    val seconds = millis / 1000
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds % 3600 / 60, seconds % 60) else "%d:%02d".format(seconds / 60, seconds % 60)
}

@Composable
fun Notice(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The running queue as one card: the current quest, the time left for everything, and the controls. */
@Composable
fun QueueCard(view: QuestView, modifier: Modifier = Modifier) {
    val queue = view.queue
    if (!queue.isOpen) return
    val quests = view.state.quests
    val item = queue.running ?: queue.waiting.firstOrNull()
    val quest = quests.find { it.id == item?.id }
    val running = queue.phase == QueuePhase.RUNNING
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (quest != null && item != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                QuestImage(quest.image, 60.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    RewardTitle(quest, view.state.nitro)
                    Text(quest.subtitle(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val value = maxOf(item.value, quest.progress)
                    Text(
                        tr("%s of %s", durationLabel(value), durationLabel(quest.target)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            LinearProgressIndicator(progress = { (maxOf(item.value, quest.progress) / quest.target).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
        Text(
            listOf(if (running) tr("Running") else tr("Paused"), tr("%s left in the queue", queue.waiting.size + if (queue.running != null) 1 else 0), tr("about %s", durationLabel(queue.secondsLeft(quests)))).joinToString(", "),
            style = MaterialTheme.typography.bodyMedium
        )
        queue.notice?.let { Text(tr(it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton({ if (running) view.desk.queue.pause() else view.desk.queue.resume() }, Modifier.weight(1f), primary = true) { Text(if (running) tr("Pause") else tr("Resume"), maxLines = 1) }
            PillButton(view.desk.queue::skip) { Text(tr("Skip"), maxLines = 1) }
            PillButton(view.desk.queue::stop) { Text(tr("Stop"), maxLines = 1) }
        }
    }
}
