package com.nonquest.app.ui.quests

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.QuestFilter
import com.nonquest.app.quests.QuestSort
import com.nonquest.app.quests.QuestStatus
import com.nonquest.app.quests.RewardKind
import com.nonquest.app.quests.TaskKind

@Composable
fun QuestToolbar(view: QuestView, modifier: Modifier = Modifier, onRefresh: (() -> Unit)? = null) {
    var custom by rememberSaveable { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolButton(tr("Custom")) { custom = true }
            SortButton(view)
            FilterButton(view)
        }
        onRefresh?.let { refresh ->
            Box(
                Modifier.size(44.dp).clip(ToolShape).background(MaterialTheme.colorScheme.surfaceContainer).clickable(role = Role.Button, onClick = refresh),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Rounded.Refresh, contentDescription = tr("Refresh"), modifier = Modifier.size(20.dp)) }
        }
    }
    if (custom) CustomPickSheet(view, onDismiss = { custom = false })
}

private val ToolShape = RoundedCornerShape(12.dp)

@Composable
private fun ToolButton(label: String, opens: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clip(ToolShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = if (opens) 8.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        if (opens) Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
    }
}

@Composable
private fun ToolMenu(open: Boolean, onDismiss: () -> Unit, items: @Composable () -> Unit) = DropdownMenu(
    expanded = open,
    onDismissRequest = onDismiss,
    shape = RoundedCornerShape(16.dp),
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    shadowElevation = 0.dp,
    tonalElevation = 0.dp
) { items() }

@Composable
private fun PickItem(label: String, picked: Boolean, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(label) },
    trailingIcon = { if (picked) Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
    onClick = onClick,
    modifier = Modifier.semantics { selected = picked }
)

@Composable
private fun SortButton(view: QuestView) {
    var open by remember { mutableStateOf(false) }
    Box {
        ToolButton(tr(view.sort.label), opens = true) { open = true }
        ToolMenu(open, { open = false }) {
            QuestSort.entries.forEach { sort -> PickItem(tr(sort.label), sort == view.sort) { view.desk.sort.value = sort; open = false } }
        }
    }
}

@Composable
private fun FilterButton(view: QuestView) {
    var open by remember { mutableStateOf(false) }
    val filter = view.filter
    fun set(next: QuestFilter) { view.desk.filter.value = next }
    Box {
        ToolButton(if (filter.size > 0) tr("Filter, %s on", filter.size) else tr("Filter"), opens = true) { open = true }
        ToolMenu(open, { open = false }) {
            MenuTitle(tr("Reward"))
            RewardKind.entries.forEach { PickItem(tr(it.label), it in filter.rewards) { set(filter.copy(rewards = filter.rewards.flip(it))) } }
            MenuTitle(tr("Task"))
            TaskKind.entries.forEach { PickItem(tr(it.label), it in filter.tasks) { set(filter.copy(tasks = filter.tasks.flip(it))) } }
            MenuTitle(tr("Status"))
            QuestStatus.entries.forEach { PickItem(tr(it.label), it in filter.statuses) { set(filter.copy(statuses = filter.statuses.flip(it))) } }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
            DropdownMenuItem(text = { Text(tr("Clear filters")) }, enabled = filter.size > 0, onClick = { set(QuestFilter()); open = false })
        }
    }
}

private fun <T> Set<T>.flip(item: T): Set<T> = if (item in this) this - item else this + item

@Composable
private fun MenuTitle(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.secondary,
    modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 2.dp)
)
