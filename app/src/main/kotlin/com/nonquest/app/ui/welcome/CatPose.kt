package com.nonquest.app.ui.welcome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.ui.geometry.Offset
import com.nonquest.app.ui.theme.PuddleSpec
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

@Stable
internal class CatPose(entered: Boolean) {
    /** 0 is the system splash position, 1 is the place in the layout. */
    val arrive = Animatable(if (entered) 1f else 0f)
    val stretch = Animatable(1f)
    val tilt = Animatable(0f)
    val hop = Animatable(0f)
    val eyes = Animatable(1f)
    val look = Animatable(Offset.Zero, Offset.VectorConverter)
    val copy = List(3) { Animatable(if (entered) 1f else 0f) }
    val sheet = Animatable(if (entered) 1f else 0f)

    /** How far the next screen has washed over this one. */
    val water = Animatable(0f)

    private var gaze: Job? = null

    suspend fun enter() = coroutineScope {
        launch { eyes.animateTo(0f, tween(110)) }
        stretch.animateTo(0.84f, tween(170, easing = FastOutSlowInEasing))
        launch {
            stretch.animateTo(1.14f, tween(130))
            stretch.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 260f))
        }
        launch { arrive.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 170f)) }
        launch {
            delay(430)
            eyes.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
        }
        copy.forEachIndexed { index, line ->
            launch {
                delay(260L + index * 95L)
                line.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 210f))
            }
        }
        launch {
            delay(420)
            sheet.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 190f))
        }
        launch {
            delay(1050)
            lookAt(Offset(0f, 1f))
            delay(650)
            lookAt(Offset.Zero)
        }
    }

    suspend fun crouch() = coroutineScope {
        launch { eyes.animateTo(0f, tween(110)) }
        stretch.animateTo(0.82f, tween(170, easing = FastOutSlowInEasing))
    }

    suspend fun spring() = coroutineScope {
        launch {
            stretch.animateTo(1.16f, tween(130))
            stretch.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 280f))
        }
        launch {
            hop.animateTo(1f, tween(190, easing = LinearOutSlowInEasing))
            hop.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 420f))
        }
        launch {
            delay(200)
            openEyes()
        }
    }

    suspend fun openEyes() {
        eyes.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f))
    }

    suspend fun idle() = coroutineScope {
        launch {
            while (true) {
                stretch.animateTo(1.014f, tween(1700, easing = FastOutSlowInEasing))
                stretch.animateTo(1f, tween(1700, easing = FastOutSlowInEasing))
            }
        }
        launch {
            while (true) {
                delay(Random.nextLong(2200, 4600))
                yielding {
                    blink()
                    if (Random.nextInt(4) == 0) blink()
                }
            }
        }
        launch {
            while (true) {
                delay(Random.nextLong(3200, 6000))
                if (gaze?.isActive == true) continue
                val side = if (Random.nextBoolean()) 1f else -1f
                yielding {
                    lookAt(Offset(side, -0.3f))
                    delay(900)
                    if (gaze?.isActive != true) lookAt(Offset.Zero)
                }
            }
        }
    }

    fun follow(scope: CoroutineScope, target: Offset?) {
        gaze?.cancel()
        gaze = scope.launch {
            if (target == null) delay(700)
            lookAt(target ?: Offset.Zero)
        }
    }

    suspend fun pet() = coroutineScope {
        launch { blink() }
        launch {
            tilt.animateTo(if (Random.nextBoolean()) 7f else -7f, tween(110))
            tilt.animateTo(0f, spring(dampingRatio = 0.3f, stiffness = 320f))
        }
    }

    suspend fun leave() = coroutineScope {
        launch { eyes.animateTo(0f, tween(140)) }
        delay(60)
        water.animateTo(1f, PuddleSpec)
    }

    /** A touch takes over a running animation by cancelling it. The idle loop must outlive that. */
    private suspend fun yielding(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
        }
    }

    suspend fun lookAt(target: Offset) {
        look.animateTo(target, spring(dampingRatio = 0.75f, stiffness = 260f))
    }

    suspend fun blink() {
        eyes.animateTo(0f, tween(75))
        eyes.animateTo(1f, tween(130))
    }
}
