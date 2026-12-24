package com.nonquest.app.queue

import com.nonquest.app.discord.PageMessage
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.HEARTBEAT_TASKS
import com.nonquest.app.quests.Quest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

interface QuestApi {
    val state: StateFlow<SessionState>
    suspend fun enroll(id: String): PageMessage.Reply
    suspend fun watch(id: String, timestamp: Int): PageMessage.Reply
    suspend fun beat(id: String, terminal: Boolean): PageMessage.Reply
    suspend fun reload()
}

/** Runs one quest at a time in real time. Questku's logic, except that nothing is sent faster than Discord would count it. */
class QuestQueue(
    private val api: QuestApi,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val save: (QueueState) -> Unit
) {
    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state.asStateFlow()

    private var job: Job? = null

    fun restore(saved: QueueState) {
        job?.cancel()
        set(saved.restored())
    }

    fun start(ids: List<String>) {
        val runnable = ids.filter { id -> quest(id)?.canRun == true }
        if (runnable.isEmpty()) return
        // The new loop picks from the waiting quests, so the one that runs now goes back among them.
        val base = if (_state.value.isOpen) _state.value.restored() else QueueState()
        set(base.add(runnable).copy(phase = QueuePhase.RUNNING))
        launchLoop()
    }

    fun resume() {
        if (_state.value.phase != QueuePhase.PAUSED) return
        set(_state.value.copy(phase = QueuePhase.RUNNING, notice = null, resumeAt = 0))
        launchLoop()
    }

    fun pause(notice: String? = null) {
        // A queue that waits for the join limit must not go on after a sign out, maybe with another account.
        if (notice != null && _state.value.resumeAt > 0) set(_state.value.copy(notice = notice, resumeAt = 0))
        if (_state.value.phase != QueuePhase.RUNNING) return
        job?.cancel()
        set(_state.value.restored().copy(notice = notice))
    }

    fun skip() {
        val id = _state.value.running?.id ?: _state.value.waiting.firstOrNull()?.id ?: return
        val wasRunning = _state.value.phase == QueuePhase.RUNNING
        job?.cancel()
        set(_state.value.copy(items = _state.value.items.filter { it.id != id }).let { left ->
            if (left.waiting.isEmpty()) left.copy(phase = QueuePhase.IDLE, resumeAt = 0) else left
        })
        if (wasRunning && _state.value.isOpen) launchLoop()
    }

    fun remove(id: String) {
        if (id == _state.value.running?.id) return skip()
        val left = _state.value.copy(items = _state.value.items.filter { it.id != id })
        set(if (left.running == null && left.waiting.isEmpty()) left.copy(phase = QueuePhase.IDLE, resumeAt = 0) else left)
    }

    fun stop() {
        job?.cancel()
        set(QueueState())
    }

    private fun quest(id: String): Quest? = api.state.value.quests.find { it.id == id }

    private fun set(next: QueueState) {
        save(next)
        _state.value = next
    }

    private fun mark(id: String, status: ItemStatus, reason: String? = null) =
        set(_state.value.update(id) { it.copy(status = status, reason = reason) })

    private fun report(id: String, value: Double) {
        _state.value = _state.value.update(id) { it.copy(value = maxOf(it.value, value)) }
    }

    private fun launchLoop() {
        val previous = job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            runAll()
        }
    }

    private suspend fun runAll() {
        // Right after a start the list is still loading. Without it every quest would look finished.
        if (api.state.value.quests.isEmpty() && api.state.value.phase != SessionPhase.SIGNED_OUT) api.reload()
        while (true) {
            if (api.state.value.phase == SessionPhase.SIGNED_OUT) return hold(SIGN_IN_NOTICE)
            if (api.state.value.quests.isEmpty()) return hold(OFFLINE_NOTICE)
            dropFinished()
            val blocked = api.state.value.enrollBlockedUntil > clock()
            val quest = _state.value.next(api.state.value.quests, blocked) ?: break
            mark(quest.id, ItemStatus.RUNNING)
            if (!quest.enrolled) {
                val problem = enroll(quest.id)
                STOPS[problem]?.let { return hold(it) }
                if (problem == LIMITED) {
                    mark(quest.id, ItemStatus.WAITING)
                    continue
                }
                if (problem != null) {
                    mark(quest.id, ItemStatus.FAILED, problem)
                    continue
                }
            }
            val problem = if (quest.task in HEARTBEAT_TASKS) beat(quest) else watch(quest)
            STOPS[problem]?.let { return hold(it) }
            mark(quest.id, if (problem == null) ItemStatus.DONE else ItemStatus.FAILED, problem)
            api.reload()
        }
        val left = _state.value.waiting.isNotEmpty()
        set(_state.value.copy(phase = if (left) QueuePhase.PAUSED else QueuePhase.IDLE, notice = if (left) ENROLL_NOTICE else null, resumeAt = if (left) api.state.value.enrollBlockedUntil else 0))
    }

    private fun hold(notice: String) = set(_state.value.restored().copy(notice = notice))

    /** A phone loses its connection all the time, so a request without an answer is repeated. Null means it stayed away too long. */
    private suspend fun answered(request: suspend () -> PageMessage.Reply): PageMessage.Reply? {
        val giveUpAt = clock() + OFFLINE_MS
        while (true) {
            val reply = request()
            if (reply.status != 0) return reply
            if (clock() >= giveUpAt) return null
            delay(OFFLINE_RETRY_MS)
        }
    }

    private fun dropFinished() {
        val gone = _state.value.waiting.filter { item -> quest(item.id)?.canRun != true }.map { it.id }
        if (gone.isNotEmpty()) set(_state.value.copy(items = _state.value.items.filter { it.id !in gone }))
    }

    private suspend fun enroll(id: String): String? {
        val reply = answered { api.enroll(id) } ?: return OFFLINE
        if (reply.ok) {
            api.reload()
            return null
        }
        if (reply.status == 401) return SIGNED_OUT
        if (reply.status == 429) {
            blockEnrolling(reply.retryAfter.coerceAtLeast(60))
            return LIMITED
        }
        if (reply.captcha) return "Discord asks for a captcha. Join this quest on Discord\u2019s page."
        api.reload()
        return when {
            quest(id)?.enrolled == true -> null
            api.state.value.enrollBlockedUntil > clock() -> LIMITED
            else -> failure(reply)
        }
    }

    var enrollLimit: (Long) -> Unit = {}

    private fun blockEnrolling(seconds: Int) = enrollLimit(clock() + seconds * 1000L)

    private suspend fun watch(quest: Quest): String? {
        val target = quest.target.coerceAtMost(MAX_WATCH_SEC).toInt()
        val known = _state.value.running?.value ?: 0.0
        var at = maxOf(quest.progress, known).toInt().coerceIn(0, target)
        var errors = 0
        report(quest.id, at.toDouble())
        while (true) {
            val step = minOf(WATCH_STEP_SEC, target - at).coerceAtLeast(1)
            delay(step * 1000L)
            val next = minOf(target, at + step)
            val reply = answered { api.watch(quest.id, next) } ?: return OFFLINE
            when {
                reply.completed -> return null
                reply.ok -> {
                    errors = 0
                    at = next
                    report(quest.id, maxOf(at.toDouble(), reply.value))
                    if (at >= target) return confirm(quest.id)
                }
                reply.status == 401 -> return SIGNED_OUT
                reply.status == 429 -> delay(reply.retryAfter.coerceIn(5, 600) * 1000L)
                ++errors > MAX_WATCH_ERRORS -> return failure(reply)
                else -> delay(RETRY_MS)
            }
        }
    }

    /** Discord times these itself, so only its answers move the progress. */
    private suspend fun beat(quest: Quest): String? {
        val target = quest.target.coerceAtMost(MAX_WATCH_SEC)
        var value = maxOf(quest.progress, _state.value.running?.value ?: 0.0)
        var errors = 0
        var stalled = 0
        report(quest.id, value)
        while (true) {
            val reply = answered { api.beat(quest.id, false) } ?: return OFFLINE
            when {
                reply.completed -> return null
                reply.ok -> {
                    errors = 0
                    stalled = if (reply.value > value) 0 else stalled + 1
                    value = maxOf(value, reply.value)
                    report(quest.id, value)
                    if (value >= target) {
                        answered { api.beat(quest.id, true) } ?: return OFFLINE
                        return confirm(quest.id)
                    }
                    if (stalled >= MAX_STALLED_BEATS) return NOT_COUNTED_NOTICE
                }
                // Discord's client signs itself out on a 401. Marked as failed, or the next resume would send it again.
                reply.status == 401 -> {
                    mark(quest.id, ItemStatus.FAILED, REFUSED_NOTICE)
                    return SIGNED_OUT
                }
                reply.status == 403 -> return REFUSED_NOTICE
                reply.status == 404 -> return failure(reply)
                reply.status == 429 -> delay(reply.retryAfter.coerceIn(5, 600) * 1000L)
                ++errors > MAX_WATCH_ERRORS -> return failure(reply)
            }
            delay(BEAT_MS)
        }
    }

    private suspend fun confirm(id: String): String? {
        repeat(3) {
            api.reload()
            if (quest(id)?.completed == true) return null
            delay(RETRY_MS)
        }
        if (api.state.value.problem != null) return OFFLINE
        return "Discord has not confirmed this quest yet. Refresh in a minute."
    }

    private fun failure(reply: PageMessage.Reply): String = reply.message.ifBlank { tr("Discord refused the request. Code %s.", reply.status) }

    companion object {
        const val SIGN_IN_NOTICE = "Sign in to Discord again to go on."
        private const val OFFLINE_NOTICE = "No answer from Discord. Check your connection."
        private const val OFFLINE = "offline"
        private const val SIGNED_OUT = "signed out"
        private val STOPS = mapOf(OFFLINE to OFFLINE_NOTICE, SIGNED_OUT to SIGN_IN_NOTICE)
        private const val OFFLINE_MS = 600_000L
        private const val OFFLINE_RETRY_MS = 10_000L
        private const val LIMITED = "limited"
        private const val ENROLL_NOTICE = "Discord limits how many quests you can join. The queue goes on when the wait is over."
        private const val WATCH_STEP_SEC = 5
        private const val MAX_WATCH_SEC = 7200.0
        private const val MAX_WATCH_ERRORS = 3
        private const val RETRY_MS = 2000L
        private const val BEAT_MS = 20_000L
        private const val MAX_STALLED_BEATS = 9
        private const val REFUSED_NOTICE = "Discord refused this quest from your phone. Play it on a computer."
        private const val NOT_COUNTED_NOTICE = "Discord is not counting this quest from your phone."
    }
}
