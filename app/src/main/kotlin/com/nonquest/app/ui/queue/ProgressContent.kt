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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.finishedLabel
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.quests.DiscordLimits
import com.nonquest.app.ui.quests.NextRow
import com.nonquest.app.ui.quests.QuestView
import com.nonquest.app.ui.quests.QueueCard

/** Only the queue: the quest that runs now and the ones after it. Everything else belongs to the quest list. */
@Composable
fun ProgressContent(view: QuestView, onFindQuests: () -> Unit, modifier: Modifier = Modifier) {
    val queue = view.queue
    if (!queue.isOpen) {
        val ready = view.state.quests.count { quest -> quest.readyToClaim && queue.items.any { it.id == quest.id && it.status == ItemStatus.DONE } }
        Column(modifier.fillMaxSize().padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.VideoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
            Text(if (ready > 0) finishedLabel(ready) else tr("Nothing is running"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                when {
                    queue.failed > 0 -> tr("%s did not finish. The list of quests says why.", queue.failed)
                    ready > 0 -> tr("Their rewards are ready to claim.")
                    else -> tr("Pick quests, then tap Start. They run one after another.")
                }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(4.dp))
            ActionButton(onFindQuests, primary = true, icon = Icons.Rounded.Search) { Text(tr("See quests")) }
        }
        return
    }
    val quests = view.state.quests
    val next = queue.inOrder(quests).filter { it.id != view.current?.id }
    val stuckOnJoin = queue.waiting.any { item -> quests.find { it.id == item.id }?.enrolled == false }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = barSpace())) {
        if (stuckOnJoin) item(key = "limits") { DiscordLimits(view.state, Modifier.padding(bottom = 10.dp)) }
        item(key = "queue") { QueueCard(view) }
        if (next.isNotEmpty()) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Up next"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(next.size.toString(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(tr("about %s", durationLabel(next.sumOf { it.secondsLeft })), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(next, key = { "next-${it.id}" }) { NextRow(it, view, Modifier.animateItem()) }
        }
    }
}
