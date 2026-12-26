package com.nonquest.app.ui.quests

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.AppPrefs
import com.nonquest.app.accounts.AccountStore
import com.nonquest.app.discord.DiscordApp
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.ClaimPlace
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.QuestCategory
import com.nonquest.app.quests.QuestEntry
import com.nonquest.app.quests.QuestFilter
import com.nonquest.app.quests.QuestSort
import com.nonquest.app.quests.claimPlace
import com.nonquest.app.quests.dateLabel
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.elapsedLabel
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.goal
import com.nonquest.app.quests.orbsFor
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.visibleAt
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.queue.QuestDesk
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.queue.QueueState
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.IconAction
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.QuestPicture
import com.nonquest.app.ui.common.discordIcon
import java.text.DateFormat
import java.util.Date

/** Everything the quest lists show, read once for the Quests tab, the Queue tab, and the panel over Discord. */
class QuestView(
    val state: SessionState,
    val queue: QueueState,
    val selected: Set<String>,
    val sort: QuestSort,
    val filter: QuestFilter,
    val desk: QuestDesk,
    /** How fast videos run, and how the user changes it. */
    val speed: Int,
    val onSpeed: (Int) -> Unit,
    val onStarted: () -> Unit,
    onOpen: (Quest) -> Unit,
    onClaim: (Quest) -> Unit,
    onExplain: (Quest) -> Unit
) {
    val actions = QuestRowActions(desk::toggle, onOpen, onClaim, onExplain)
    val picked = state.quests.filter { it.id in selected && it.canRun }
    /** The quest that runs now, or the one a paused queue goes on with. */
    val current: Quest? = if (queue.isOpen) state.quests.find { it.id == queue.running?.id } ?: queue.next(state.quests) else null
    val unjoined: List<Quest> = if (queue.isOpen) queue.unjoined(state.quests) else emptyList()
    val joining: Boolean = queue.isJoining(state.quests, state.enrollBlockedUntil > System.currentTimeMillis())
    /** How many joined quests run or wait for their turn. */
    val runnable: Int = queue.runnableCount(state.quests)
    /** Whether the quests that still have to be joined say more than the running part of the queue. */
    val joinsFirst: Boolean = unjoined.isNotEmpty() && (current == null || joining)
    private val currentItem = queue.items.find { it.id == current?.id }
    val currentValue: Double = maxOf(currentItem?.value ?: 0.0, current?.progress ?: 0.0)
    val currentLeft: Double = current?.timeLeft(currentItem?.takeIf { it.status == ItemStatus.RUNNING }?.speed ?: speed, currentValue) ?: 0.0
    val slowed: Boolean = currentItem?.let { it.status == ItemStatus.RUNNING && it.slowed } == true && speed > 1
    val videos: Int = if (queue.isOpen) (queue.inOrder(state.quests) + listOfNotNull(current)).distinctBy { it.id }.count { it.isVideo } else 0
    /** How far the current quest is, or null when the queue is empty. */
    val runningShare: Float? = current?.takeIf { it.target > 0 }?.let { (currentValue / it.target).toFloat() }
    fun shareOf(quest: Quest): Float = if (quest.id == current?.id) runningShare ?: 0f else 0f
    fun queued(quest: Quest) = queue.items.find { it.id == quest.id }?.takeIf { quest.canRun && (queue.isOpen || it.status == ItemStatus.FAILED) }
}

/** [onOpen] shows a quest on Discord's page inside nonquest. The first claim asks whether to use that page or the Discord app. */
@Composable
fun rememberQuestView(state: SessionState, desk: QuestDesk, prefs: AppPrefs, store: AccountStore, onStarted: () -> Unit, onOpen: (Quest) -> Unit): QuestView {
    val context = LocalContext.current
    val queue by desk.queue.state.collectAsStateWithLifecycle()
    val selected by desk.selected.collectAsStateWithLifecycle()
    val sort by desk.sort.collectAsStateWithLifecycle()
    val filter by desk.filter.collectAsStateWithLifecycle()
    val accounts by store.accounts.collectAsStateWithLifecycle()
    val speed by prefs.videoSpeed.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf<Quest?>(null) }
    fun claim(quest: Quest, place: ClaimPlace) {
        if (place == ClaimPlace.HERE || !DiscordApp.openQuest(context, quest.id)) onOpen(quest)
    }
    asking?.let { quest ->
        ClaimPlaceDialog(state.userName, onPick = { asking = null; store.setClaimPlace(it); claim(quest, it) }, onDismiss = { asking = null })
    }
    var explained by remember { mutableStateOf<Quest?>(null) }
    explained?.let { quest ->
        ElsewhereDialog(quest, onOpen = { explained = null; onOpen(quest) }, onDismiss = { explained = null })
    }
    return QuestView(
        state, queue, selected, sort, filter, desk, speed, prefs::setVideoSpeed, onStarted, onOpen,
        onClaim = { quest ->
            val place = claimPlace(accounts.active.claimPlace, DiscordApp.isInstalled(context))
            if (place == null) asking = quest else claim(quest, place)
        },
        onExplain = { explained = it }
    )
}

/** Asked once, at the first claim. The answer is kept for this profile and can be changed in its Claim tab. */
@Composable
private fun ClaimPlaceDialog(userName: String, onPick: (ClaimPlace) -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(tr("Where do you want to claim?")) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PlaceOption(Icons.Outlined.Language, tr("In nonquest"), tr("Discord\u2019s page opens here at the quest, and nonquest leads you to the next reward.")) { onPick(ClaimPlace.HERE) }
            PlaceOption(Icons.Outlined.PhoneAndroid, tr("In the Discord app"), tr("Sign in there as %s too, or the reward will not show.", userName)) { onPick(ClaimPlace.APP) }
            Text(tr("nonquest remembers this for this profile. You can change it in its Claim tab."), style = MaterialTheme.typography.bodySmall)
        }
    },
    confirmButton = {},
    dismissButton = { TextButton(onDismiss) { Text(tr("Cancel"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
)

@Composable
internal fun PlaceOption(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) =
    PlaceOption(title, detail, onClick) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) }

@Composable
internal fun PlaceOption(title: String, detail: String, onClick: () -> Unit, art: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(role = Role.Button, onClick = onClick).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp)
) {
    art()
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        Text(detail, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Achievements happen inside the game, so the phone can join such a quest but not run it. */
@Composable
private fun ElsewhereDialog(quest: Quest, onOpen: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    tonalElevation = 0.dp,
    title = { Text(if (quest.needsConsole) tr("This quest needs a console") else tr("This quest needs the game")) },
    text = {
        Text(
            if (quest.needsConsole) tr("Discord only counts this on an Xbox or PlayStation linked to your account. You can join and follow the progress here.")
            else tr("Discord only counts this inside the game. You can join and follow the progress here.")
        )
    },
    confirmButton = { ActionButton(onOpen, primary = true, icon = discordIcon()) { Text(if (quest.enrolled) tr("Open on Discord") else tr("Join on Discord")) } },
    dismissButton = { TextButton(onDismiss) { Text(tr("Close"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
)

@Composable
fun rememberVisibleQuests(state: SessionState): List<Quest> = remember(state.quests) { state.quests.visibleAt(System.currentTimeMillis()) }

@Composable
fun rememberOpenSections(): MutableState<Set<QuestCategory>> = remember { mutableStateOf(emptySet()) }

/** [onSections] gets the groups that are shown in full. */
fun LazyListScope.questEntries(view: QuestView, entries: List<QuestEntry>, key: String, open: Set<QuestCategory>, onSections: (Set<QuestCategory>) -> Unit) {
    entries.forEach { entry ->
        when (entry) {
            is QuestEntry.Title -> item(key = "$key-title-${entry.category}") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 14.dp, bottom = 8.dp).animateItem(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr(entry.category.label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(entry.count.toString(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (entry.category == QuestCategory.PHONE && view.state.quests.any { it.canRun && !it.enrolled }) JoinClock(view.state.enrollBlockedUntil)
                }
            }
            is QuestEntry.Card -> item(key = "$key-${entry.quest.id}") { QuestCard(entry.quest, view, Modifier.animateItem().padding(bottom = 14.dp)) }
            is QuestEntry.More -> item(key = "$key-more-${entry.category}") {
                TextButton({ onSections(if (entry.open) open - entry.category else open + entry.category) }, Modifier.animateItem()) {
                    Text(if (entry.open) tr("Show less") else tr("Show all %s", entry.count), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Floats over the list while quests are picked: their rewards, what they add up to, and the one button that starts them. */
@Composable
fun StartBar(view: QuestView, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var last by remember { mutableStateOf(view.picked) }
    if (view.picked.isNotEmpty()) last = view.picked
    AnimatedVisibility(
        view.picked.isNotEmpty(), modifier,
        enter = slideInVertically(tween(Motion.Medium, easing = Motion.EmphasizedDecel)) { it } + fadeIn(),
        exit = slideOutVertically(tween(Motion.Short)) { it } + fadeOut(tween(Motion.Short))
    ) {
        val shape = RoundedCornerShape(50)
        val orbs = last.sumOf { it.orbsFor(view.state.nitro) }
        Row(
            Modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHigh).border(1.dp, scheme.surfaceContainerHighest, shape).padding(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy((-16).dp)) {
                last.take(3).forEach { RewardArt(it, Modifier.size(42.dp).border(2.dp, scheme.surfaceContainerHigh, CircleShape).padding(2.dp).clip(CircleShape)) }
            }
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(tr("%s selected", last.size), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    listOfNotNull(if (orbs > 0) tr("%s Orbs", formatCount(orbs)) else null, durationLabel(last.sumOf { it.timeLeft(view.speed) })).joinToString(", "),
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(view.desk::clear) { Icon(Icons.Rounded.Close, contentDescription = tr("Clear"), tint = scheme.onSurfaceVariant) }
            ActionButton({ view.desk.start(); view.onStarted() }, primary = true, icon = if (view.queue.isOpen) Icons.Rounded.Add else Icons.Rounded.PlayArrow, contentPadding = PaddingValues(horizontal = 18.dp)) {
                Text(if (view.queue.isOpen) tr("Add") else tr("Start"), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/** Discord can turn quests off for an account. That stops everything here, so it is said in full. */
@Composable
fun SuspensionNotice(state: SessionState, modifier: Modifier = Modifier) {
    if (millisUntil(state.suspendedUntil) == 0L) return
    Notice(
        tr("Discord paused quests for this account"),
        tr("Quests are off until %s. nonquest cannot change this.", DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(state.suspendedUntil))),
        modifier
    )
}

@Composable
fun Notice(title: String, detail: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The current quest as a large card with the controls of the queue. */
@Composable
fun QueueCard(view: QuestView, modifier: Modifier = Modifier) {
    val queue = view.queue
    val quest = view.current ?: return
    val running = queue.phase == QueuePhase.RUNNING
    val left = queue.waiting.size + if (queue.running != null) 1 else 0
    var stopping by remember { mutableStateOf(false) }
    if (stopping) {
        ConfirmDialog(
            title = tr("Stop the queue?"),
            detail = tr("This removes %s quests from the queue. Progress is kept. To continue later, use Pause.", left),
            confirm = tr("Stop"),
            onConfirm = { stopping = false; view.desk.queue.stop() },
            onDismiss = { stopping = false },
            danger = true
        )
    }
    val time = tr("%s of %s, %s left", elapsedLabel(view.currentValue), durationLabel(quest.target), durationLabel(view.currentLeft))
    val line = if (view.joining) tr("Starts when the other quests are joined.") else listOfNotNull(if (running) time else "${tr("Paused")}. $time", queue.notice?.let { tr(it) }).joinToString("\n")
    QuestCardFrame(quest, view.state.nitro, view.runningShare ?: 0f, line, modifier, coverHeight = 150.dp, onOpen = { view.actions.onOpen(quest) }) {
        MainAction(if (running) tr("Pause") else tr("Resume"), if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow) { if (running) view.desk.queue.pause() else view.desk.queue.resume() }
        IconAction(Icons.Rounded.SkipNext, tr("Skip"), onClick = view.desk.queue::skip)
        IconAction(Icons.Rounded.Stop, tr("Stop")) { stopping = true }
    }
}

/** A quest that waits for its turn. */
@Composable
fun NextRow(quest: Quest, view: QuestView, modifier: Modifier = Modifier) {
    var menu by remember { mutableStateOf(false) }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuestPicture(quest.image, Modifier.size(54.dp).clip(RoundedCornerShape(15.dp)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                RewardTitle(quest, view.state.nitro, orb = true)
                Text(quest.subtitle(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (quest.enrolled) "${tr("In the queue")}, ${tr("%s left", durationLabel(quest.timeLeft(view.speed)))}" else if (view.queue.joining?.id == quest.id) tr("Joining") else "${tr("Not joined")}, ${durationLabel(quest.timeLeft(view.speed))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            Box {
                IconButton({ menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = tr("Options for %s", quest.subtitle()), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                PopupMenu(menu, { menu = false }) {
                    MenuItem(tr("Open on Discord"), Icons.AutoMirrored.Rounded.OpenInNew) { menu = false; view.actions.onOpen(quest) }
                    MenuItem(tr("Remove from the queue"), Icons.Outlined.DeleteOutline) { menu = false; view.desk.queue.remove(quest.id) }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Discord's progress bar at the bottom of the screen. A tap unfolds what the quest asks for. */
@Composable
fun RunningBar(view: QuestView, modifier: Modifier = Modifier) {
    val quest = view.current ?: return
    val running = view.queue.phase == QueuePhase.RUNNING
    val scheme = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    val share = view.runningShare ?: 0f
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.fillMaxWidth().clip(shape).background(scheme.surfaceContainerHigh).border(1.dp, scheme.surfaceContainerHighest, shape)
            .clickable(onClickLabel = if (open) tr("Show less") else tr("Show more")) { open = !open }.animateContentSize()
    ) {
        if (open) {
            Text(
                quest.expiresAt.takeIf { it > 0 }?.let { tr("Available until %s", dateLabel(it)) } ?: quest.subtitle(),
                style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
            HorizontalDivider(color = scheme.surfaceContainerHighest)
        }
        Row(Modifier.padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RewardRing(quest, share, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(tr("Quest %s% complete", (share * 100).toInt().coerceIn(0, 100)), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(
                    if (open) quest.goal(view.state.nitro) else if (running) quest.subtitle() else "${tr("Paused")}, ${quest.subtitle()}",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = if (open) 4 else 1, overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { if (running) view.desk.queue.pause() else view.desk.queue.resume() }) {
                Icon(if (running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (running) tr("Pause") else tr("Resume"))
            }
        }
        if (open) ActionButton(view.onStarted, Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), icon = Icons.Rounded.VideoLibrary) { Text(tr("See the queue"), fontWeight = FontWeight.Bold) }
    }
}
