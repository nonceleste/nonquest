package com.nonquest.app.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nonquest.app.i18n.tr
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class SpotlightShape {
    ROUNDED_RECT,
    CIRCLE,
    PILL
}

enum class SpotlightDemo {
    NONE,
    TAP,
    SWIPE_LEFT,
    SWIPE_HORIZONTAL
}

data class SpotlightStep(
    val title: String,
    val description: String,
    val targetRect: Rect? = null,
    val targetRectProvider: (() -> Rect?)? = null,
    val onEnter: (() -> Unit)? = null,
    val onTargetTap: (() -> Unit)? = null,
    val onCleanup: (() -> Unit)? = null,
    val shape: SpotlightShape = SpotlightShape.ROUNDED_RECT,
    val demo: SpotlightDemo = SpotlightDemo.NONE,
    val cornerRadiusDp: Float = 14f
)

@Composable
fun SpotlightGuideOverlay(
    steps: List<SpotlightStep>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (steps.isEmpty()) return
    var index by remember(steps) { mutableIntStateOf(0) }
    val safeIndex = index.coerceIn(0, steps.lastIndex)
    val step = steps[safeIndex]
    val accent = MaterialTheme.colorScheme.secondary

    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var cleaned by remember { mutableStateOf(false) }
    var overlayOrigin by remember { mutableStateOf(Offset.Zero) }
    var overlayHeight by remember { mutableFloatStateOf(0f) }
    var overlayWidth by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { visible = true }
    val reveal by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(Motion.Medium, easing = Motion.Emphasized),
        label = "guideReveal"
    )

    fun runCleanup() {
        if (cleaned) return
        cleaned = true
        steps.forEach { it.onCleanup?.invoke() }
    }

    fun dismiss(runAfter: (() -> Unit)? = null) {
        if (closing) return
        closing = true
        runCleanup()
        scope.launch {
            visible = false
            delay(Motion.Medium.toLong())
            onDismiss()
            runAfter?.invoke()
        }
    }

    LaunchedEffect(safeIndex, steps) {
        step.onEnter?.invoke()
    }

    DisposableEffect(steps) {
        onDispose { runCleanup() }
    }

    BackHandler { dismiss() }

    val resolvedTarget = step.targetRectProvider?.invoke() ?: step.targetRect
    val localRect = resolvedTarget?.let { r ->
        val translated = r.translate(-overlayOrigin.x, -overlayOrigin.y)
        if (translated.width > 1f && translated.height > 1f) translated else null
    }
    val hasValidTarget = localRect != null && overlayWidth > 0f && overlayHeight > 0f &&
        localRect.right > 0f && localRect.left < overlayWidth &&
        localRect.bottom > 0f && localRect.top < overlayHeight

    val animLeft = remember { Animatable(localRect?.left ?: 0f) }
    val animTop = remember { Animatable(localRect?.top ?: 0f) }
    val animRight = remember { Animatable(localRect?.right ?: 0f) }
    val animBottom = remember { Animatable(localRect?.bottom ?: 0f) }
    var hadPrevTarget by remember { mutableStateOf(false) }

    LaunchedEffect(localRect, hasValidTarget) {
        if (!hasValidTarget) {
            hadPrevTarget = false
            return@LaunchedEffect
        }
        val target = localRect
        if (!hadPrevTarget) {
            animLeft.snapTo(target.left)
            animTop.snapTo(target.top)
            animRight.snapTo(target.right)
            animBottom.snapTo(target.bottom)
            hadPrevTarget = true
        } else {
            val spec = tween<Float>(Motion.Long, easing = Motion.Emphasized)
            launch { animLeft.animateTo(target.left, spec) }
            launch { animTop.animateTo(target.top, spec) }
            launch { animRight.animateTo(target.right, spec) }
            launch { animBottom.animateTo(target.bottom, spec) }
        }
    }
    val cutout = Rect(animLeft.value, animTop.value, animRight.value, animBottom.value)
    val cutoutAlpha by animateFloatAsState(
        targetValue = if (hasValidTarget) 1f else 0f,
        animationSpec = tween(Motion.Medium),
        label = "guideCutoutAlpha"
    )
    val infTransition = rememberInfiniteTransition(label = "guidePulse")
    val pulse by infTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = Motion.Emphasized), RepeatMode.Reverse),
        label = "guidePulseAlpha"
    )
    val demoProgress by infTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1500, easing = Motion.Emphasized), RepeatMode.Restart),
        label = "guideDemoProgress"
    )

    val placeAtTop = if (hasValidTarget && overlayHeight > 0f) {
        val spaceAbove = localRect.top.coerceAtLeast(0f)
        val spaceBelow = (overlayHeight - localRect.bottom).coerceAtLeast(0f)
        spaceAbove > spaceBelow
    } else {
        false
    }
    val cardBias by animateFloatAsState(
        targetValue = if (placeAtTop) -1f else 1f,
        animationSpec = tween(Motion.Long, easing = Motion.Emphasized),
        label = "guideCardBias"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                overlayOrigin = coords.positionInRoot()
                overlayWidth = coords.size.width.toFloat()
                overlayHeight = coords.size.height.toFloat()
            }
            .pointerInput(safeIndex, steps) {
                detectTapGestures { }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val scrim = Color(0xBA000000).copy(alpha = 0.73f * reveal)
            val full = Path().apply { addRect(Rect(Offset.Zero, size)) }
            if (cutoutAlpha > 0.01f && cutout.width > 1f && cutout.height > 1f) {
                val (padded, radius) = when (step.shape) {
                    SpotlightShape.CIRCLE -> {
                        val side = maxOf(cutout.width, cutout.height) + 8.dp.toPx()
                        val cx = cutout.center.x
                        val cy = cutout.center.y
                        val rect = Rect(
                            left = (cx - side / 2f).coerceAtLeast(0f),
                            top = (cy - side / 2f).coerceAtLeast(0f),
                            right = (cx + side / 2f).coerceAtMost(size.width),
                            bottom = (cy + side / 2f).coerceAtMost(size.height)
                        )
                        rect to (minOf(rect.width, rect.height) / 2f)
                    }
                    SpotlightShape.PILL -> {
                        val pad = 6.dp.toPx()
                        val rect = Rect(
                            left = (cutout.left - pad).coerceAtLeast(0f),
                            top = (cutout.top - pad).coerceAtLeast(0f),
                            right = (cutout.right + pad).coerceAtMost(size.width),
                            bottom = (cutout.bottom + pad).coerceAtMost(size.height)
                        )
                        rect to (minOf(rect.width, rect.height) / 2f)
                    }
                    SpotlightShape.ROUNDED_RECT -> {
                        val pad = 5.dp.toPx()
                        val rect = Rect(
                            left = (cutout.left - pad).coerceAtLeast(0f),
                            top = (cutout.top - pad).coerceAtLeast(0f),
                            right = (cutout.right + pad).coerceAtMost(size.width),
                            bottom = (cutout.bottom + pad).coerceAtMost(size.height)
                        )
                        rect to minOf(step.cornerRadiusDp.dp.toPx(), minOf(rect.width, rect.height) / 2f)
                    }
                }
                if (padded.width > 1f && padded.height > 1f) {
                    val hole = Path().apply { addRoundRect(RoundRect(padded, CornerRadius(radius, radius))) }
                    drawPath(Path.combine(PathOperation.Difference, full, hole), scrim)
                    drawRoundRect(
                        color = accent.copy(alpha = cutoutAlpha * reveal * pulse),
                        topLeft = Offset(padded.left, padded.top),
                        size = Size(padded.width, padded.height),
                        cornerRadius = CornerRadius(radius, radius),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    when (step.demo) {
                        SpotlightDemo.TAP -> Unit
                        SpotlightDemo.SWIPE_LEFT -> {
                            val span = (padded.width * 0.52f).coerceIn(48.dp.toPx(), 140.dp.toPx())
                            val startX = padded.center.x + span / 2f
                            val endX = padded.center.x - span / 2f
                            val cy = padded.center.y
                            val move = (demoProgress / 0.72f).coerceIn(0f, 1f)
                            val dotX = startX + (endX - startX) * move
                            val alpha = if (demoProgress > 0.78f) ((1f - demoProgress) / 0.22f) else 1f
                            val a = alpha.coerceIn(0f, 1f) * cutoutAlpha * reveal
                            drawLine(
                                color = accent.copy(alpha = a * 0.55f),
                                start = Offset(startX, cy),
                                end = Offset(dotX, cy),
                                strokeWidth = 6.dp.toPx(),
                                cap = androidx.compose.ui.graphics.StrokeCap.Round
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = a * 0.95f),
                                radius = 7.dp.toPx(),
                                center = Offset(dotX, cy)
                            )
                        }
                        SpotlightDemo.SWIPE_HORIZONTAL -> {
                            val span = (padded.width * 0.44f).coerceIn(40.dp.toPx(), 120.dp.toPx())
                            val wave = kotlin.math.sin(demoProgress * 2f * kotlin.math.PI).toFloat()
                            val dotX = padded.center.x + wave * (span / 2f)
                            val cy = padded.center.y
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f * cutoutAlpha * reveal),
                                radius = 7.dp.toPx(),
                                center = Offset(dotX, cy)
                            )
                        }
                        SpotlightDemo.NONE -> Unit
                    }
                } else {
                    drawPath(full, scrim)
                }
            } else {
                drawPath(full, scrim)
            }
        }

        Surface(
            modifier = Modifier
                .align(BiasAlignment(0f, cardBias))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    alpha = reveal
                    translationY = (1f - reveal) * 40f * (if (placeAtTop) -1f else 1f)
                },
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnimatedContent(
                    targetState = safeIndex,
                    transitionSpec = {
                        val forward = targetState > initialState
                        val direction = if (forward) 1 else -1
                        (slideInHorizontally(tween(Motion.Medium, easing = Motion.Emphasized)) { direction * it / 5 } +
                            fadeIn(tween(Motion.Medium, delayMillis = 60))) togetherWith
                            (slideOutHorizontally(tween(Motion.Medium, easing = Motion.Emphasized)) { -direction * it / 5 } +
                                fadeOut(tween(Motion.Short))) using SizeTransform(clip = false)
                    },
                    label = "guideStep"
                ) { stepIndex ->
                    val shown = steps[stepIndex.coerceIn(0, steps.lastIndex)]
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = shown.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${stepIndex + 1}/${steps.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }

                        Text(
                            text = shown.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { if (!closing) dismiss() }, enabled = !closing, colors = ButtonDefaults.textButtonColors(contentColor = accent)) {
                        Text(tr("Close"))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (safeIndex > 0) {
                            TextButton(onClick = { if (!closing) index = safeIndex - 1 }, enabled = !closing, colors = ButtonDefaults.textButtonColors(contentColor = accent)) {
                                Text(tr("Back"))
                            }
                        }
                        ActionButton({ if (safeIndex < steps.lastIndex) index = safeIndex + 1 else dismiss() }, primary = true, enabled = !closing) {
                            Text(if (safeIndex < steps.lastIndex) tr("Next") else tr("Done"))
                        }
                    }
                }
            }
        }
    }
}
