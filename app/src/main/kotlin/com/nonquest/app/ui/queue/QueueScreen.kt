package com.nonquest.app.ui.queue

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nonquest.app.i18n.tr
import com.nonquest.app.ui.common.GuideTarget
import com.nonquest.app.ui.common.GuideTour
import com.nonquest.app.ui.common.OrbBalance
import com.nonquest.app.ui.common.CountTabs
import com.nonquest.app.ui.common.TabScaffold
import com.nonquest.app.ui.common.guideTarget
import com.nonquest.app.ui.quests.QuestView

@Composable
fun QueueScreen(view: QuestView, onOpenQuests: () -> Unit) {
    TabScaffold(
        title = tr("Queue"),
        tour = { GuideTour("queue", listOf(step(GuideTarget.QUEUE, tr("Queue"), tr("The quest that runs now and the ones after it show here.")))) },
        actions = { if (view.state.orbs >= 0) OrbBalance(view.state.orbs) }
    ) {
        var waiting by remember(view.joinsFirst) { mutableStateOf(view.joinsFirst) }
        val split = view.unjoined.isNotEmpty()
        Column(Modifier.guideTarget(GuideTarget.QUEUE)) {
            if (split) CountTabs(listOf(tr("Running") to view.runnable, tr("Waiting to join") to view.unjoined.size), if (waiting) 1 else 0) { waiting = it == 1 }
            Crossfade(split && waiting, Modifier.weight(1f), label = "queuePart") { if (it) JoinSteps(view) else ProgressContent(view, onOpenQuests) }
        }
    }
}
