package com.nonquest.app.ui.intro

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.nonquest.app.ui.theme.BrandBlue
import com.nonquest.app.ui.welcome.CatMark.drawCat
import com.nonquest.app.ui.welcome.CatPose
import kotlin.math.roundToInt

/** The official nonquest lockup from design/brand. The letters are open strokes, so they can be drawn like ink. */
internal object Wordmark {
    const val WIDTH = 2836f
    const val STROKE = 84f
    const val CAT_SCALE = 0.8f
    val Center = Offset(1418f, 380f)
    val CatCenter = Offset(864f + 526f * CAT_SCALE, -34f + 514f * CAT_SCALE)

    /** [turn] counts outward from the cat, so letters appear on both sides at once. */
    class Letter(x: Float, y: Float, val turn: Int, data: String) {
        // A measure sees only one contour, and the crossbar of the t is a second one.
        private val contours = data.split(" M ").mapIndexed { index, part ->
            PathMeasure().apply {
                setPath(PathParser().parsePathString(if (index == 0) part else "M $part").toPath().apply { translate(Offset(x, y)) }, false)
            }
        }
        private val length = contours.sumOf { it.length.toDouble() }.toFloat()
        private val drawn = Path()

        fun drawnTo(progress: Float): Path = drawn.apply {
            reset()
            var left = length * progress.coerceIn(0f, 1f)
            contours.forEach { contour ->
                if (left > 0f) contour.getSegment(0f, minOf(left, contour.length), this, true)
                left -= contour.length
            }
        }
    }

    val letters = listOf(
        Letter(72f, 586f, 2, "M 0 0 V -155 A 95 95 0 0 1 190 -155 V 0"),
        Letter(382f, 586f, 1, "M 0 -125 A 125 125 0 1 1 250 -125 A 125 125 0 1 1 0 -125 Z"),
        Letter(752f, 586f, 0, "M 0 0 V -155 A 95 95 0 0 1 190 -155 V 0"),
        Letter(1628f, 586f, 0, "M 0 -250 V -95 A 95 95 0 0 0 190 -95 V -250"),
        Letter(1938f, 586f, 1, "M 4 -125 H 250 A 125 125 0 1 0 213 -37"),
        Letter(2308f, 586f, 2, "M 185 -205 C 170 -235 140 -250 97 -250 C 45 -250 8 -225 8 -187 C 8 -140 55 -133 97 -125 C 145 -116 190 -105 190 -62 C 190 -22 150 0 97 0 C 48 0 15 -18 0 -50"),
        Letter(2618f, 586f, 3, "M 60 -350 V -75 C 60 -22 88 0 132 0 H 146 M 0 -250 H 146"),
    )

    fun DrawScope.drawLetters(center: Offset, scale: Float, color: Color, progress: (turn: Int) -> Float = { 1f }) {
        withTransform({
            translate(center.x, center.y)
            scale(scale, scale, Offset.Zero)
            translate(-Center.x, -Center.y)
        }) {
            val stroke = Stroke(STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)
            letters.forEach { letter ->
                val drawn = progress(letter.turn)
                if (drawn > 0.01f) drawPath(letter.drawnTo(drawn), color, style = stroke)
            }
        }
    }

    fun catPlace(center: Offset, scale: Float): Offset = center + (CatCenter - Center) * scale
}

/**
 * The nonquest name as it looks at the end of the launch intro. Drawn once into a picture, the way Compose keeps its icons,
 * because paths drawn straight on the screen were seen to vanish while everything else stayed.
 */
@Composable
fun NonquestWordmark(width: Dp, modifier: Modifier = Modifier) {
    val pose = remember { CatPose(entered = true) }
    val letters = MaterialTheme.colorScheme.onBackground
    val cat = MaterialTheme.colorScheme.wordmarkCat
    Spacer(
        modifier.size(width, width * (680f / Wordmark.WIDTH)).semantics { contentDescription = "nonquest" }.drawWithCache {
            val picture = ImageBitmap(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
            CanvasDrawScope().draw(this, layoutDirection, Canvas(picture), size) {
                val scale = size.width / Wordmark.WIDTH
                with(Wordmark) { drawLetters(center, scale, letters) }
                drawCat(pose, Wordmark.catPlace(center, scale), Wordmark.CAT_SCALE * scale, cat)
            }
            onDrawBehind { drawImage(picture) }
        }
    )
}

/** The official lockup uses the lighter blue on dark backgrounds. */
val ColorScheme.wordmarkCat: Color get() = if (background.luminance() > 0.5f) BrandBlue else Color(0xFF6F76FF)
