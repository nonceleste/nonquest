package com.nonquest.app.ui.quests

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import coil.compose.AsyncImage
import com.nonquest.app.accounts.Account
import com.nonquest.app.discord.DiscordApp
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.ClaimPlace
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.title
import com.nonquest.app.status.StatusDesk
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.BackToTop
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.LocalGuide
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.common.discordIcon
import com.nonquest.app.ui.common.guideTarget
import com.nonquest.app.ui.common.pressClickable
import com.nonquest.app.ui.status.StatusCard
import kotlinx.coroutines.delay

class AccountActions(
    val onOpen: () -> Unit,
    val onToken: () -> Unit,
    val onOpenQuests: () -> Unit,
    val onRefresh: () -> Unit,
    val onRename: (Account) -> Unit,
    val onSignOut: () -> Unit,
    val onDelete: (Account) -> Unit,
    val onClaimPlace: (ClaimPlace?) -> Unit
)

private enum class Shelf(val label: String) {
    TODO("Quests"), READY("Claim"), REWARDS("Rewards");

    fun holds(quest: Quest) = when (this) {
        TODO -> !quest.completed
        READY -> quest.readyToClaim
        REWARDS -> quest.claimed
    }
}

/** The page of the active account, laid out like a profile on Discord, with its quests as a grid of pictures. */
@Composable
fun ProfilePage(account: Account, state: SessionState, view: QuestView, status: StatusDesk, canDelete: Boolean, actions: AccountActions, onBack: () -> Unit, onOpenQuests: (Quest?) -> Unit, onOpenStatus: () -> Unit) {
    val quests = rememberVisibleQuests(state)
    var shelf by rememberSaveable(account.id) { mutableStateOf(Shelf.TODO) }
    val loaded = state.phase == SessionPhase.SIGNED_IN && state.syncedAt != null
    val shown = quests.filter(shelf::holds)
    val guide = LocalGuide.current
    LaunchedEffect(loaded && quests.isNotEmpty()) {
        if (!loaded || quests.isEmpty()) return@LaunchedEffect
        delay(450)
        guide.showOnce(GuideTour("profile", listOf(guide.step(GuideTarget.QUEST, tr("Your quests"), tr("Tap a picture to see that quest and start it.")))))
    }
    val context = LocalContext.current
    // Without the Discord app there is only one place, so there is nothing to choose.
    val discordInstalled = remember { DiscordApp.isInstalled(context) }
    val list = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = barSpace() + if (view.current == null) 0.dp else 84.dp)) {
            item(key = "head") { Head(account, state, canDelete, actions, onBack) }
            item(key = "about") {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                    Text(account.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(account.who(true, state), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (account.signedIn && status.available) item(key = "status") { StatusCard(status, onOpenStatus, Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) }
            if (loaded && state.orbs >= 0) item(key = "wallet") { OrbWallet(tr("Orb balance"), state.orbs, quests.waitingOrbs(state.nitro), Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) }
            if (!account.signedIn && state.phase != SessionPhase.LOADING) item(key = "welcome") { SignInChoices(actions) }
            item(key = "limits") { SuspensionNotice(state, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) }
            item(key = "state") { Trouble(state, actions.onRefresh) }
            if (loaded) {
                item(key = "shelves") { Shelves(shelf, { kind -> quests.count(kind::holds) }) { shelf = it } }
                if (shelf == Shelf.READY && discordInstalled) item(key = "claimPlace") { ClaimPlaceRow(account, actions.onClaimPlace, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) }
                if (shown.isEmpty()) item(key = "empty") {
                    Text(
                        when {
                            quests.isEmpty() -> tr("Discord has no quests for this account right now.")
                            shelf == Shelf.READY -> tr("No rewards to claim right now.")
                            shelf == Shelf.REWARDS -> tr("Rewards you claimed show here.")
                            else -> tr("All quests are done.")
                        },
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 36.dp)
                    )
                }
                if (shelf == Shelf.TODO) items(shown, key = { "open-${it.id}" }) { quest ->
                    QuestBanner(quest, view, Modifier.animateItem().padding(start = 16.dp, end = 16.dp, top = 12.dp).then(if (quest === shown.first()) Modifier.guideTarget(GuideTarget.QUEST) else Modifier)) { onOpenQuests(quest) }
                } else items(shown.chunked(2), key = { row -> "tiles-${row.first().id}" }) { row ->
                    Row(Modifier.animateItem().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { quest -> RewardTile(quest, account, state.nitro, Modifier.weight(1f).pressClickable { onOpenQuests(quest) }.clip(RoundedCornerShape(14.dp))) }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                if (quests.isNotEmpty()) item(key = "all") {
                    ActionButton({ onOpenQuests(null) }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) { Text(tr("See all quests"), fontWeight = FontWeight.Bold) }
                }
            }
        }
        // Nothing runs under the clock, so it stays readable on any picture.
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
        BackToTop(list, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = barSpace() + if (view.current == null) 0.dp else 84.dp), from = 4)
        RunningBar(view, Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = barSpace()))
    }
}

@Composable
private fun Head(account: Account, state: SessionState, canDelete: Boolean, actions: AccountActions, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().height(226.dp)) {
        Box(Modifier.fillMaxWidth().height(170.dp).background(account.plainBanner() ?: scheme.primary)) {
            if (account.banner.isNotBlank()) AsyncImage(account.banner, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Row(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back"), onBack)
            Row {
                if (state.phase == SessionPhase.SIGNED_IN) {
                    if (state.refreshing) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.5.dp) }
                    else RoundIcon(Icons.Rounded.Refresh, tr("Refresh"), actions.onRefresh)
                }
                AccountMenu(account, state, canDelete, actions)
            }
        }
        if (account.signedIn) ActionButton(actions.onOpen, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp), primary = true, icon = discordIcon(), contentPadding = PaddingValues(horizontal = 18.dp)) {
            Text(tr("Open Discord"), fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Box(Modifier.align(Alignment.BottomStart).offset(x = if (account.decoration.isBlank()) 10.dp else 18.dp).background(scheme.background, CircleShape).padding(6.dp)) {
            ProfileFace(account, 88.dp, statusColor(account, true, state), moves = true)
        }
    }
}

/** The color Discord shows where an account has no banner. */
private fun Account.plainBanner(): Color? = bannerColor.takeIf { it.isNotBlank() }?.let { runCatching { Color(it.toColorInt()) }.getOrNull() }

@Composable
fun RoundIcon(icon: ImageVector, label: String, onClick: () -> Unit) = Box(
    Modifier.size(44.dp).padding(3.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
) { Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(21.dp)) }

@Composable
private fun AccountMenu(account: Account, state: SessionState, canDelete: Boolean, actions: AccountActions) {
    var open by remember { mutableStateOf(false) }
    val here = state.phase == SessionPhase.SIGNED_IN
    Box {
        RoundIcon(Icons.Rounded.MoreHoriz, tr("Options for %s", account.title)) { open = true }
        PopupMenu(open, { open = false }) {
            if (here) MenuItem(tr("Quests on Discord"), Icons.Outlined.Explore) { open = false; actions.onOpenQuests() }
            if (account.signedIn) MenuItem(tr("Sign out"), Icons.AutoMirrored.Outlined.Logout) { open = false; actions.onSignOut() }
            MenuItem(tr("Rename"), Icons.Outlined.Edit) { open = false; actions.onRename(account) }
            if (canDelete) MenuItem(tr("Delete profile"), Icons.Outlined.DeleteOutline) { open = false; actions.onDelete(account) }
        }
    }
}

@Composable
fun PopupMenu(open: Boolean, onDismiss: () -> Unit, items: @Composable () -> Unit) = DropdownMenu(
    expanded = open,
    onDismissRequest = onDismiss,
    offset = DpOffset(0.dp, 6.dp),
    shape = RoundedCornerShape(14.dp),
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    shadowElevation = 0.dp,
    tonalElevation = 0.dp,
    modifier = Modifier.widthIn(min = 198.dp)
) { items() }

@Composable
fun MenuItem(label: String, icon: ImageVector, onClick: () -> Unit) = DropdownMenuItem(
    leadingIcon = { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp)) },
    text = { Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold) },
    onClick = onClick
)

@Composable
private fun SignInChoices(actions: AccountActions) = Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(tr("Sign in to see your quests"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(tr("Discord\u2019s own page opens. Use your password or a QR code there."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    WideButton(tr("Sign in with Discord"), Modifier.padding(top = 8.dp), icon = discordIcon(), onClick = actions.onOpen)
    WideButton(tr("Sign in with a token"), primary = false, icon = Icons.Rounded.Key, onClick = actions.onToken)
}

/** Why there may be no list yet. */
@Composable
private fun Trouble(state: SessionState, onRetry: () -> Unit) {
    val waiting = state.phase == SessionPhase.LOADING || state.phase == SessionPhase.SIGNED_IN && state.syncedAt == null
    state.problem?.let {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(tr(it), style = MaterialTheme.typography.bodyMedium)
            ActionButton(onRetry, icon = Icons.Rounded.Refresh) { Text(tr("Try again")) }
        }
    }
    if (waiting && state.problem == null) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.5.dp)
            Text(tr("Loading the quests of this account"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Shelves(selected: Shelf, count: (Shelf) -> Int, onSelect: (Shelf) -> Unit) = Row(Modifier.padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 4.dp).selectableGroup()) {
    val scheme = MaterialTheme.colorScheme
    Shelf.entries.forEach { shelf ->
        val here = shelf == selected
        val many = count(shelf)
        Column(Modifier.width(IntrinsicSize.Max).clip(RoundedCornerShape(10.dp)).selectable(here, role = Role.Tab) { onSelect(shelf) }.padding(horizontal = 10.dp)) {
            Text(
                if (many > 0) "${tr(shelf.label)} $many" else tr(shelf.label), color = if (here) scheme.onBackground else scheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(vertical = 11.dp)
            )
            Box(Modifier.fillMaxWidth().height(3.dp).background(if (here) scheme.primary else Color.Transparent, CircleShape))
        }
    }
}

private val RewardShade = Color(0xFF242429)

/** A finished quest shows what it gave, like the Rewards tab of Discord. */
@Composable
private fun RewardTile(quest: Quest, account: Account, nitro: Boolean, modifier: Modifier) = BoxWithConstraints(modifier.aspectRatio(1f).background(RewardShade)) {
    val face = maxWidth * 0.38f
    val plate = maxHeight * 0.4f
    if (quest.decoration.isBlank()) {
        RewardArt(quest, Modifier.fillMaxWidth().height(maxHeight - plate))
    } else {
        // Discord blurs the reward behind itself. A tiny copy drawn large looks the same on every Android version.
        AsyncImage(quest.rewardImage.replace("width=240&height=240", "width=16&height=16"), contentDescription = null, contentScale = ContentScale.Crop, alpha = 0.55f, modifier = Modifier.fillMaxSize())
        ProfileFace(account.copy(decoration = quest.decoration), face, dot = null, moves = false, Modifier.align(BiasAlignment(0f, -0.45f)))
    }
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(plate).background(RewardShade).padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
    ) {
        Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) { GameLogo(quest, Modifier.height(plate * 0.45f).fillMaxWidth(0.7f), Alignment.Center) }
        Text(quest.title(nitro), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
