package com.nonquest.app.quests

import com.nonquest.app.accounts.Account
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface ActivityStep {
    data class Asking(val quest: Quest) : ActivityStep
    data class Running(val activity: String) : ActivityStep

    /** [left] is the permission that may still be there. */
    data class Ended(val result: AchievementResult, val left: OpenPermission?) : ActivityStep

    /** Known from an earlier start of the app. */
    data class Leftover(val left: OpenPermission) : ActivityStep
}

/**
 * One activity quest at a time, from the question to the result. It lives with the app, so a rebuilt screen neither stops a run nor loses its warning.
 * A permission counts as left behind until a run ends clean or the user says it is gone.
 */
class ActivityDesk(
    private val runner: AchievementRunner,
    private val memory: ActivityMemory,
    private val scope: CoroutineScope,
    private val account: () -> Account,
    private val onRunning: (Boolean) -> Unit
) {
    private val _step = MutableStateFlow<ActivityStep?>(memory.open.firstOrNull()?.let(ActivityStep::Leftover))
    val step: StateFlow<ActivityStep?> = _step.asStateFlow()

    fun ask(quest: Quest) {
        if (quest.runsActivity && quest.enrolled && _step.value == null) _step.value = ActivityStep.Asking(quest)
    }

    /** The user agreed to the question on the screen. */
    fun allow() {
        val quest = (_step.value as? ActivityStep.Asking)?.quest ?: return
        val permission = account().let { OpenPermission(it.id, it.title, quest.appId, quest.subtitle()) }
        val leftBefore = memory.open.any(permission::sameAs)
        memory.open = memory.open.filterNot(permission::sameAs) + permission
        _step.value = ActivityStep.Running(permission.activity)
        onRunning(true)
        scope.launch {
            val result = try {
                runner.run(quest.appId, quest.id, quest.target.toInt(), consented = true)
            } catch (stopped: CancellationException) {
                throw stopped
            } catch (_: Exception) {
                AchievementResult.Failed(BROKEN, cleanupWarning = BROKEN)
            } finally {
                onRunning(false)
            }
            // The runner keeps what it finds at the start, so its clean result says nothing about an older leftover.
            val left = leftBefore || result.mayLeavePermission
            if (!left) forget(permission)
            _step.value = ActivityStep.Ended(result, permission.takeIf { left })
        }
    }

    /** The user took the permission back on Discord. */
    fun removed(permission: OpenPermission) {
        forget(permission)
        close()
    }

    fun close() {
        if (_step.value !is ActivityStep.Running) _step.value = null
    }

    private fun forget(permission: OpenPermission) {
        memory.open = memory.open.filterNot(permission::sameAs)
    }

    private companion object {
        const val BROKEN = "The activity stopped unexpectedly."
    }
}

/** Without an answer Discord may still give the permission after the runner looked for it. */
private val UNANSWERED = setOf("Could not start activity authorization.", "Discord did not answer in time.")

private val AchievementResult.mayLeavePermission: Boolean
    get() = when (this) {
        is AchievementResult.Completed -> cleanupWarning != null
        is AchievementResult.Failed -> cleanupWarning != null || reason in UNANSWERED
    }
