package com.nonquest.app.ui.quests

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nonquest.app.R
import com.nonquest.app.discord.questUrl
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.elapsedLabel
import com.nonquest.app.quests.endLabel
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.nitroBonus
import com.nonquest.app.quests.statusLine
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.taskKind
import com.nonquest.app.quests.title
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.queue.QueueItem
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.OrbIcon
import com.nonquest.app.ui.common.QuestPicture
import com.nonquest.app.ui.common.discordIcon
import com.nonquest.app.ui.common.pressClickable

private val NitroPill = Color(0xFF8B2A93)
val DoneGreen = Color(0xFF23A55A)
val PlateInk = Color(0xFFC9CCD6)

/** Discord gives white logos, so they need a dark plate in the light theme too. */
private val LogoPlate = Color(0xFF131313)

/** Faces and logos sit in the upper half of these pictures, so a flat cut keeps that half. */
val CoverFocus: Alignment = BiasAlignment(0f, -0.35f)

val Quest.picture: String get() = cover.ifBlank { image }

class QuestRowActions(val onToggle: (Quest) -> Unit, val onOpen: (Quest) -> Unit, val onClaim: (Quest) -> Unit, val onExplain: (Quest) -> Unit)

/** The quest card of Discord: the game's own picture and logo, who promotes it, the reward, what to do, and the buttons. */
@Composable
fun QuestCardFrame(quest: Quest, nitro: Boolean, share: Float, line: String, modifier: Modifier = Modifier, coverHeight: Dp = 120.dp, picked: Boolean = false, onOpen: () -> Unit, buttons: @Composable RowScope.() -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val back = scheme.surfaceContainerLow
    Column(modifier.fillMaxWidth().clip(shape).background(back).border(if (picked) 2.dp else 1.dp, if (picked) scheme.primary else scheme.outlineVariant, shape)) {
        Box(Modifier.fillMaxWidth().height(coverHeight)) {
            QuestPicture(quest.hero.ifBlank { quest.picture }, Modifier.fillMaxSize().clickable(onClickLabel = tr("Open on Discord"), onClick = onOpen), CoverFocus)
            CardMenu(quest, onOpen, Modifier.align(Alignment.TopEnd).padding(6.dp))
        }
        Column(Modifier.fillMaxWidth().background(LogoPlate).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { GameLogo(quest, Modifier.height(36.dp).widthIn(max = 160.dp), Alignment.CenterStart) }
                if (!quest.completed) quest.endLabel()?.let { Text(it.replaceFirstChar(Char::uppercase), color = PlateInk, style = MaterialTheme.typography.bodySmall, maxLines = 1) }
            }
            if (quest.publisher.isNotBlank()) Publisher(quest.publisher)
        }
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RewardRing(quest, share, 66.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("%s quest", quest.subtitle()).uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = scheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                RewardTitle(quest, nitro)
                Text(line, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
        HorizontalDivider(color = scheme.outlineVariant)
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons)
    }
}

/** The game's logo from Discord, or its name when there is none. */
@Composable
fun GameLogo(quest: Quest, modifier: Modifier, alignment: Alignment) {
    var missing by remember(quest.logo) { mutableStateOf(quest.logo.isBlank()) }
    if (missing) Text(quest.subtitle(), color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    else AsyncImage(quest.logo, contentDescription = quest.subtitle(), contentScale = ContentScale.Fit, alignment = alignment, onError = { missing = true }, modifier = modifier)
}

@Composable
private fun Publisher(name: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(tr("Promoted by"), color = PlateInk, style = MaterialTheme.typography.bodySmall, maxLines = 1)
    Icon(Icons.Rounded.Verified, contentDescription = null, tint = DoneGreen, modifier = Modifier.size(16.dp))
    Text(name, color = Color.White, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun CardMenu(quest: Quest, onOpen: () -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    Box(modifier) {
        RoundIcon(Icons.Rounded.MoreHoriz, tr("Options for %s", quest.subtitle())) { open = true }
        PopupMenu(open, { open = false }) {
            MenuItem(tr("Open on Discord"), Icons.AutoMirrored.Rounded.OpenInNew) { open = false; onOpen() }
            MenuItem(tr("Copy link"), Icons.Rounded.Link) { open = false; clipboard.setText(AnnotatedString(questUrl(quest.id))) }
        }
    }
}

/** What the quest gives, with the progress around it. */
@Composable
fun RewardRing(quest: Quest, share: Float, size: Dp) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val shown by animateFloatAsState(share.coerceIn(0f, 1f), label = "questShare")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val line = size.toPx() * 0.065f
            val ring = Size(this.size.width - line, this.size.height - line)
            drawArc(track, 0f, 360f, false, Offset(line / 2, line / 2), ring, style = Stroke(line))
            if (shown > 0f) drawArc(DoneGreen, -90f, 360f * shown, false, Offset(line / 2, line / 2), ring, style = Stroke(line, cap = StrokeCap.Round))
        }
        RewardArt(quest, Modifier.size(size * 0.8f).clip(CircleShape))
    }
}

/** Discord's own pictures of a small and a large amount of Orbs. */
private const val FEW_ORBS = "https://cdn.discordapp.com/assets/content/d4fc1c99b3e3044530f08ede0156d1d43a13bf78f0f539e240b63f2d4dad3554.webm?format=webp"
private const val MANY_ORBS = "https://cdn.discordapp.com/assets/content/864e5841fd9af8da3c50ad6d6220bee54e8c2da2d36d3c85d0a5ae95cdbf095e.webm?format=webp"
private const val MANY = 500

@Composable
fun RewardArt(quest: Quest, modifier: Modifier) {
    val url = if (quest.orbs > 0) if (quest.orbs >= MANY) MANY_ORBS else FEW_ORBS else quest.rewardImage
    var missing by remember(url) { mutableStateOf(url.isBlank()) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainer), contentAlignment = Alignment.Center) {
        when {
            !missing -> AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, onError = { missing = true }, modifier = Modifier.fillMaxSize())
            quest.orbs > 0 -> OrbIcon(28.dp)
            else -> Icon(Icons.Outlined.CardGiftcard, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The reward, then the Nitro bonus, which moves below when large text needs the room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RewardTitle(quest: Quest, nitro: Boolean, orb: Boolean = false) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (orb && quest.orbs > 0) Box(Modifier.align(Alignment.CenterVertically)) { OrbIcon(22.dp) }
        Text(quest.title(nitro), Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        quest.nitroBonus()?.let { NitroBadge(if (nitro) it else tr("Unlock %s", it), Modifier.align(Alignment.CenterVertically)) }
    }
}

@Composable
private fun NitroBadge(label: String, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(NitroPill).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(painterResource(R.drawable.ic_nitro), contentDescription = "Nitro", tint = Color.White, modifier = Modifier.size(13.dp))
        Text(label, color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun QuestCard(quest: Quest, view: QuestView, modifier: Modifier = Modifier) {
    val actions = view.actions
    val queued = view.queued(quest)
    // A quest that failed can be picked again right away.
    val runnable = quest.canRun && (queued == null || queued.status == ItemStatus.FAILED)
    val picked = quest.id in view.selected
    val share = maxOf(quest.fraction, queued?.takeIf { quest.target > 0 }?.let { (it.value / quest.target).toFloat() } ?: 0f)
    QuestCardFrame(quest, view.state.nitro, share, queued?.label(quest) ?: quest.statusLine(view.state.nitro, view.speed), modifier, picked = picked && runnable, onOpen = { actions.onOpen(quest) }) {
        when {
            quest.readyToClaim -> MainAction(tr("Claim"), Icons.Rounded.Redeem) { actions.onClaim(quest) }
            quest.claimed -> MainAction(tr("See the reward"), Icons.Rounded.Redeem, primary = false) { actions.onOpen(quest) }
            runnable -> {
                ActionButton({ actions.onToggle(quest) }, Modifier.weight(1f), bright = true, icon = if (picked) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.PlaylistAdd, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(if (picked) tr("Picked") else tr("Pick"), fontWeight = FontWeight.Bold, maxLines = 1)
                }
                MainAction(if (queued != null) tr("Try again") else if (view.queue.isOpen) tr("Add") else tr("Start"), if (queued != null) Icons.Rounded.Refresh else if (view.queue.isOpen) Icons.Rounded.Add else Icons.Rounded.PlayArrow) { view.desk.start(quest); view.onStarted() }
            }
            quest.runsActivity && quest.enrolled -> MainAction(tr("Run the activity"), Icons.Rounded.PlayArrow) { view.desk.activities.ask(quest) }
            quest.runsActivity -> MainAction(tr("Join on Discord"), discordIcon(), primary = false) { actions.onOpen(quest) }
            quest.canRun -> MainAction(tr("See the queue"), Icons.Rounded.VideoLibrary, primary = false, onClick = view.onStarted)
            else -> MainAction(if (quest.enrolled) tr("Open on Discord") else tr("Join on Discord"), discordIcon(), primary = false) { actions.onExplain(quest) }
        }
    }
}

@Composable
fun RowScope.MainAction(label: String, icon: ImageVector, primary: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) =
    ActionButton(onClick, Modifier.weight(1f), primary = primary, enabled = enabled, icon = icon, contentPadding = PaddingValues(horizontal = 12.dp)) {
        Text(label, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }

private fun QueueItem.label(quest: Quest): String = when (status) {
    ItemStatus.WAITING -> if (quest.enrolled) tr("In the queue") else tr("Waiting to join")
    ItemStatus.JOINING -> tr("Joining")
    ItemStatus.RUNNING -> tr("Running now")
    ItemStatus.DONE -> tr("Finished")
    ItemStatus.FAILED -> tr(reason ?: tr("Did not finish"))
}

private val WalletBack = Color(0xFF1B0B33)

/** A leaning edge between a picture and the flat color beside it. */
private val SlantedStart = GenericShape { size, _ ->
    moveTo(size.height * 0.2f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
}

/** Orbs on Discord's own Orb picture. [waiting] is what its open quests can still give. */
@Composable
fun OrbWallet(title: String, orbs: Int, waiting: Int?, modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(20.dp)).background(WalletBack)) {
    AsyncImage(MANY_ORBS, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.5f).clip(SlantedStart))
    Column(Modifier.align(Alignment.CenterStart).padding(start = 18.dp)) {
        Text(title, color = WalletInk, style = MaterialTheme.typography.bodyMedium)
        Text(formatCount(orbs), color = Color.White, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        if (waiting != null && waiting > 0) Text(tr("+%s waiting", formatCount(waiting)), color = WalletInk, style = MaterialTheme.typography.bodyMedium)
    }
}

private val WalletInk = Color(0xFFD9CCF2)

/** An open quest as one wide picture: the game on the left, what it gives and how far it is on the right. */
@Composable
fun QuestBanner(quest: Quest, view: QuestView, modifier: Modifier = Modifier, onClick: () -> Unit) =
    WideBanner(quest, quest.title(view.state.nitro), modifier, maxOf(quest.fraction, view.shareOf(quest)), onClick) { PlateLine(quest.shortLine()) }

/** [lines] stand below the reward. */
@Composable
fun WideBanner(quest: Quest, reward: String, modifier: Modifier = Modifier, share: Float = 0f, onClick: () -> Unit, lines: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().pressClickable(onClick = onClick).clip(RoundedCornerShape(16.dp))) {
        Box(Modifier.matchParentSize()) {
            QuestPicture(quest.hero.ifBlank { quest.picture }, Modifier.fillMaxHeight().fillMaxWidth(0.52f), CoverFocus)
            Box(Modifier.fillMaxHeight().fillMaxWidth(0.52f).background(Color.Black.copy(alpha = 0.4f)))
            Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(0.56f).background(LogoPlate, SlantedStart))
        }
        // Large text makes the banner taller instead of being cut off.
        Row(Modifier.fillMaxWidth().heightIn(min = 92.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { GameLogo(quest, Modifier.height(46.dp).widthIn(max = 128.dp), Alignment.CenterStart) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (quest.orbs > 0) OrbIcon(18.dp)
                    Text(reward, color = Color.White, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                lines()
            }
        }
        if (share > 0f) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = 0.18f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).background(DoneGreen))
        }
    }
}

/** One line on the dark plate of a [WideBanner], which stays dark in the light theme. */
@Composable
fun PlateLine(text: String, color: Color = PlateInk, weight: FontWeight? = null) =
    Text(text, color = color, style = MaterialTheme.typography.bodySmall, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis)

private fun Quest.shortLine(): String {
    val kind = taskKind?.let { tr(it.label) }
    return when {
        progress > 0 && target > 0 -> tr("%s of %s", elapsedLabel(progress), durationLabel(target))
        needsConsole -> tr("Needs a console")
        runsActivity -> tr("Activity")
        !canRun || kind == null -> tr("Needs the game")
        else -> "$kind, ${durationLabel(target)}"
    }
}
