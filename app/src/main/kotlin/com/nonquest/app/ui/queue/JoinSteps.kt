package com.nonquest.app.ui.queue

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.Quest
import com.nonquest.app.quests.durationLabel
import com.nonquest.app.queue.QueuePhase
import com.nonquest.app.ui.common.ActionButton
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.common.QuestPicture
import com.nonquest.app.ui.common.barSpace
import com.nonquest.app.ui.quests.ConfirmDialog
import com.nonquest.app.ui.quests.DoneGreen
import com.nonquest.app.ui.quests.NextRow
import com.nonquest.app.ui.quests.QuestView
import com.nonquest.app.ui.quests.millisUntil
import com.nonquest.app.ui.quests.rememberVisibleQuests
import com.nonquest.app.ui.quests.waitLabel

/** Join, run, claim: where the quests stand that Discord has not accepted yet, and what the user can do meanwhile. */
@Composable
fun JoinSteps(view: QuestView, modifier: Modifier = Modifier) {
    val queue = view.queue
    val quests = view.state.quests
    val (joined, total) = queue.joined(quests)
    val limit = millisUntil(maxOf(view.state.enrollBlockedUntil, queue.resumeAt))
    val rewards = rememberVisibleQuests(view.state).filter { it.readyToClaim }
    val stopped = queue.phase == QueuePhase.PAUSED && (queue.resumeAt == 0L || limit == 0L)
    var listing by rememberSaveable { mutableStateOf(false) }
    var cancelling by remember { mutableStateOf(false) }

    if (listing && view.unjoined.isNotEmpty()) WaitingSheet(view, onCancelAll = { cancelling = true }, onDismiss = { listing = false })
    if (cancelling) {
        ConfirmDialog(
            title = tr("Stop joining?"),
            detail = tr("%s leave the queue. The ones you already joined stay.", view.unjoined.size),
            confirm = tr("Stop joining"),
            onConfirm = { cancelling = false; listing = false; view.desk.queue.cancelJoining() },
            onDismiss = { cancelling = false },
            danger = true,
            dismissLabel = tr("Keep them")
        )
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = barSpace()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.widthIn(max = 420.dp)) {
            Step(
                number = 1,
                title = tr("Join"),
                line = when {
                    view.joining -> tr("%s of %s joined", joined, total)
                    stopped -> queue.notice?.let { tr(it) } ?: tr("Paused")
                    limit > 0 -> tr("%s of %s joined. Opens in %s.", joined, total, waitLabel(limit))
                    else -> tr("%s of %s joined. The rest follows after this quest.", joined, total)
                },
                color = MaterialTheme.colorScheme.primary,
                share = if (total > 0) joined.toFloat() / total else 0f,
                moving = view.joining,
                action = {
                    if (view.joining) ActionButton({ cancelling = true }) { Text(tr("Cancel"), fontWeight = FontWeight.Bold) }
                    else if (stopped) ActionButton(view.desk.queue::resume, primary = true, icon = Icons.Rounded.PlayArrow, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(tr("Resume"), fontWeight = FontWeight.Bold) }
                }
            ) { Pictures(view.unjoined) { listing = true } }
            Step(
                number = 2,
                title = tr("Run"),
                line = tr("About %s in total", durationLabel(queue.secondsLeft(quests))),
                color = if (queue.running != null) MaterialTheme.colorScheme.primary else null,
                moving = queue.running != null
            )
            Step(
                number = 3,
                title = tr("Claim"),
                line = when (rewards.size) {
                    0 -> tr("Finished quests wait here for you.")
                    1 -> tr("1 reward is ready")
                    else -> tr("%s rewards are ready", rewards.size)
                },
                color = if (rewards.isNotEmpty()) DoneGreen else null,
                last = true,
                action = {
                    rewards.firstOrNull()?.let { quest ->
                        ActionButton({ view.actions.onClaim(quest) }, primary = true, icon = Icons.Rounded.Redeem, contentPadding = PaddingValues(horizontal = 16.dp)) { Text(tr("Claim"), fontWeight = FontWeight.Bold) }
                    }
                }
            )
        }
    }
}

private val StepSize = 52.dp

/** A null [color] marks a step whose turn has not come. [share] fills the ring around the number, and [moving] sends a dot on to the next step. */
@Composable
private fun Step(
    number: Int,
    title: String,
    line: String,
    color: Color?,
    share: Float = 0f,
    moving: Boolean = false,
    last: Boolean = false,
    action: @Composable () -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val arrival = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrival.animateTo(1f, tween(Motion.Long, delayMillis = (number - 1) * 90, easing = Motion.EmphasizedDecel)) }
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).graphicsLayer { alpha = arrival.value; translationY = (1f - arrival.value) * 28.dp.toPx() },
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            StepNumber(number, color, share)
            if (!last) Track(moving, Modifier.weight(1f).padding(vertical = 4.dp))
        }
        Column(Modifier.weight(1f).padding(bottom = if (last) 0.dp else 30.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = StepSize), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    AnimatedContent(
                        line,
                        transitionSpec = { (slideInVertically(tween(Motion.Medium)) { it / 2 } + fadeIn()) togetherWith (slideOutVertically(tween(Motion.Short)) { -it / 2 } + fadeOut(tween(Motion.Short))) },
                        label = "stepLine"
                    ) { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, modifier = Modifier.semantics { if (moving) liveRegion = LiveRegionMode.Polite }) }
                }
                action()
            }
            extra()
        }
    }
}

@Composable
private fun StepNumber(number: Int, color: Color?, share: Float) {
    val scheme = MaterialTheme.colorScheme
    val back by animateColorAsState(color ?: scheme.surfaceContainerHigh, tween(Motion.Long), label = "stepColor")
    val ink by animateColorAsState(if (color == null) scheme.onSurfaceVariant else Color.White, tween(Motion.Long), label = "stepInk")
    val shown by animateFloatAsState(share, tween(Motion.Long, easing = Motion.Emphasized), label = "stepShare")
    val ring = scheme.secondary
    Box(Modifier.size(StepSize), contentAlignment = Alignment.Center) {
        if (shown > 0f) Canvas(Modifier.fillMaxSize()) {
            val width = 3.dp.toPx()
            drawArc(ring, -90f, 360f * shown, false, Offset(width / 2, width / 2), Size(size.width - width, size.height - width), style = Stroke(width, cap = StrokeCap.Round))
        }
        Box(Modifier.size(StepSize - 12.dp).background(back, CircleShape), contentAlignment = Alignment.Center) {
            Text(number.toString(), color = ink, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** The way to the next step. A dot travels along it while something really moves on. */
@Composable
private fun Track(moving: Boolean, modifier: Modifier) {
    val rail = MaterialTheme.colorScheme.surfaceContainerHighest
    val dot = MaterialTheme.colorScheme.secondary
    val at = if (moving) rememberInfiniteTransition(label = "track").animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "dot") else null
    Canvas(modifier.width(10.dp)) {
        val middle = size.width / 2
        drawLine(rail, Offset(middle, 0f), Offset(middle, size.height), 2.dp.toPx(), StrokeCap.Round)
        at?.let { drawCircle(dot, 4.dp.toPx(), Offset(middle, size.height * it.value)) }
    }
}

private const val SHOWN_PICTURES = 3

/** The next quests to join, fanned out. A joined one leaves and the others move up. */
@Composable
private fun Pictures(quests: List<Quest>, onOpen: () -> Unit) {
    val spoken = tr("See the %s quests that wait", quests.size)
    Row(
        Modifier.padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val shown = quests.take(SHOWN_PICTURES)
        Box(Modifier.width(PictureSize + PictureStep * (shown.size - 1).coerceAtLeast(0)).height(PictureSize)) {
            shown.forEachIndexed { index, quest -> key(quest.id) { Picture(quest, index) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (quests.size > SHOWN_PICTURES) Text("+${quests.size - SHOWN_PICTURES}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val PictureSize = 60.dp
private val PictureStep = 44.dp

@Composable
private fun Picture(quest: Quest, index: Int) {
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { placed = true }
    val x by animateDpAsState(if (placed) PictureStep * index else PictureStep * (index - 1).coerceAtLeast(0), tween(Motion.Long, easing = Motion.EmphasizedDecel), label = "pictureX")
    val alpha by animateFloatAsState(if (placed) 1f else 0f, tween(Motion.Medium), label = "pictureAlpha")
    QuestPicture(
        quest.image,
        Modifier.offset(x = x).graphicsLayer { this.alpha = alpha }.size(PictureSize).border(3.dp, MaterialTheme.colorScheme.background, RoundedCornerShape(18.dp)).padding(3.dp).clip(RoundedCornerShape(15.dp))
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WaitingSheet(view: QuestView, onCancelAll: () -> Unit, onDismiss: () -> Unit) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = MaterialTheme.colorScheme.background,
    tonalElevation = 0.dp
) {
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        Row(Modifier.padding(start = 4.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Waiting to join"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(view.unjoined.size.toString(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f, fill = false)) { items(view.unjoined, key = { it.id }) { NextRow(it, view, Modifier.animateItem()) } }
        ActionButton(onCancelAll, Modifier.fillMaxWidth().padding(top = 14.dp)) { Text(tr("Cancel all"), fontWeight = FontWeight.Bold) }
    }
}
