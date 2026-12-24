package com.nonquest.app.ui.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

internal val PuddleSpec: AnimationSpec<Float> = tween(850, easing = CubicBezierEasing(0.45f, 0f, 0.4f, 1f))

/** Replaces one screen with another like water: light spreads from the center, dark closes in from every edge. */
internal class PuddleWipe(size: Size, private val light: Boolean, random: Random = Random.Default) {
    private val puddle = Puddle(size.width, size.height, random)
    private val screen = Rect(Offset.Zero, size)
    private val path = Path()

    private fun radius(progress: Float) = puddle.coverRadius * (if (light) progress else 1f - progress)

    fun newArea(progress: Float): Path = area(progress, outside = !light)
    fun oldArea(progress: Float): Path = area(progress, outside = light)

    fun reachedStatusBar(progress: Float): Boolean =
        if (light) radius(progress) >= puddle.topRadius else radius(progress) <= puddle.topRadius

    private fun area(progress: Float, outside: Boolean): Path = path.apply {
        reset()
        puddle.trace(this, radius(progress))
        fillType = PathFillType.EvenOdd
        if (outside) addRect(screen)
    }
}

/**
 * A circle bent by random waves. Each axis is only shifted by the other one, and gently enough that the
 * outline never crosses itself, so every radius gives one smooth shape inside the next larger one.
 */
internal class Puddle(private val width: Float, private val height: Float, random: Random) {

    private class Wave(random: Random, strength: Float, frequency: Float) {
        private val strength = strength * (0.7f + 0.3f * random.nextFloat())
        private val frequency = frequency * (0.85f + 0.3f * random.nextFloat())
        private val phase = random.nextFloat() * TAU
        fun at(value: Float): Float = strength * (sin(value * frequency + phase) - sin(phase))
    }

    private val unit = hypot(width, height) / 2f
    private val acrossX = listOf(Wave(random, 0.13f, 3.1f), Wave(random, 0.045f, 6.4f))
    private val acrossY = listOf(Wave(random, 0.13f, 2.8f), Wave(random, 0.045f, 5.9f))

    val topRadius: Float = radiusAt(width / 2f, 0f)
    val coverRadius: Float = (0..40).maxOf { step ->
        val x = width * step / 40f
        val y = height * step / 40f
        maxOf(radiusAt(x, 0f), radiusAt(x, height), radiusAt(0f, y), radiusAt(width, y))
    } * 1.03f

    fun point(angle: Float, radius: Float): Offset {
        val x = cos(angle) * radius
        val y = sin(angle) * radius
        return Offset(
            width / 2f + unit * (x + acrossX.sumOf { it.at(y).toDouble() }.toFloat()),
            height / 2f + unit * (y + acrossY.sumOf { it.at(x).toDouble() }.toFloat())
        )
    }

    fun trace(path: Path, radius: Float) {
        if (radius <= 0f) return
        for (step in 0 until OUTLINE_STEPS) {
            val at = point(TAU * step / OUTLINE_STEPS, radius)
            if (step == 0) path.moveTo(at.x, at.y) else path.lineTo(at.x, at.y)
        }
        path.close()
    }

    // Undoes the waves by repeated correction to find which outline passes through a screen point.
    private fun radiusAt(screenX: Float, screenY: Float): Float {
        val targetX = (screenX - width / 2f) / unit
        val targetY = (screenY - height / 2f) / unit
        var x = targetX
        var y = targetY
        repeat(40) {
            x = targetX - acrossX.sumOf { it.at(y).toDouble() }.toFloat()
            y = targetY - acrossY.sumOf { it.at(x).toDouble() }.toFloat()
        }
        return hypot(x, y)
    }

    private companion object {
        const val TAU = (2 * PI).toFloat()
        const val OUTLINE_STEPS = 240
    }
}
