package com.nonquest.app.ui.welcome

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.nonquest.app.R
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.WideButton
import com.nonquest.app.ui.theme.BrandBlue
import com.nonquest.app.ui.theme.BrandInk
import com.nonquest.app.ui.theme.PuddleWipe
import com.nonquest.app.ui.welcome.CatMark.drawCat
import kotlinx.coroutines.launch

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) =
    Font(R.font.nunito_sans, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

private val Nunito = FontFamily(nunito(600), nunito(700), nunito(800))
private val Muted = Color(0xFFABAFC0)

internal fun nunitoStyle(size: Int, weight: Int, line: Int) =
    TextStyle(fontFamily = Nunito, fontSize = size.sp, fontWeight = FontWeight(weight), lineHeight = line.sp)

internal const val MARK_DP = 312f
private const val MARK_UNIT = MARK_DP * 1.2f / 1024f
internal const val SPLASH_UNIT = 288f * 0.078f / 108f
internal const val HOP_DP = 46f

@Composable
fun WelcomeScreen(ready: Boolean, onAccept: () -> Unit) {
    val motion = remember { ValueAnimator.areAnimatorsEnabled() }
    var entered by rememberSaveable { mutableStateOf(!motion) }
    val pose = remember { CatPose(entered) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var slot by remember { mutableStateOf(Rect.Zero) }
    var sheetTop by remember { mutableStateOf(0f) }
    var leaving by remember { mutableStateOf(false) }

    LaunchedEffect(ready, leaving) {
        if (!ready || leaving) return@LaunchedEffect
        if (!entered) {
            pose.enter()
            entered = true
        }
        if (motion) pose.idle()
    }

    fun accept() {
        if (leaving) return
        leaving = true
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            if (motion) pose.leave()
            onAccept()
        }
    }

    val nextScreen = MaterialTheme.colorScheme.background
    var screen by remember { mutableStateOf(Size.Zero) }
    val wipe = remember(screen, nextScreen) { PuddleWipe(screen, light = nextScreen.luminance() > 0.5f) }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { screen = it.toSize() }
            .background(BrandBlue)
            .pointerInput(motion) {
                if (!motion) return@pointerInput
                awaitEachGesture {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val touch = event.changes.first()
                        if (entered && !leaving) pose.follow(scope, if (touch.pressed) gazeTowards(touch.position, slot) else null)
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState(), reverseScrolling = true),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(MARK_DP.dp)
                            .onGloballyPositioned { slot = Rect(it.positionInRoot(), it.size.toSize()) }
                            .semantics { contentDescription = "nonquest" }
                            .pointerInput(motion) {
                                detectTapGestures {
                                    if (motion && entered && !leaving) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        scope.launch { pose.pet() }
                                    }
                                }
                            }
                    )
                }
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
                    val headline = nunitoStyle(38, 800, 42).copy(letterSpacing = (-0.015).em)
                    // The font reserves 52sp for a single line, and each line needs its own Text to move on its own.
                    val tighten = with(LocalDensity.current) { (-10).sp.toDp() }
                    Column(verticalArrangement = Arrangement.spacedBy(tighten)) {
                        Text(tr("Discord quests,"), color = Color.White, style = headline, modifier = Modifier.rise { pose.copy[0].value })
                        Text(tr("on your phone"), color = Color.White, style = headline, modifier = Modifier.rise { pose.copy[1].value })
                    }
                    Text(
                        tr("Pick quests, start the queue, and put your phone down."),
                        color = Color.White,
                        style = nunitoStyle(17, 700, 23),
                        modifier = Modifier.padding(top = 14.dp).rise { pose.copy[2].value }
                    )
                }
            }
            ConsentSheet(
                onAccept = ::accept,
                modifier = Modifier
                    .onGloballyPositioned { sheetTop = it.boundsInRoot().top }
                    .graphicsLayer { translationY = (1f - pose.sheet.value) * size.height }
            )
        }
        Canvas(Modifier.fillMaxSize()) {
            if (slot.isEmpty) return@Canvas
            if (pose.arrive.value < 0.99f) drawMark(pose, slot) else clipRect(bottom = sheetTop) { drawMark(pose, slot) }
            if (leaving) drawPath(wipe.newArea(pose.water.value), nextScreen)
        }
    }
}

private fun gazeTowards(touch: Offset, slot: Rect): Offset {
    val reach = slot.width.coerceAtLeast(1f)
    val delta = (touch - slot.center) / reach
    return Offset(delta.x.coerceIn(-1f, 1f), delta.y.coerceIn(-1f, 1f))
}

internal fun DrawScope.drawMark(pose: CatPose, slot: Rect) {
    val arrive = pose.arrive.value
    val home = center + (slot.center - center) * arrive - Offset(0f, pose.hop.value * HOP_DP.dp.toPx())
    val unit = (SPLASH_UNIT + (MARK_UNIT - SPLASH_UNIT) * arrive) * density
    drawCat(pose, home, unit)
}

private fun Modifier.rise(progress: () -> Float): Modifier = graphicsLayer {
    val value = progress()
    alpha = value.coerceIn(0f, 1f)
    translationY = (1f - value) * 28.dp.toPx()
}

@Composable
private fun ConsentSheet(onAccept: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .background(BrandInk, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            tr("A few quick choices first. You sign in to Discord later, when you are ready."),
            color = Muted,
            style = nunitoStyle(14, 600, 19)
        )
        WideButton(tr("Get started"), onClick = onAccept)
        Text(
            tr("Free and open source"),
            color = Muted,
            style = nunitoStyle(13, 600, 18),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
