package com.nonquest.app.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.entries
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.ui.common.BackToTop
import com.nonquest.app.ui.common.CountTabs
import com.nonquest.app.ui.common.OrbBalance
import com.nonquest.app.ui.intro.NonquestWordmark
import com.nonquest.app.ui.quests.QuestToolbar
import com.nonquest.app.ui.quests.QuestView
import com.nonquest.app.ui.quests.StartBar
import com.nonquest.app.ui.quests.SuspensionNotice
import com.nonquest.app.ui.quests.questEntries
import com.nonquest.app.ui.quests.rememberOpenSections
import com.nonquest.app.ui.quests.rememberVisibleQuests
import com.nonquest.app.ui.queue.JoinSteps
import com.nonquest.app.ui.queue.ProgressContent

private enum class PanelTab { QUESTS, RUNNING, WAITING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NonquestPanel(view: QuestView, onRefresh: () -> Unit, onDismiss: () -> Unit) {
    val queueTab = if (view.joinsFirst) PanelTab.WAITING else PanelTab.RUNNING
    var tab by rememberSaveable { mutableStateOf(if (view.queue.isOpen) queueTab else PanelTab.QUESTS) }
    val state = view.state
    val quests = rememberVisibleQuests(state)
    var sections by rememberOpenSections()
    LaunchedEffect(view.queue.phase) { if (view.queue.phase == QueuePhase.RUNNING) tab = queueTab }
    LaunchedEffect(queueTab) { if (tab != PanelTab.QUESTS) tab = queueTab }
    val tabs = PanelTab.entries.filter { it != PanelTab.WAITING || view.unjoined.isNotEmpty() }
    val open = if (tab in tabs) tab else PanelTab.RUNNING
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.fillMaxHeight(0.86f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                NonquestWordmark(168.dp)
                Spacer(Modifier.weight(1f))
                if (state.orbs >= 0) OrbBalance(state.orbs)
            }
            CountTabs(
                tabs.map {
                    when (it) {
                        PanelTab.QUESTS -> tr("Quests") to null
                        PanelTab.RUNNING -> tr("Running") to view.runnable
                        PanelTab.WAITING -> tr("Waiting") to view.unjoined.size
                    }
                },
                tabs.indexOf(open),
                Modifier.padding(top = 10.dp)
            ) { tab = tabs[it] }
            when (open) {
                PanelTab.QUESTS -> {
                    val list = rememberLazyListState()
                    Box(Modifier.weight(1f)) {
                        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp)) {
                            item(key = "tools") { QuestToolbar(view, onRefresh = onRefresh) }
                            item(key = "limits") { SuspensionNotice(state, Modifier.padding(top = 12.dp)) }
                            if (quests.none(view.filter::accepts)) {
                                item(key = "empty") {
                                    EmptyText(
                                        when {
                                            quests.isNotEmpty() -> tr("No quest fits this filter.")
                                            state.problem != null -> tr(state.problem)
                                            state.syncedAt == null -> tr("Loading the quests of this account")
                                            else -> tr("Discord has no quests for this account right now.")
                                        }
                                    )
                                }
                            }
                            questEntries(view, quests.entries(view.filter, view.sort, sections), "panel", sections) { sections = it }
                        }
                        BackToTop(list, Modifier.align(Alignment.BottomEnd).padding(16.dp))
                    }
                    StartBar(view, Modifier.navigationBarsPadding().padding(12.dp))
                }
                PanelTab.RUNNING -> ProgressContent(view, onFindQuests = { tab = PanelTab.QUESTS }, Modifier.weight(1f))
                PanelTab.WAITING -> JoinSteps(view, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun EmptyText(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
