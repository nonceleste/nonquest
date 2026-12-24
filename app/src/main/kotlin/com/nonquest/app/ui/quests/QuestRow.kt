package com.nonquest.app.ui.quests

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nonquest.app.R
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.nitroBonus
import com.nonquest.app.quests.statusLine
import com.nonquest.app.quests.subtitle
import com.nonquest.app.quests.title
import com.nonquest.app.queue.ItemStatus
import com.nonquest.app.queue.QueueItem
import com.nonquest.app.ui.common.OrbIcon
import com.nonquest.app.ui.common.PillButton
import com.nonquest.app.ui.common.QuestImage
import com.nonquest.app.ui.common.pressClickable

private val NitroPill = Brush.horizontalGradient(listOf(Color(0xFF32124A), Color(0xFF7A1B74)))

/** Reward first, the way Questku shows it: Orb icon, amount, then the Nitro bonus, which moves below when large text needs the room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RewardTitle(quest: Quest, nitro: Boolean, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                quest.orbs > 0 -> OrbIcon(22.dp)
                quest.rewardImage.isNotBlank() -> AsyncImage(quest.rewardImage, contentDescription = null, modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)))
            }
            Text(
                quest.title(nitro),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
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

class QuestRowActions(val onToggle: (Quest) -> Unit, val onOpen: (Quest) -> Unit, val onClaim: (Quest) -> Unit, val onExplain: (Quest) -> Unit)

@Composable
fun QuestRow(
    quest: Quest,
    nitro: Boolean,
    actions: QuestRowActions,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    queued: QueueItem? = null
) {
    // A quest that failed can be picked again right away.
    val selectable = quest.canRun && (queued == null || queued.status == ItemStatus.FAILED)
    val tap = when {
        selectable -> actions.onToggle
        quest.completed || quest.canRun -> actions.onOpen
        else -> actions.onExplain
    }
    Column(
        modifier
            .pressClickable(haptic = true) { tap(quest) }
            .semantics {
                if (selectable) {
                    role = Role.Checkbox
                    toggleableState = ToggleableState(selected)
                }
            }
    ) {
        Row(
            Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.clickable(onClickLabel = tr("Open on Discord")) { actions.onOpen(quest) }) { QuestImage(quest.image, 52.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                RewardTitle(quest, nitro)
                SmallText(quest.subtitle())
                SmallText(queued?.label() ?: quest.statusLine())
            }
            when {
                quest.readyToClaim -> ClaimButton { actions.onClaim(quest) }
                queued?.status == ItemStatus.RUNNING -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                selectable -> SelectBox(selected)
            }
        }
        val shown = maxOf(quest.fraction, queued?.let { (it.value / quest.target).toFloat().coerceIn(0f, 1f) } ?: 0f)
        if (!quest.completed && shown > 0f) LinearProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

private fun QueueItem.label(): String = when (status) {
    ItemStatus.WAITING -> tr("In the queue")
    ItemStatus.RUNNING -> tr("Running now")
    ItemStatus.DONE -> tr("Finished")
    ItemStatus.FAILED -> tr(reason ?: tr("Did not finish"))
}

@Composable
private fun SmallText(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis
)

/** Discord only accepts claims from its own button, so this opens the quest in Discord. */
@Composable
private fun ClaimButton(onClick: () -> Unit) {
    PillButton(onClick, primary = true, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(tr("Claim")) }
}

@Composable
private fun SelectBox(selected: Boolean) {
    val shape = RoundedCornerShape(9.dp)
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.padding(end = 8.dp).size(26.dp).clip(shape)
            .background(if (selected) scheme.primary else Color.Transparent)
            .border(2.dp, if (selected) scheme.primary else scheme.outline, shape),
        contentAlignment = Alignment.Center
    ) { if (selected) Icon(Icons.Rounded.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(18.dp)) }
}
