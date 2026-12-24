package com.nonquest.app.ui.quests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nonquest.app.accounts.Account
import com.nonquest.app.accounts.Accounts
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.orbsFor
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.OrbIcon
import com.nonquest.app.ui.common.SpotlightShape
import com.nonquest.app.ui.common.TabScaffold
import com.nonquest.app.ui.common.barSpace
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

private fun Account.known(): String = if (signedIn) handle.ifBlank { userName.ifBlank { tr("Signed in") } } else tr("Not signed in")

/** The accounts as a plain list. A tap opens the page of that account. */
@Composable
fun ProfilesScreen(state: SessionState, accounts: Accounts, view: QuestView, onOpen: (Account) -> Unit, onAdd: () -> Unit, showWordmark: Boolean, onWordmarkPlaced: (Rect) -> Unit) {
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
                    ProfileRow(account, active, state, Modifier.animateItem().then(if (active) Modifier.guideTarget(GuideTarget.ACCOUNT) else Modifier)) { onOpen(account) }
                }
                accounts.totalOrbs?.let { total ->
                    item(key = "wallet") { OrbWallet(tr("Orbs of all profiles"), total, null, Modifier.animateItem().padding(start = 16.dp, end = 16.dp, top = 14.dp)) }
                }
            }
            RunningBar(view, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = barSpace()))
        }
    }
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
