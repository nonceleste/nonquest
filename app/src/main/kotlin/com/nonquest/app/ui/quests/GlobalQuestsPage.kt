package com.nonquest.app.ui.quests

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.GlobalCatalogState
import com.nonquest.app.quests.GlobalQuest
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.RegionAvailability
import com.nonquest.app.quests.asQuest
import com.nonquest.app.quests.availabilityFor
import com.nonquest.app.quests.endLabel
import com.nonquest.app.quests.isViewOnly
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.taskKind
import com.nonquest.app.quests.title
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.BackToTop
import com.nonquest.app.ui.common.CountryDialog
import com.nonquest.app.ui.common.CountryFlag
import com.nonquest.app.ui.common.countryName
import com.nonquest.app.ui.common.formatRelativeTime
import com.nonquest.app.ui.theme.alert

private const val SHORT_GROUP = 3

/** [quests] is null until Discord sent the list of the active account. */
class GlobalViewer(val quests: List<Quest>?, val chosenCountry: String, val country: String) {
    val ids: Set<String> = quests.orEmpty().map { it.id }.toSet()
}

/** The public list of quests from around the world. It never mixes with the quests of an account. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalQuestsPage(state: GlobalCatalogState, viewer: GlobalViewer, onCountry: (String) -> Unit, onRefresh: () -> Unit, onOpenQuest: (Quest) -> Unit, onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(emptyList<RegionAvailability>()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var detail by remember { mutableStateOf<GlobalQuest?>(null) }
    val groups = remember(state.quests, viewer.country) { state.quests.distinctBy { it.id }.groupBy { it.region.availabilityFor(viewer.country) } }
    val list = rememberLazyListState()
    fun mine(quest: GlobalQuest): Quest? = viewer.quests?.find { it.id == quest.id }

    val counts = remember(state.quests) {
        if (state.quests.isEmpty()) null else { code: String -> state.quests.count { it.region.availabilityFor(code) == RegionAvailability.AVAILABLE } }
    }
    if (choosing) CountryDialog(viewer.chosenCountry, counts, onPick = { choosing = false; onCountry(it) }, onDismiss = { choosing = false })
    detail?.let { quest -> DetailDialog(quest, viewer, mine(quest), { detail = null; onOpenQuest(it) }) { detail = null } }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            title = { Text(tr("Global quests"), fontWeight = FontWeight.Bold) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = tr("Back")) } },
            actions = {
                val loading = tr("Loading the global quests")
                if (state.refreshing) Box(Modifier.size(48.dp).semantics { contentDescription = loading }, contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp) }
                else IconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh")) }
            }
        )
        Box(Modifier.weight(1f)) {
            LazyColumn(
                Modifier.fillMaxSize(), state = list,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 80.dp)
            ) {
                item(key = "head") { Head(state, viewer.country, groups[RegionAvailability.AVAILABLE].orEmpty().size) { choosing = true } }
                if (state.quests.isEmpty()) item(key = "empty") {
                    when {
                        state.warning != null -> LoadFailure(onRefresh)
                        state.refreshing || state.syncedAt == 0L -> Waiting()
                        else -> Text(tr("There are no global quests right now."), Modifier.padding(horizontal = 4.dp, vertical = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (state.warning != null) item(key = "stale") { StaleLine(state.syncedAt, onRefresh) }
                listOf(RegionAvailability.AVAILABLE, RegionAvailability.UNKNOWN, RegionAvailability.OTHER_REGION).forEach { kind ->
                    val group = groups[kind].orEmpty()
                    if (group.isEmpty()) return@forEach
                    val long = group.size > SHORT_GROUP + 1
                    item(key = "title-$kind") { GroupTitle(kind.label(viewer.country), group.size) }
                    items(if (long && kind !in open) group.take(SHORT_GROUP) else group, key = { it.id }) { quest ->
                        GlobalBanner(quest, quest.id in viewer.ids, Modifier.animateItem().padding(top = 10.dp)) {
                            val own = mine(quest)
                            if (own != null && !quest.isViewOnly(viewer.ids, viewer.country)) onOpenQuest(own) else detail = quest
                        }
                    }
                    if (long) item(key = "more-$kind") {
                        TextButton({ open = if (kind in open) open - kind else open + kind }) {
                            Text(if (kind in open) tr("Show less") else tr("Show all %s", group.size), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            BackToTop(list, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp), from = 6)
        }
    }
}

private fun RegionAvailability.label(country: String): String = when (this) {
    RegionAvailability.AVAILABLE -> if (country.isEmpty()) tr("Available everywhere") else tr("Available in %s", countryName(country))
    RegionAvailability.UNKNOWN -> tr("Region not known")
    RegionAvailability.OTHER_REGION -> tr("Other countries")
}

@Composable
private fun Head(state: GlobalCatalogState, country: String, available: Int, onCountry: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClickLabel = tr("Change the country"), onClick = onCountry).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CountryFlag(country, 56.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (country.isEmpty()) tr("Choose a country") else countryName(country), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, modifier = Modifier.size(28.dp))
            }
            Text(
                when {
                    state.quests.isEmpty() -> tr("No list yet")
                    state.warning != null -> tr("%s available", available)
                    else -> tr("%s available, updated %s", available, ago(state.syncedAt))
                },
                style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant
            )
        }
    }
    Text(tr("Public list of discordquest.com. Quests outside your account can only be viewed."), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
}

private fun ago(time: Long): String = formatRelativeTime(time).replaceFirstChar(Char::lowercase)

@Composable
private fun Waiting() = Row(Modifier.fillMaxWidth().padding(top = 96.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp) }

/** Nothing could be loaded, so the whole page says so. */
@Composable
private fun LoadFailure(onRetry: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 72.dp).semantics { liveRegion = LiveRegionMode.Polite },
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Icon(Icons.Outlined.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.alert, modifier = Modifier.size(80.dp))
    Text(tr("The list did not load"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    Text(tr("The server did not answer, or you are offline."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    ActionButton(onRetry, Modifier.padding(top = 12.dp), primary = true, icon = Icons.Rounded.Refresh) { Text(tr("Try again"), fontWeight = FontWeight.Bold) }
}

/** The older list is still useful, so the error takes one line above it. */
@Composable
private fun StaleLine(syncedAt: Long, onRetry: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
) {
    val red = MaterialTheme.colorScheme.alert
    Icon(Icons.Rounded.Error, contentDescription = null, tint = red, modifier = Modifier.size(20.dp))
    Text(tr("Not updated, list from %s", ago(syncedAt)), Modifier.weight(1f), color = red, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    TextButton(onRetry) { Text(tr("Try again"), color = MaterialTheme.colorScheme.secondary, fontWeight = FontWeight.Bold) }
}

@Composable
private fun GroupTitle(label: String, count: Int) = Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(count.toString(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun GlobalQuest.kindLine(): String =
    listOfNotNull(asQuest().taskKind?.let { tr(it.label) }, if (region.ageGate == true) tr("age limit") else null).joinToString(", ")

@Composable
private fun GlobalBanner(quest: GlobalQuest, owned: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val card = remember(quest) { quest.asQuest() }
    WideBanner(card, card.title(), modifier, onClick = onClick) {
        quest.kindLine().takeIf { it.isNotEmpty() }?.let { PlateLine(it) }
        PlateLine(if (owned) tr("In your account") else tr("View only"), if (owned) Color(0xFF9DA1FF) else PlateInk, FontWeight.Bold)
    }
}

/** Why a quest can only be viewed, and what the public list says about it. */
@Composable
private fun DetailDialog(quest: GlobalQuest, viewer: GlobalViewer, own: Quest?, onOpen: (Quest) -> Unit, onDismiss: () -> Unit) {
    val card = remember(quest) { quest.asQuest() }
    val region = quest.region
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        title = { Text(card.subtitle()) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(quest.rewards.joinToString(", ").ifBlank { card.title() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                listOfNotNull(quest.kindLine().ifBlank { null }, card.endLabel()).joinToString(", ").takeIf { it.isNotBlank() }?.let { Text(it.replaceFirstChar(Char::uppercase)) }
                Text(
                    when {
                        region.include.isNotEmpty() && !region.isGlobal -> tr("Countries: %s", region.include.map(::countryName).sorted().joinToString(", "))
                        region.isGlobal && region.exclude.isNotEmpty() -> tr("Everywhere except: %s", region.exclude.map(::countryName).sorted().joinToString(", "))
                        region.isGlobal -> tr("Available everywhere")
                        else -> tr("The list does not say in which countries this quest runs.")
                    }
                )
                Text(
                    when {
                        own != null -> tr("Discord gave this quest to your account.")
                        viewer.quests == null -> tr("Sign in to a profile to see whether your account has this quest.")
                        else -> tr("Discord has not given this quest to the active profile, so you can only view it.")
                    }
                )
            }
        },
        confirmButton = {
            if (own != null) ActionButton({ onOpen(own) }, primary = true) { Text(tr("Open the quest")) }
            else ActionButton(onDismiss) { Text(tr("Close")) }
        },
        dismissButton = { if (own != null) TextButton(onDismiss) { Text(tr("Close"), color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    )
}
