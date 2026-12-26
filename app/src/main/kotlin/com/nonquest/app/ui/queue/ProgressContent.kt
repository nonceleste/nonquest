package com.nonquest.app.ui.queue

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.finishedLabel
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.quests.ConfirmDialog
import com.nonquest.app.ui.quests.NextRow
import com.nonquest.app.ui.quests.Notice
import com.nonquest.app.ui.quests.QuestView
import com.nonquest.app.ui.quests.QueueCard
import com.nonquest.app.ui.quests.SuspensionNotice

/** Only the joined part of the queue: the quest that runs now and the ones after it. Everything else belongs to the quest list. */
@Composable
fun ProgressContent(view: QuestView, onFindQuests: () -> Unit, modifier: Modifier = Modifier) {
    val queue = view.queue
    var choosingSpeed by rememberSaveable { mutableStateOf(false) }
    if (choosingSpeed) VideoSpeedSheet(view) { choosingSpeed = false }
    if (!queue.isOpen || (view.current == null && view.unjoined.isNotEmpty())) {
        val ready = view.state.quests.count { quest -> quest.readyToClaim && queue.items.any { it.id == quest.id && it.status == ItemStatus.DONE } }
        Column(modifier.fillMaxSize()) {
            VideoSpeedRow(view, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) { choosingSpeed = true }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = barSpace()), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
                Text(if (ready > 0) finishedLabel(ready) else tr("Nothing is running"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    when {
                        queue.isOpen -> tr("Quests show here once Discord lets you join them.")
                        queue.failed > 0 -> tr("%s did not finish. The list of quests says why.", queue.failed)
                        ready > 0 -> tr("Their rewards are ready to claim.")
                        else -> tr("Pick quests, then tap Start. They run one after another.")
                    }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                ActionButton(onFindQuests, primary = true, icon = Icons.Rounded.Search) { Text(tr("See quests")) }
            }
        }
        return
    }
    val quests = view.state.quests
    if (view.current == null) {
        var stopping by remember { mutableStateOf(false) }
        val left = queue.waiting.size + if (queue.running != null) 1 else 0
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
        val title = queue.notice?.let { tr(it) } ?: when {
            view.state.phase == SessionPhase.SIGNED_OUT -> tr("Sign in to Discord again")
            view.state.syncedAt == null -> tr("Loading the quests of this account")
            else -> tr("These quests are no longer open")
        }
        Column(modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Notice(title, tr("%s in the queue", left))
            ActionButton({ stopping = true }, danger = true, icon = Icons.Rounded.Stop) { Text(tr("Stop")) }
        }
        return
    }
    val next = queue.nextJoined(quests, view.current?.id)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = barSpace())) {
        item(key = "limits") { SuspensionNotice(view.state, Modifier.padding(bottom = 10.dp)) }
        item(key = "queue") { QueueCard(view) }
        item(key = "speed") { VideoSpeedRow(view, Modifier.padding(top = 8.dp)) { choosingSpeed = true } }
        if (next.isNotEmpty()) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Up next"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(next.size.toString(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(tr("about %s", durationLabel(next.sumOf { it.timeLeft(view.speed) })), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(next, key = { "next-${it.id}" }) { NextRow(it, view, Modifier.animateItem()) }
        }
    }
}
