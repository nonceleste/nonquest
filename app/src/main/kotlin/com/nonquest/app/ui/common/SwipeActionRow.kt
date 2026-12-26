package com.nonquest.app.ui.common

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HINTS_MAX = 3
private const val HINT_COUNT = "swipe_hint_count"
private const val HINT_LEARNED = "swipe_hint_learned"

/** Dragging left uncovers [actions]. With [peek], the row shows a hint of them until the user has swiped once. */
@Composable
fun SwipeActionRow(actionWidth: Dp, modifier: Modifier = Modifier, peek: Boolean = false, actions: @Composable RowScope.(open: Boolean, close: () -> Unit) -> Unit, content: @Composable () -> Unit) {
    val reach = with(LocalDensity.current) { actionWidth.toPx() }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    var open by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val hints = remember { context.getSharedPreferences("ui_hints", Context.MODE_PRIVATE) }

    fun settle(toOpen: Boolean) {
        open = toOpen
        scope.launch { shift.animateTo(if (toOpen) -reach else 0f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)) }
    }

    LaunchedEffect(peek) {
        val shown = hints.getInt(HINT_COUNT, 0)
        if (!peek || hints.getBoolean(HINT_LEARNED, false) || shown >= HINTS_MAX) return@LaunchedEffect
        delay(1300)
        if (open || dragging) return@LaunchedEffect
        hints.edit().putInt(HINT_COUNT, shown + 1).apply()
        shift.animateTo(-reach * 0.42f, tween(Motion.Long + 60, easing = Motion.EmphasizedDecel))
        delay(420)
        if (!open && !dragging) shift.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow))
    }

    // Deleting another profile can take a button away while this row is open.
    LaunchedEffect(reach) { if (open) settle(true) }

    val shown = (-shift.value / reach).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier.matchParentSize()
                .graphicsLayer {
                    alpha = (shown * 1.5f).coerceIn(0f, 1f)
                    scaleX = 0.9f + 0.1f * shown
                    scaleY = scaleX
                }
                .then(if (open) Modifier else Modifier.clearAndSetSemantics {}),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) { actions(open) { settle(false) } }
        Box(
            Modifier.fillMaxWidth().offset { IntOffset(shift.value.roundToInt(), 0) }.background(MaterialTheme.colorScheme.background).pointerInput(reach) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true },
                    onDragEnd = {
                        dragging = false
                        val toOpen = shift.value < -reach * 0.4f
                        if (toOpen != open) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (toOpen) hints.edit().putBoolean(HINT_LEARNED, true).apply()
                        settle(toOpen)
                    },
                    onDragCancel = {
                        dragging = false
                        settle(open)
                    },
                    onHorizontalDrag = { _, by -> scope.launch { shift.snapTo((shift.value + by).coerceIn(-reach * 1.08f, 0f)) } }
                )
            }
        ) {
            content()
            if (open) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { settle(false) } })
        }
    }
}

/** One button behind a [SwipeActionRow]. While the row is closed it must not take a tap or the focus. */
@Composable
fun SwipeAction(icon: ImageVector, label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxHeight().width(60.dp).pressClickable(enabled = enabled, haptic = true, onClick = onClick).clip(RoundedCornerShape(14.dp)).background(if (danger) scheme.error else scheme.surfaceContainerHigh),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) scheme.onError else scheme.secondary, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium, color = if (danger) scheme.onError else scheme.onSurface, maxLines = 1)
    }
}
