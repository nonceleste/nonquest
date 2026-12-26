package com.nonquest.app.ui.quests

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nonquest.app.accounts.Account
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.GlobalCatalogState
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.RegionAvailability
import com.nonquest.app.quests.availabilityFor
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.orbsFor
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.LocalGuide
import com.nonquest.app.ui.common.OrbIcon
import com.nonquest.app.ui.common.SpotlightShape
import com.nonquest.app.ui.common.SwipeAction
import com.nonquest.app.ui.common.SwipeActionRow
import com.nonquest.app.ui.common.TabScaffold
import com.nonquest.app.ui.common.TileIcon
import com.nonquest.app.ui.common.TileRow
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.common.countryName
import com.nonquest.app.ui.common.guideTarget
import com.nonquest.app.ui.common.pressClickable
import com.nonquest.app.ui.intro.NonquestWordmark

/** Why the account cannot be reached, or its unique name on Discord. */
fun Account.who(active: Boolean, state: SessionState): String = when {
    active && state.problem != null && state.phase in setOf(SessionPhase.LOADING, SessionPhase.IDLE) -> tr("Not connected")
    active && state.phase == SessionPhase.LOADING -> tr("Connecting to Discord")
    active && state.phase == SessionPhase.UNSUPPORTED -> tr("Not supported")
    else -> known()
}

internal fun Account.known(): String = if (signedIn) handle.ifBlank { userName.ifBlank { tr("Signed in") } } else tr("Not signed in")

/** The accounts as a plain list. A tap opens the page of that account. */
@Composable
fun ProfilesScreen(state: SessionState, accounts: Accounts, view: QuestView, global: GlobalCatalogState?, country: String, onOpen: (Account) -> Unit, onEdit: (Account) -> Unit, onDelete: (Account) -> Unit, onOpenGlobal: () -> Unit, onAdd: () -> Unit, showWordmark: Boolean, onWordmarkPlaced: (Rect) -> Unit) {
    val guide = LocalGuide.current
    val welcomed by guide.welcomed.collectAsStateWithLifecycle()
    TabScaffold(
        title = tr("Profiles"),
        header = {
            NonquestWordmark(
                136.dp,
                Modifier.onGloballyPositioned { onWordmarkPlaced(it.boundsInRoot()) }.graphicsLayer { alpha = if (showWordmark) 1f else 0f }
            )
        },
        tour = {
            GuideTour("quests", listOf(
                step(GuideTarget.ACCOUNT, tr("Your profiles"), tr("Tap a profile to open its page with the quests of that account."), corner = 18f),
                step(GuideTarget.ADD, tr("Add a profile"), tr("Each profile signs in with its own Discord account and stays apart from the others."), SpotlightShape.CIRCLE)
            ))
        },
        showHelp = false,
        actions = {
            IconButton(onClick = onAdd, modifier = Modifier.padding(end = 8.dp).guideTarget(GuideTarget.ADD), colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Icon(Icons.Outlined.PersonAdd, contentDescription = tr("Add profile"), modifier = Modifier.size(21.dp))
            }
        }
    ) {
        Box {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = barSpace() + if (view.current == null) 0.dp else 84.dp)) {
                items(accounts.list, key = { it.id }) { account ->
                    val active = account.id == accounts.activeId
                    val removable = accounts.others.isNotEmpty()
                    SwipeActionRow(
                        if (removable) 154.dp else 86.dp,
                        Modifier.animateItem().then(if (active) Modifier.guideTarget(GuideTarget.ACCOUNT) else Modifier),
                        peek = account.id == accounts.list.first().id && welcomed && guide.active == null,
                        actions = { open, close ->
                            SwipeAction(Icons.Rounded.Edit, tr("Edit"), open) { close(); onEdit(account) }
                            if (removable) {
                                Spacer(Modifier.width(8.dp))
                                SwipeAction(Icons.Rounded.DeleteOutline, tr("Delete"), open, danger = true) { close(); onDelete(account) }
                            }
                            Spacer(Modifier.width(16.dp))
                        }
                    ) {
                        val spoken = listOfNotNull(
                            CustomAccessibilityAction(tr("Edit")) { onEdit(account); true },
                            if (removable) CustomAccessibilityAction(tr("Delete")) { onDelete(account); true } else null
                        )
                        ProfileRow(account, active, state, Modifier.semantics { customActions = spoken }) { onOpen(account) }
                    }
                }
                global?.let { item(key = "global") { GlobalRow(it, country, Modifier.animateItem(), onOpenGlobal) } }
                accounts.totalOrbs?.let { total ->
                    item(key = "wallet") { OrbWallet(tr("Orbs of all profiles"), total, null, Modifier.animateItem().padding(start = 16.dp, end = 16.dp, top = 14.dp)) }
                }
            }
            RunningBar(view, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = barSpace()))
        }
    }
}

@Composable
private fun GlobalRow(state: GlobalCatalogState, country: String, modifier: Modifier, onClick: () -> Unit) = Box(modifier.padding(horizontal = 16.dp)) {
    val available = state.quests.count { it.region.availabilityFor(country) == RegionAvailability.AVAILABLE }
    TileRow(
        tr("Global quests"),
        when {
            state.quests.isEmpty() && state.warning != null -> state.warning
            state.quests.isEmpty() && state.refreshing -> tr("Loading the global quests")
            country.isEmpty() -> tr("A public list, apart from your profiles")
            else -> tr("%s available in %s", available, countryName(country))
        },
        Modifier.clickable(role = Role.Button, onClick = onClick),
        art = { Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) { TileIcon(Icons.Outlined.Language) } }
    ) { Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** The Orbs that quests which are not claimed yet can still give. */
fun List<Quest>.waitingOrbs(nitro: Boolean): Int = filterNot { it.claimed }.sumOf { it.orbsFor(nitro) }

@Composable
private fun ProfileRow(account: Account, active: Boolean, state: SessionState, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val trouble = active && (state.problem != null || state.phase == SessionPhase.LOADING || state.phase == SessionPhase.UNSUPPORTED)
    Row(
        modifier.fillMaxWidth().pressClickable(haptic = true, onClick = onClick).padding(start = if (account.decoration.isBlank()) 16.dp else 22.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ProfileFace(account, 60.dp, statusColor(account, active, state), moves = active)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(account.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (trouble) account.who(true, state) else account.known(), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            account.orbs?.takeIf { account.signedIn }?.let { orbs ->
                Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    OrbIcon(17.dp)
                    Text(formatCount(orbs), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
        account.openQuests?.takeIf { it > 0 && account.signedIn }?.let { Text(if (it == 1) tr("1 quest") else tr("%s quests", it), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1) }
        account.readyQuests?.takeIf { it > 0 && account.signedIn }?.let { ready ->
            val label = tr("%s ready to claim", ready)
            Box(
                Modifier.height(24.dp).defaultMinSize(minWidth = 24.dp).clip(CircleShape).background(scheme.primary).padding(horizontal = 7.dp).semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) { Text(ready.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = scheme.onPrimary) }
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = scheme.onSurfaceVariant)
    }
}
