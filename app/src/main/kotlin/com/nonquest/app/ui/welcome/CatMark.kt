package com.nonquest.app.ui.welcome

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.nonquest.app.ui.theme.BrandInk

/** The official mark from design/brand, split into parts so the eyes can move. Coordinates are the logo's own units. */
internal object CatMark {
    val Center = Offset(526f, 514f)

    private const val GROUND = 868f
    private val EyeSize = Size(92f, 148f)
    private val Eyes = listOf(Offset(434f, 506f), Offset(584f, 488f))
    private const val LOOK_X = 30f
    private const val LOOK_Y = 18f

    private val body = PathParser().parsePathString(
        "M 200 520 C 196 400 212 250 258 180 C 278 150 314 154 336 182 L 392 250 C 470 230 554 230 632 250 L 688 182 C " +
        "710 154 746 150 766 180 C 812 250 828 400 824 520 C 822 598 802 660 766 710 L 850 806 C 872 832 856 868 822 " +
        "868 L 712 868 C 690 868 672 860 658 844 L 628 810 C 592 822 553 828 512 828 C 320 828 204 700 200 520 Z"
    ).toPath()
    private val face = PathParser().parsePathString(
        "M 512 330 C 646 330 720 410 720 522 C 720 566 708 604 686 634 L 634 576 L 560 642 L 614 704 C 584 714 550 718 " +
        "512 718 C 378 718 304 634 304 522 C 304 410 378 330 512 330 Z"
    ).toPath()

    fun DrawScope.drawCat(pose: CatPose, center: Offset, unit: Float, color: Color = BrandInk) {
        val look = Offset(pose.look.value.x * LOOK_X, pose.look.value.y * LOOK_Y)
        withTransform({
            translate(center.x, center.y)
            scale(unit, unit, Offset.Zero)
            translate(-Center.x, -Center.y)
            rotate(pose.tilt.value, Offset(Center.x, GROUND))
            scale(2f - pose.stretch.value, pose.stretch.value, Offset(Center.x, GROUND))
        }) {
            drawPath(body, color)
            drawPath(face, Color.White)
            Eyes.forEach { eye ->
                val size = Size(EyeSize.width * (1.12f - 0.12f * pose.eyes.value), EyeSize.height * pose.eyes.value.coerceAtLeast(0.09f))
                val middle = eye + look
                drawOval(BrandInk, Offset(middle.x - size.width / 2, middle.y - size.height / 2), size)
            }
        }
    }
}
