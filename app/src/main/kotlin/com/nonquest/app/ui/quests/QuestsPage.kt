package com.nonquest.app.ui.quests

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.QuestEntry
import com.nonquest.app.quests.category
import com.nonquest.app.quests.entries
import com.nonquest.app.quests.matching
import com.nonquest.app.ui.common.BackToTop
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.LocalGuide
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.OrbBalance
import com.nonquest.app.ui.common.SpotlightShape
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.common.guideTarget
import kotlinx.coroutines.delay

/** What the quest page shows first. Each request is a new object, so the same quest can be asked for twice. */
class QuestFocus(val id: String?)

/** Everything above the first quest entry in the list. */
private const val LEAD = 1

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestsPage(state: SessionState, view: QuestView, focus: QuestFocus?, onFocused: () -> Unit, onBack: () -> Unit) {
    var tools by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val visible = rememberVisibleQuests(state)
    val quests = visible.matching(query)
    var sections by rememberOpenSections()
    val list = rememberLazyListState()
    val guide = LocalGuide.current
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }

    LaunchedEffect(focus) {
        if (focus == null) return@LaunchedEffect
        val quest = visible.find { it.id == focus.id }
        if (quest != null) sections += quest.category
        val spot = visible.entries(view.desk.filter.value, view.desk.sort.value, sections).indexOfFirst { it is QuestEntry.Card && it.quest.id == focus.id }
        withFrameNanos {}
        if (spot < 0) list.scrollToItem(0) else list.scrollToItem(spot + LEAD, -gap)
        onFocused()
    }
    LaunchedEffect(Unit) {
        delay(450)
        guide.showOnce(GuideTour("quest_tools", listOf(guide.step(GuideTarget.TOOLS, tr("Find and pick quests"), tr("Search, sort, and filter here, or tap the checklist to pick several quests at once."), SpotlightShape.CIRCLE))))
    }
    fun closeTools() {
        tools = false
        query = ""
    }
    BackHandler(enabled = tools, onBack = ::closeTools)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            title = { Text(tr("Quests"), fontWeight = FontWeight.Bold) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back")) } },
            actions = {
                if (state.orbs >= 0) OrbBalance(state.orbs)
                IconButton(onClick = { if (tools) closeTools() else tools = true }, modifier = Modifier.guideTarget(GuideTarget.TOOLS)) {
                    Icon(Icons.Rounded.Tune, contentDescription = tr("Search and filter"), tint = if (tools || view.filter.size > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface)
                }
            }
        )
        AnimatedVisibility(tools, enter = Motion.folderEnter(), exit = Motion.folderExit()) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(query, { query = it }, placeholder = { Text(tr("Search quests")) }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                QuestToolbar(view)
            }
        }
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = barSpace() + if (view.picked.isEmpty()) 0.dp else 76.dp)) {
                item(key = "limits") { SuspensionNotice(state, Modifier.padding(top = 8.dp)) }
                questEntries(view, quests.entries(view.filter, view.sort, sections), "quest", sections) { sections = it }
                if (quests.none(view.filter::accepts)) {
                    item(key = "empty") {
                        Text(
                            when {
                                state.problem != null -> tr(state.problem)
                                state.phase == SessionPhase.SIGNED_OUT -> tr("Sign in to Discord again")
                                state.syncedAt == null -> tr("Loading the quests of this account")
                                query.isNotBlank() -> tr("No quest matches \"%s\".", query)
                                quests.isNotEmpty() -> tr("No quest fits this filter.")
                                else -> tr("Discord has no quests for this account right now.")
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 20.dp)
                        )
                    }
                }
            }
            BackToTop(list, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = barSpace() + if (view.picked.isEmpty()) 0.dp else 72.dp))
            StartBar(view, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = barSpace()))
        }
    }
}
