package com.nonquest.app.ui.quests

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.nonquest.app.accounts.Account
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.OrbBalance
import com.nonquest.app.ui.common.PillButton
import com.nonquest.app.ui.common.formatRelativeTime
import com.nonquest.app.ui.common.pressClickable
import kotlinx.coroutines.delay

class AccountActions(
    val onOpen: () -> Unit,
    val onOpenQuests: () -> Unit,
    val onRefresh: () -> Unit,
    val onSwitch: (Account) -> Unit,
    val onRename: (Account) -> Unit,
    val onSignOut: () -> Unit,
    val onDelete: (Account) -> Unit
)

private fun Account.who(active: Boolean, state: SessionState): String = when {
    active && state.problem != null && state.phase in setOf(SessionPhase.LOADING, SessionPhase.IDLE) -> tr("Not connected")
    active && state.phase == SessionPhase.LOADING -> tr("Connecting to Discord")
    active && state.phase == SessionPhase.UNSUPPORTED -> tr("Not supported")
    !signedIn -> tr("Not signed in")
    active && userName.isNotBlank() -> tr("Signed in as %s", userName)
    else -> listOfNotNull(userName.ifBlank { tr("Signed in") }, lastSyncedAt?.let { formatRelativeTime(it) }).joinToString(", ")
}

/** Only numbers Discord sent. An account that was never read says so. */
private fun Account.summary(): String {
    val ready = readyQuests
    val open = openQuests
    return when {
        !signedIn -> tr("Sign in to see its quests")
        ready == null || open == null -> tr("Quests not loaded yet")
        ready + open == 0 -> tr("No quests right now")
        else -> listOfNotNull(tr("%s ready to claim", ready).takeIf { ready > 0 }, tr("%s to do", open).takeIf { open > 0 }).joinToString(", ")
    }
}

/** One profile without a box: its Discord picture, who it is, and what waits there. A tap shows its quests below. */
@Composable
fun ProfileRow(account: Account, active: Boolean, open: Boolean, state: SessionState, progress: Float?, canDelete: Boolean, actions: AccountActions, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "profileArrow")
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().pressClickable(haptic = true, onClick = onToggle)
            .semantics { stateDescription = if (open) tr("Open") else tr("Closed") }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ProfileFace(account, open, progress)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(account.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(account.who(active, state), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(account.summary(), Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, color = scheme.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Rounded.ExpandMore, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn })
            }
        }
        AccountMenu(
            anchor = { show ->
                IconButton(onClick = show) { Icon(Icons.Rounded.MoreVert, contentDescription = tr("Options for %s", account.name), tint = scheme.onSurfaceVariant) }
            }
        ) { close ->
            val here = active && state.phase == SessionPhase.SIGNED_IN
            MenuItem(tr("Rename"), Icons.Outlined.Edit) { close(); actions.onRename(account) }
            if (here) MenuItem(tr("Quests on Discord"), Icons.Outlined.Explore) { close(); actions.onOpenQuests() }
            if (here) MenuItem(tr("Refresh quests"), Icons.Outlined.Refresh) { close(); actions.onRefresh() }
            if (active && account.signedIn) MenuItem(tr("Sign out"), Icons.AutoMirrored.Outlined.Logout) { close(); actions.onSignOut() }
            if (canDelete) MenuItem(tr("Delete profile"), Icons.Outlined.DeleteOutline) { close(); actions.onDelete(account) }
        }
    }
}

/** What an open profile shows above its quests: the way into Discord, the Orbs, and why there may be no list yet. */
@Composable
fun ProfileDetails(account: Account, state: SessionState, actions: AccountActions, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillButton(actions.onOpen, Modifier.weight(1f), primary = true) { Text(if (account.signedIn) tr("Open Discord") else tr("Sign in"), maxLines = 1) }
        if (state.phase == SessionPhase.SIGNED_IN && state.orbs >= 0) OrbBalance(state.orbs)
    }
    state.syncedAt?.takeIf { state.problem == null }?.let { SyncLine(it, state.refreshing) }
    state.problem?.let {
        Text(tr(it), style = MaterialTheme.typography.bodyMedium)
        PillButton(actions.onRefresh) { Text(tr("Try again")) }
    }
    val waiting = state.phase == SessionPhase.LOADING || state.phase == SessionPhase.SIGNED_IN && state.syncedAt == null
    if (waiting && state.problem == null) {
        Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            Text(tr("Loading the quests of this account"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Answers a tap on refresh, and says how old the list below is. */
@Composable
private fun SyncLine(syncedAt: Long, refreshing: Boolean) {
    val now by produceState(System.currentTimeMillis(), syncedAt) {
        while (true) {
            value = System.currentTimeMillis()
            delay(30_000)
        }
    }
    Text(
        if (refreshing) tr("Refreshing") else tr("Updated %s", formatRelativeTime(syncedAt, now).replaceFirstChar(Char::lowercase)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun AccountMenu(anchor: @Composable (open: () -> Unit) -> Unit, items: @Composable (close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        anchor { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offset = DpOffset(0.dp, 6.dp),
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp,
            modifier = Modifier.widthIn(min = 198.dp)
        ) { items { expanded = false } }
    }
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        },
        text = { Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium) },
        onClick = onClick
    )
}
