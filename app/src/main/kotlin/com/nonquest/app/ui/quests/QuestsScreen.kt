package com.nonquest.app.ui.quests

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.matching
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.LocalGuide
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.SpotlightShape
import com.nonquest.app.ui.common.TabScaffold
import com.nonquest.app.ui.common.guideTarget
import com.nonquest.app.ui.intro.NonquestWordmark

@Composable
fun QuestsScreen(
    state: SessionState,
    accounts: Accounts,
    actions: AccountActions,
    view: QuestView,
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    showWordmark: Boolean,
    onWordmarkPlaced: (Rect) -> Unit
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val visible = rememberVisibleQuests(state)
    val quests = remember(visible, query) { visible.matching(query) }
    val signedIn = state.phase == SessionPhase.SIGNED_IN

    val sections = rememberOpenSections()
    val list = rememberLazyListState()
    val touring = LocalGuide.current.active != null
    LaunchedEffect(touring) { if (touring) list.scrollToItem(0) }
    var lastQuery by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) {
        if (query != lastQuery) list.scrollToItem(0)
        lastQuery = query
    }

    // Another profile opens where the old one closed, so its row is brought back into view.
    var shownAccount by rememberSaveable { mutableStateOf(accounts.activeId) }
    LaunchedEffect(accounts.activeId) {
        if (accounts.activeId != shownAccount) list.animateScrollToItem(accounts.list.indexOf(accounts.active).coerceAtLeast(0))
        shownAccount = accounts.activeId
    }

    fun close() {
        searching = false
        query = ""
        onOpenChange(false)
    }
    BackHandler(enabled = open) { if (searching) { searching = false; query = "" } else close() }

    TabScaffold(
        title = tr("Profiles"),
        header = {
            NonquestWordmark(
                136.dp,
                Modifier.onGloballyPositioned { onWordmarkPlaced(it.boundsInRoot()) }.graphicsLayer { alpha = if (showWordmark) 1f else 0f }
            )
        },
        tour = {
            GuideTour("quests", buildList {
                add(step(GuideTarget.ACCOUNT, tr("Your profiles"), tr("Tap a profile to see the quests of that account. Tap it again to close it."), corner = 18f))
                if (open && visible.isNotEmpty() && query.isBlank()) add(step(GuideTarget.QUEST, tr("Your quests"), tr("Tap Custom to pick several quests at once, or tap them in the list. Then tap Start.")))
                if (open && signedIn) add(step(GuideTarget.REFRESH, tr("Refresh"), tr("Load your quests again anytime."), SpotlightShape.CIRCLE))
                add(step(GuideTarget.CENTER_BUTTON, tr("Add a profile"), tr("Each profile signs in with its own Discord account and stays apart from the others."), SpotlightShape.CIRCLE))
            })
        },
        actions = {
            if (open && state.quests.isNotEmpty()) {
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    Icon(Icons.Rounded.Search, contentDescription = tr("Search"))
                }
            }
            if (open && signedIn) {
                IconButton(onClick = actions.onRefresh, modifier = Modifier.guideTarget(GuideTarget.REFRESH)) { Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh")) }
            }
        }
    ) {
        Column {
            AnimatedVisibility(open && searching && state.quests.isNotEmpty(), enter = Motion.folderEnter(), exit = Motion.folderExit()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(tr("Search quests")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = list,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                accounts.list.forEach { account ->
                    val active = account.id == accounts.activeId
                    val showsQuests = active && open
                    if (query.isBlank() || active) {
                        item(key = "account-${account.id}") {
                            ProfileRow(
                                account, active, showsQuests, state, view.runningShare.takeIf { active }, accounts.others.isNotEmpty(), actions,
                                Modifier.animateItem().then(if (active) Modifier.guideTarget(GuideTarget.ACCOUNT) else Modifier)
                            ) {
                                when {
                                    showsQuests -> close()
                                    active -> onOpenChange(true)
                                    else -> actions.onSwitch(account)
                                }
                            }
                        }
                    }
                    if (showsQuests) {
                        if (query.isBlank()) {
                            item(key = "details") { ProfileDetails(account, state, actions, Modifier.animateItem()) }
                            item(key = "limits") { DiscordLimits(state, Modifier.animateItem().padding(top = 8.dp)) }
                            if (visible.isNotEmpty()) item(key = "tools") { QuestToolbar(view, Modifier.animateItem().padding(top = 10.dp).guideTarget(GuideTarget.QUEST)) }
                        }
                        questSections(view, quests, "quest", sections)
                        if (signedIn && state.syncedAt != null && quests.none(view.filter::accepts)) {
                            item(key = "empty") {
                                Text(
                                    when {
                                        query.isNotBlank() -> tr("No quest matches \"%s\".", query)
                                        view.filter.size > 0 && quests.isNotEmpty() -> tr("No quest fits this filter.")
                                        else -> tr("Discord has no quests for this account right now.")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.animateItem().padding(horizontal = 4.dp, vertical = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
            // The center button reaches above the bottom bar, so the start bar floats clear of it.
            if (open) StartBar(view, Modifier.padding(start = 12.dp, end = 12.dp, bottom = 38.dp))
        }
    }
}
