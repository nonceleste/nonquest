package com.nonquest.app.ui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.nonquest.app.AppPrefs

enum class GuideTarget { ACCOUNT, QUEST, TOOLS, ADD, QUEUE, CHECK, UPDATE }

class GuideTour(val id: String, val steps: List<SpotlightStep>)

class GuideHost(private val prefs: AppPrefs) {
    val welcomed = prefs.welcomed
    private val bounds = mutableStateMapOf<GuideTarget, Rect>()
    var active by mutableStateOf<GuideTour?>(null)
        private set

    fun place(target: GuideTarget, rect: Rect) {
        bounds[target] = rect
    }

    fun step(target: GuideTarget, title: String, description: String, shape: SpotlightShape = SpotlightShape.ROUNDED_RECT, corner: Float = 14f) =
        SpotlightStep(
            title = title,
            description = description,
            targetRectProvider = { bounds[target] },
            shape = shape,
            demo = if (target == GuideTarget.QUEUE) SpotlightDemo.NONE else SpotlightDemo.TAP,
            cornerRadiusDp = corner
        )

    fun show(tour: GuideTour) {
        prefs.markGuideSeen(tour.id)
        active = tour
    }

    fun showOnce(tour: GuideTour) {
        if (active == null && prefs.welcomed.value && !prefs.isGuideSeen(tour.id)) show(tour)
    }

    fun skipAll() = listOf("quests", "profile", "quest_tools", "queue", "updates").forEach(prefs::markGuideSeen)

    fun close() {
        active = null
    }
}

val LocalGuide = staticCompositionLocalOf<GuideHost> { error("GuideHost is missing") }

fun Modifier.guideTarget(target: GuideTarget): Modifier = composed {
    val guide = LocalGuide.current
    onGloballyPositioned { guide.place(target, it.boundsInRoot()) }
}
