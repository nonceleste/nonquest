package com.nonquest.app.ui.intro

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.nonquest.app.ui.common.Motion
import com.nonquest.app.ui.theme.BrandBlue
import com.nonquest.app.ui.theme.BrandInk
import com.nonquest.app.ui.welcome.CatMark.drawCat
import com.nonquest.app.ui.welcome.CatPose
import com.nonquest.app.ui.welcome.HOP_DP
import com.nonquest.app.ui.welcome.SPLASH_UNIT
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private class IntroMotion {
    val pose = CatPose(entered = false)
    val settle = Animatable(0f)
    val ink = List(4) { Animatable(0f) }
    val dock = Animatable(0f)

    suspend fun play() = coroutineScope {
        pose.crouch()
        launch { pose.spring() }
        launch { settle.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 210f)) }
        delay(230)
        ink.forEachIndexed { turn, stroke ->
            launch {
                delay(turn * 120L)
                stroke.animateTo(1f, tween(430, easing = FastOutSlowInEasing))
            }
        }
        delay(420)
        pose.lookAt(Offset(1f, 0f))
        delay(120)
        pose.lookAt(Offset.Zero)
        pose.blink()
        delay(180)
    }

    suspend fun dock() {
        dock.animateTo(1f, tween(620, easing = Motion.Emphasized))
    }
}

/**
 * Starts from the exact picture the system splash leaves behind. The cat becomes the Q while the letters are written,
 * then the whole name flies up and becomes the real header of the app, placed at [header].
 */
@Composable
fun LaunchIntro(ready: Boolean, header: Rect?, onFinished: () -> Unit) {
    val finish by rememberUpdatedState(onFinished)
    val motion = remember { IntroMotion() }
    val endLetters = MaterialTheme.colorScheme.onBackground
    val endBack = MaterialTheme.colorScheme.background
    val endCat = MaterialTheme.colorScheme.wordmarkCat

    LaunchedEffect(ready) {
        if (!ready) return@LaunchedEffect
        if (ValueAnimator.areAnimatorsEnabled()) {
            motion.play()
            motion.dock()
        }
        finish()
    }

    Canvas(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        val docked = motion.dock.value
        val big = minOf((size.width - 64.dp.toPx()) / Wordmark.WIDTH, 0.42f * density)
        val goal = header ?: Rect(Offset(size.width / 2, size.height * 0.3f), big * Wordmark.WIDTH / 2)
        val scale = lerp(big, goal.width / Wordmark.WIDTH, docked)
        val middle = center + (goal.center - center) * docked
        val fade = if (header == null) 1f - docked else 1f

        // The screen behind stays covered until the name has passed over it.
        drawRect(lerp(BrandBlue, endBack, (docked * 2f).coerceAtMost(1f)), alpha = ((1f - docked) * 4f).coerceIn(0f, 1f))
        with(Wordmark) { drawLetters(middle, scale, lerp(Color.White, endLetters, docked).copy(alpha = fade)) { motion.ink[it].value } }

        val settled = motion.settle.value
        val place = Wordmark.catPlace(middle, scale)
        val at = center + (place - center) * settled - Offset(0f, motion.pose.hop.value * HOP_DP.dp.toPx())
        val unit = lerp(SPLASH_UNIT * density, Wordmark.CAT_SCALE * scale, settled)
        if (fade > 0.02f) drawCat(motion.pose, at, unit, lerp(BrandInk, endCat, docked))
    }
}
