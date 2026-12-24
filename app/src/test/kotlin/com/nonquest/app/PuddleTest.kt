package com.nonquest.app

import com.nonquest.app.ui.theme.Puddle
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.random.Random

class PuddleTest {
    @Test
    fun coversEveryCornerAndKeepsAWavyEdgeForAnyShape() {
        for (seed in 0 until 40) {
            val (width, height) = if (seed % 2 == 0) 1080f to 2280f else 2280f to 1080f
            val puddle = Puddle(width, height, Random(seed))
            val outline = (0 until 240).map { puddle.point((2 * PI * it / 240).toFloat(), puddle.coverRadius) }
            for (x in listOf(0f, width)) for (y in listOf(0f, height)) {
                val inside = outline.indices.count { index ->
                    val a = outline[index]
                    val b = outline[(index + 1) % outline.size]
                    (a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x
                } % 2 == 1
                assertTrue("corner $x,$y with seed $seed", inside)
            }
            val reach = (0 until 240).map {
                val at = puddle.point((2 * PI * it / 240).toFloat(), 0.4f)
                hypot(at.x - width / 2, at.y - height / 2)
            }
            assertTrue("edge is not a plain circle", reach.max() / reach.min() > 1.05f)
        }
    }
}
