package com.nonquest.app.ui.status

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nonquest.app.i18n.tr
import com.nonquest.app.status.StatusSource
import com.nonquest.app.status.dropIndex
import com.nonquest.app.status.moved
import kotlinx.coroutines.launch

/** What a row says about one source. */
class SourceRow(val source: StatusSource, val icon: ImageVector, val title: String, val detail: String, val on: Boolean, val onSwitch: (Boolean) -> Unit, val onOpen: () -> Unit)

/** The sources from first to last. The handle at the end moves a row, and the others make room for it. */
@Composable
fun SourceList(rows: List<SourceRow>, onOrder: (List<StatusSource>) -> Unit) {
    val saved = rows.map { it.source }
    // Kept here too, so a dropped row stays where it is while the new order is being saved.
    var order by remember(saved) { mutableStateOf(saved) }
    val heights = remember { mutableStateOf(emptyMap<StatusSource, Int>()) }
    var held by remember { mutableStateOf<StatusSource?>(null) }
    var target by remember { mutableIntStateOf(0) }
    // A plain number, because a value set through a coroutine would still hold the last drag when the next one begins.
    var drag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val save by rememberUpdatedState(onOrder)
    val byKind = rows.associateBy { it.source }

    fun commit(from: Int, to: Int) {
        val next = order.moved(from, to)
        order = next
        held = null
        if (from != to) save(next)
    }

    Column(Modifier.fillMaxWidth()) {
        order.forEachIndexed { index, source ->
            val row = byKind[source] ?: return@forEachIndexed
            key(source) {
                val from = order.indexOf(held)
                val lifted = held == source
                val away = when {
                    held == null || lifted -> 0f
                    index in (from + 1)..target -> -(heights.value[held] ?: 0).toFloat()
                    index in target until from -> (heights.value[held] ?: 0).toFloat()
                    else -> 0f
                }
                val room by animateFloatAsState(away, label = "room")
                Row(
                    Modifier.fillMaxWidth().zIndex(if (lifted) 1f else 0f)
                        .onSizeChanged { heights.value += source to it.height }
                        // Without a held row everything stands still, so a drop does not make the rows jump.
                        .graphicsLayer { translationY = if (lifted) drag else if (held == null) 0f else room }
                        .clip(RoundedCornerShape(14.dp)).background(if (lifted) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background)
                        .clickable(enabled = held == null, onClick = row.onOpen).padding(start = 4.dp)
                        .semantics {
                            customActions = listOfNotNull(
                                if (index > 0) CustomAccessibilityAction(tr("Move up")) { commit(index, index - 1); true } else null,
                                if (index < order.lastIndex) CustomAccessibilityAction(tr("Move down")) { commit(index, index + 1); true } else null
                            )
                        },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SourceText(if (held == null) index + 1 else null, row, Modifier.weight(1f))
                    Switch(row.on, row.onSwitch, Modifier.semantics { contentDescription = row.title })
                    Box(
                        Modifier.size(48.dp).pointerInput(source, order) {
                            val start = order.indexOf(source)
                            fun release() {
                                val to = target
                                val sizes = order.map { heights.value[it] ?: 0 }
                                val rest = if (to > start) sizes.subList(start + 1, to + 1).sum() else -sizes.subList(to, start).sum()
                                scope.launch {
                                    animate(drag, rest.toFloat()) { value, _ -> drag = value }
                                    commit(start, to)
                                }
                            }
                            detectVerticalDragGestures(
                                onDragStart = {
                                    held = source
                                    target = start
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag = 0f
                                },
                                onDragEnd = ::release,
                                onDragCancel = ::release
                            ) { change, by ->
                                change.consume()
                                drag += by
                                val place = dropIndex(order.map { heights.value[it] ?: 0 }, start, drag)
                                if (place != target) {
                                    target = place
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.DragHandle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}

@Composable
private fun SourceText(rank: Int?, row: SourceRow, modifier: Modifier) = Row(modifier.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val scheme = MaterialTheme.colorScheme
    Text(rank?.toString().orEmpty(), Modifier.width(14.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = scheme.onSurfaceVariant)
    Icon(row.icon, contentDescription = null, tint = scheme.secondary, modifier = Modifier.size(24.dp))
    Column(Modifier.weight(1f)) {
        Text(row.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(row.detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
