package com.nonquest.app.ui.discord

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nonquest.app.discord.ClaimStep
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.nextToClaim
import com.nonquest.app.quests.orbsFor
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.title
import com.nonquest.app.ui.quests.DoneGreen
import com.nonquest.app.ui.quests.GameLogo
import com.nonquest.app.ui.quests.MainAction
import com.nonquest.app.ui.quests.RewardArt
import com.nonquest.app.ui.theme.alert

/** Below this height the page needs the room more than the row of rewards does. */
private const val ROOMY_DP = 560

/** All rewards of this visit, what to do for the open one, and the way to the next. [round] holds them in their fixed order. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClaimBar(quest: Quest, round: List<Quest>, step: ClaimStep, refreshing: Boolean, nitro: Boolean, onOpen: (Quest) -> Unit, onCheck: () -> Unit, onDone: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val waiting = round.filter { it.readyToClaim }
    val next = round.nextToClaim(quest.id)
    val finished = quest.claimed && next == null
    // A captcha opens after the press and needs the room, and so does a keyboard.
    val roomy = LocalConfiguration.current.screenHeightDp >= ROOMY_DP && !WindowInsets.isImeVisible && (quest.claimed || step != ClaimStep.PRESSED)
    Column(Modifier.fillMaxWidth().background(scheme.surfaceContainer).padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (roomy) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (finished) tr("All rewards claimed") else tr("Ready to claim"), Modifier.alignByBaseline(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                Text(worth(if (finished) round.filter { it.claimed } else waiting, nitro), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Rewards(round, quest, onOpen)
        }
        val missing = !quest.claimed && step == ClaimStep.MISSING
        Column(Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                if (quest.claimed) tr("Claimed: %s", quest.title(nitro)) else if (missing) tr("Discord did not show this quest") else "${quest.subtitle()}, ${quest.title(nitro)}",
                color = if (missing) scheme.alert else scheme.onSurface, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                when {
                    finished -> tr("No more rewards to claim")
                    quest.claimed -> tr("%s more to claim", waiting.size)
                    missing -> tr("Try again in a moment, or skip it.")
                    step == ClaimStep.FINDING -> tr("Looking for this quest on Discord")
                    step == ClaimStep.MARKED -> tr("Press the marked button. If a captcha shows, solve it.")
                    refreshing -> tr("Refreshing")
                    else -> tr("Waiting for Discord. If a captcha shows, solve it.")
                },
                style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant
            )
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                finished -> MainAction(tr("Done"), Icons.Rounded.Check, onClick = onDone)
                missing -> MainAction(tr("Try again"), Icons.Rounded.Refresh) { onOpen(quest) }
                !quest.claimed && step == ClaimStep.PRESSED -> MainAction(tr("Check"), Icons.Rounded.Refresh, onClick = onCheck)
                !quest.claimed -> MainAction(tr("Claim"), Icons.Rounded.Redeem, enabled = step == ClaimStep.MARKED) { onOpen(quest) }
                else -> MainAction(tr("Next"), Icons.AutoMirrored.Rounded.ArrowForward) { next?.let(onOpen) }
            }
            if (!finished) MainAction(tr("Skip"), Icons.Rounded.SkipNext, primary = false, enabled = !quest.claimed && next != null) { next?.let(onOpen) }
        }
    }
}

private fun worth(quests: List<Quest>, nitro: Boolean): String {
    val orbs = quests.sumOf { it.orbsFor(nitro) }
    return listOfNotNull(if (quests.size == 1) tr("1 reward") else tr("%s rewards", quests.size), if (orbs > 0) tr("%s Orbs", formatCount(orbs)) else null).joinToString(", ")
}

@Composable
private fun Rewards(round: List<Quest>, current: Quest, onOpen: (Quest) -> Unit) {
    val list = rememberLazyListState()
    val here = round.indexOfFirst { it.id == current.id }
    LaunchedEffect(here) { if (here >= 0) list.animateScrollToItem((here - 1).coerceAtLeast(0)) }
    LazyRow(state = list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(round, key = { it.id }) { quest -> RewardChip(quest, quest.id == current.id) { onOpen(quest) } }
    }
}

@Composable
private fun RewardChip(quest: Quest, open: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val claimed = tr("Claimed")
    Box(
        Modifier.width(66.dp).clip(shape).background(ChipShade).border(2.dp, if (open) scheme.primary else Color.Transparent, shape)
            .selectable(open, enabled = quest.readyToClaim && !open, role = Role.Tab, onClick = onClick)
            .semantics { if (quest.claimed) stateDescription = claimed }
    ) {
        Column(Modifier.fillMaxWidth().alpha(if (quest.claimed) 0.4f else 1f).padding(vertical = 7.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            RewardArt(quest, Modifier.size(34.dp).clip(CircleShape))
            Box(Modifier.height(15.dp), contentAlignment = Alignment.Center) { GameLogo(quest, Modifier.height(15.dp).fillMaxWidth(), Alignment.Center) }
        }
        if (quest.claimed) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp).background(DoneGreen, CircleShape).padding(3.dp))
    }
}

/** Discord's logos are white, so they stand on a dark plate in the light theme too. */
private val ChipShade = Color(0xFF27272E)
