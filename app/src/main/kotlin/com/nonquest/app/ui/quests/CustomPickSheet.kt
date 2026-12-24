package com.nonquest.app.ui.quests

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.CustomPick
import com.nonquest.app.quests.QuestCategory
import com.nonquest.app.quests.RewardKind
import com.nonquest.app.quests.TaskKind
import com.nonquest.app.quests.category
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.quests.formatCount
import com.nonquest.app.quests.kinds
import com.nonquest.app.quests.orbsFor
import com.nonquest.app.quests.sortedFor
import com.nonquest.app.quests.taskKind
import com.nonquest.app.ui.common.ChoiceChip
import com.nonquest.app.ui.common.PillButton
import com.nonquest.app.ui.common.WideButton
import kotlin.math.roundToInt

/** Questku's custom selection, minus its bug: joined and not joined are one choice here, never both. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomPickSheet(view: QuestView, onDismiss: () -> Unit) {
    val visible = rememberVisibleQuests(view.state)
    val open = remember(visible) { visible.filter { !it.completed } }
    val runnable = remember(open, view.sort, view.queue) { open.filter { it.canRun && !view.queue.holds(it.id) }.sortedFor(view.sort) }
    var pick by remember { mutableStateOf(CustomPick()) }
    val total = pick.matches(runnable).size
    val chosen = pick.pick(runnable)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(tr("Select quests"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(tr("Leave a group empty to include everything in it."), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Group(tr("Reward")) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        RewardKind.entries.forEach { kind ->
                            val picked = kind in pick.rewards
                            val count = runnable.count { kind in it.kinds }
                            ChoiceChip(tr(kind.label), picked, count = count, enabled = count > 0 || picked, role = Role.Checkbox) {
                                pick = pick.copy(rewards = if (picked) pick.rewards - kind else pick.rewards + kind, limit = null)
                            }
                        }
                    }
                }
                Group(tr("Status")) {
                    Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(null to tr("All"), true to tr("Joined"), false to tr("Not joined")).forEach { (joined, label) ->
                            val count = runnable.count { joined == null || it.enrolled == joined }
                            ChoiceChip(label, pick.joined == joined, count = count, enabled = count > 0 || pick.joined == joined) { pick = pick.copy(joined = joined, limit = null) }
                        }
                    }
                }
                val elsewhere = open.count { it.category == QuestCategory.COMPUTER || it.category == QuestCategory.OTHER }
                if (elsewhere > 0) {
                    val kinds = TaskKind.entries.mapNotNull { kind ->
                        open.count { !it.canRun && it.taskKind == kind }.takeIf { it > 0 }?.let { "${tr(kind.label)} $it" }
                    }.joinToString(", ")
                    Text(
                        tr("Not included, because a phone cannot run them: %s.", kinds),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (total > 0) {
                    Group(tr("How many"), tr("%s of %s", chosen.size, total)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Slider(
                                value = chosen.size.toFloat(),
                                onValueChange = { pick = pick.copy(limit = it.roundToInt().takeIf { count -> count < total }) },
                                valueRange = (if (total > 1) 1f else 0f)..total.toFloat(),
                                steps = (total - 2).coerceAtLeast(0),
                                enabled = total > 1,
                                modifier = Modifier.weight(1f)
                            )
                            PillButton({ pick = pick.copy(limit = null) }) { Text(tr("All")) }
                        }
                    }
                }
            }
            val orbs = chosen.sumOf { it.orbsFor(view.state.nitro) }
            Text(
                if (chosen.isEmpty()) tr("No quest fits these choices")
                else listOfNotNull(if (orbs > 0) tr("%s Orbs", formatCount(orbs)) else null, tr("about %s", durationLabel(chosen.sumOf { it.secondsLeft }))).joinToString(", "),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 18.dp, bottom = 12.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton({ pick = CustomPick() }, Modifier.heightIn(min = 52.dp)) { Text(tr("Reset")) }
                WideButton(tr("Select %s quests", chosen.size), Modifier.weight(1f), enabled = chosen.isNotEmpty()) { view.desk.select(chosen); onDismiss() }
            }
        }
    }
}

@Composable
private fun Group(title: String, detail: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            detail?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
        }
        content()
    }
}
