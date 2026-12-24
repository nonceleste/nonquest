package com.nonquest.app.ui.queue

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.OrbBalance
import com.nonquest.app.ui.common.TabScaffold
import com.nonquest.app.ui.common.guideTarget
import com.nonquest.app.ui.quests.QuestView

@Composable
fun QueueScreen(view: QuestView, onOpenQuests: () -> Unit) {
    TabScaffold(
        title = tr("Queue"),
        tour = { GuideTour("queue", listOf(step(GuideTarget.QUEUE, tr("Queue"), tr("The quest that runs now and the ones after it show here.")))) },
        actions = { if (view.state.orbs >= 0) OrbBalance(view.state.orbs) }
    ) { ProgressContent(view, onOpenQuests, Modifier.guideTarget(GuideTarget.QUEUE)) }
}
