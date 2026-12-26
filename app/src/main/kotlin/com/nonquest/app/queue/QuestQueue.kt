package com.nonquest.app.queue

import com.nonquest.app.discord.PageMessage
import com.nonquest.app.discord.SessionPhase
import com.nonquest.app.discord.SessionState
import com.nonquest.app.i18n.tr
import com.nonquest.app.quests.HEARTBEAT_TASKS
import com.nonquest.app.quests.Quest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

interface QuestApi {
    val state: StateFlow<SessionState>
    suspend fun enroll(id: String): PageMessage.Reply
    suspend fun watch(id: String, timestamp: Int): PageMessage.Reply
    suspend fun beat(id: String, terminal: Boolean): PageMessage.Reply
    suspend fun reload()
}

/** Joins every quest first, then runs one at a time in real time. Only videos can run faster, by the speed the user picked. */
class QuestQueue(
    private val api: QuestApi,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val save: (QueueState) -> Unit,
    private val videoSpeed: () -> Int = { 1 },
    private val sleep: suspend (Long) -> Unit = ::delay
) {
    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state.asStateFlow()

    private var job: Job? = null

    fun restore(saved: QueueState) {
        job?.cancel()
        set(saved.restored())
    }

    fun bindUser(userId: String) {
        if (userId.isBlank() || !_state.value.isOpen) return
        if (_state.value.userId.isNotBlank() && _state.value.userId != userId) stop()
        else if (_state.value.userId.isBlank()) set(_state.value.copy(userId = userId))
    }

    fun start(ids: List<String>) {
        val runnable = ids.filter { id -> quest(id)?.canRun == true }
        if (runnable.isEmpty()) return
        val open = _state.value
        if (open.isOpen) {
            // A paused queue keeps why it waits, and still goes on by itself after the join limit.
            set(open.add(runnable).copy(notice = open.notice, resumeAt = open.resumeAt))
            if (open.phase == QueuePhase.RUNNING && job?.isActive != true) launchLoop()
            // The join limit does not hold back a quest that is joined already.
            if (open.resumeAt > 0 && runnable.any { quest(it)?.enrolled == true }) resume()
        } else {
            set(QueueState(userId = api.state.value.userId).add(runnable).copy(phase = QueuePhase.RUNNING))
            launchLoop()
        }
    }

    fun resume() {
        if (_state.value.phase != QueuePhase.PAUSED) return
        // After a restart only the saved queue still knows the limit.
        if (_state.value.resumeAt > clock()) enrollLimit(_state.value.resumeAt)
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
        val id = _state.value.running?.id
            ?: _state.value.inOrder(api.state.value.quests).firstOrNull()?.id
            ?: _state.value.waiting.firstOrNull()?.id
            ?: return
        if (id != _state.value.running?.id) return drop(setOf(id))
        val wasRunning = _state.value.phase == QueuePhase.RUNNING
        job?.cancel()
        set(_state.value.copy(items = _state.value.items.filter { it.id != id }).let { left ->
            if (left.waiting.isEmpty()) left.copy(phase = QueuePhase.IDLE, resumeAt = 0) else left
        })
        if (wasRunning && _state.value.isOpen) launchLoop()
    }

    fun remove(id: String) {
        if (id == _state.value.running?.id) return skip()
        drop(setOf(id))
    }

    /** Lets go of every quest Discord has not accepted yet. The joined ones go on. */
    fun cancelJoining() = drop(_state.value.unjoined(api.state.value.quests).map { it.id }.toSet())

    private fun drop(ids: Set<String>) {
        val wasRunning = _state.value.phase == QueuePhase.RUNNING
        val interrupts = _state.value.joining?.id in ids
        if (interrupts) job?.cancel()
        val left = _state.value.copy(items = _state.value.items.filter { it.id !in ids })
        set(when {
            left.running == null && left.waiting.isEmpty() -> left.copy(phase = QueuePhase.IDLE, notice = null, resumeAt = 0)
            left.resumeAt > 0 && left.waiting.all { quest(it.id)?.enrolled == true } -> left.copy(notice = null, resumeAt = 0)
            else -> left
        })
        if (interrupts && wasRunning && _state.value.isOpen) launchLoop()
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
            joinAll()?.let { return hold(it) }
            val quest = _state.value.next(api.state.value.quests) ?: break
            mark(quest.id, ItemStatus.RUNNING)
            val problem = if (quest.task in HEARTBEAT_TASKS) beat(quest) else watch(quest)
            currentCoroutineContext().ensureActive()
            STOPS[problem]?.let { return hold(it) }
            mark(quest.id, if (problem == null) ItemStatus.DONE else ItemStatus.FAILED, problem)
            api.reload()
        }
        val limit = api.state.value.enrollBlockedUntil.takeIf { it > clock() } ?: 0
        set(
            if (_state.value.waiting.isEmpty()) _state.value.copy(phase = QueuePhase.IDLE, notice = null, resumeAt = 0)
            else _state.value.copy(phase = QueuePhase.PAUSED, notice = if (limit > 0) ENROLL_NOTICE else UNCONFIRMED_NOTICE, resumeAt = limit)
        )
    }

    /** Joins everything that waits before the next quest runs, until Discord's limit. Returns why the queue has to stop. */
    private suspend fun joinAll(): String? {
        val unseen = mutableSetOf<String>()
        while (true) {
            val quest = toJoin(unseen) ?: return null
            mark(quest.id, ItemStatus.JOINING)
            val problem = enroll(quest.id)
            STOPS[problem]?.let { return it }
            if (problem == UNSEEN) unseen += quest.id
            val waits = problem == null || problem == LIMITED || problem == UNSEEN
            mark(quest.id, if (waits) ItemStatus.WAITING else ItemStatus.FAILED, problem.takeIf { !waits })
            if (toJoin(unseen) != null) sleep(JOIN_GAP_MS)
        }
    }

    private fun toJoin(unseen: Set<String>): Quest? =
        if (api.state.value.enrollBlockedUntil > clock()) null else _state.value.unjoined(api.state.value.quests).firstOrNull { it.id !in unseen }

    private fun hold(notice: String) = set(_state.value.restored().copy(notice = notice))

    /** A phone loses its connection all the time, so a request without an answer is repeated. Null means it stayed away too long. */
    private suspend fun answered(request: suspend () -> PageMessage.Reply): PageMessage.Reply? {
        val giveUpAt = clock() + OFFLINE_MS
        while (true) {
            val reply = request()
            if (reply.status != 0) return reply
            if (clock() >= giveUpAt) return null
            sleep(OFFLINE_RETRY_MS)
        }
    }

    private fun dropFinished() {
        val gone = _state.value.waiting.filter { item -> quest(item.id)?.canRun != true }.map { it.id }
        if (gone.isNotEmpty()) set(_state.value.copy(items = _state.value.items.filter { it.id !in gone }))
    }

    private suspend fun enroll(id: String): String? {
        val reply = answered { api.enroll(id) } ?: return OFFLINE
        // Discord took it, so a list that comes late must neither fail the quest nor stop the others.
        if (reply.ok) return if (confirm(id) { it.enrolled } == null) null else UNSEEN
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
        var refused = false
        var errors = 0
        report(quest.id, at.toDouble())
        while (true) {
            val speed = if (refused) 1 else videoSpeed().coerceIn(1, MAX_VIDEO_SPEED)
            _state.value = _state.value.update(quest.id) { it.copy(speed = speed, slowed = refused) }
            val remaining = (target - at).coerceAtLeast(1)
            val waitSec = minOf(WATCH_STEP_SEC, (remaining + speed - 1) / speed)
            val step = minOf(remaining, waitSec * speed)
            sleep(waitSec * 1000L)
            val next = minOf(target, at + step)
            val reply = answered { api.watch(quest.id, next) } ?: return OFFLINE
            when {
                reply.completed -> return null
                reply.ok -> {
                    errors = 0
                    at = next
                    report(quest.id, maxOf(at.toDouble(), reply.value))
                    if (at >= target) return confirm(quest.id) { it.completed }
                }
                reply.status == 401 -> return SIGNED_OUT
                reply.captcha -> return CAPTCHA_FINISH_NOTICE
                reply.status == 403 -> return failure(reply)
                reply.status == 400 && speed > 1 -> {
                    refused = true
                    errors = 0
                }
                reply.status == 429 -> sleep(reply.retryAfter.coerceIn(5, 600) * 1000L)
                ++errors > MAX_WATCH_ERRORS -> return failure(reply)
                else -> sleep(RETRY_MS)
            }
        }
    }

    /** Discord times these itself, so only its answers move the progress. */
    private suspend fun beat(quest: Quest): String? {
        val owner = api.state.value.userId
        val target = quest.target.coerceAtMost(MAX_WATCH_SEC)
        var value = maxOf(quest.progress, _state.value.running?.value ?: 0.0)
        var errors = 0
        var stalled = 0
        var sessionOpen = false
        report(quest.id, value)
        try {
            while (true) {
                val reply = answered { api.beat(quest.id, false) } ?: return OFFLINE
                when {
                    reply.completed -> {
                        sessionOpen = false
                        return null
                    }
                    reply.ok -> {
                        sessionOpen = true
                        errors = 0
                        stalled = if (reply.value > value) 0 else stalled + 1
                        value = maxOf(value, reply.value)
                        report(quest.id, value)
                        if (value >= target) {
                            val closed = answered { api.beat(quest.id, true) } ?: return OFFLINE
                            sessionOpen = false
                            if (closed.status == 401) {
                                mark(quest.id, ItemStatus.FAILED, REFUSED_NOTICE)
                                return SIGNED_OUT
                            }
                            return confirm(quest.id) { it.completed }
                        }
                        if (stalled >= MAX_STALLED_BEATS) return NOT_COUNTED_NOTICE
                    }
                    reply.status == 401 -> {
                        sessionOpen = false
                        mark(quest.id, ItemStatus.FAILED, REFUSED_NOTICE)
                        return SIGNED_OUT
                    }
                    reply.captcha -> return CAPTCHA_FINISH_NOTICE
                    reply.status == 403 -> {
                        sessionOpen = false
                        return REFUSED_NOTICE
                    }
                    reply.status == 404 -> {
                        sessionOpen = false
                        return failure(reply)
                    }
                    reply.status == 429 -> {
                        sleep(reply.retryAfter.coerceIn(5, 600) * 1000L)
                        continue
                    }
                    ++errors > MAX_WATCH_ERRORS -> return failure(reply)
                }
                sleep(BEAT_MS)
            }
        } finally {
            if (sessionOpen && api.state.value.userId == owner) {
                withContext(NonCancellable) {
                    runCatching { withTimeoutOrNull(TERMINAL_CLOSE_MS) { api.beat(quest.id, true) } }
                }
            }
        }
    }

    private suspend fun confirm(id: String, reached: (Quest) -> Boolean): String? {
        repeat(3) {
            api.reload()
            if (quest(id)?.let(reached) == true) return null
            sleep(RETRY_MS)
        }
        if (api.state.value.problem != null) return OFFLINE
        return UNCONFIRMED_NOTICE
    }

    private fun failure(reply: PageMessage.Reply): String = reply.message.ifBlank { tr("Discord refused the request. Code %s.", reply.status) }

    companion object {
        const val SIGN_IN_NOTICE = "Sign in to Discord again to continue."
        private const val OFFLINE_NOTICE = "No answer from Discord. Check your connection."
        private const val OFFLINE = "offline"
        private const val SIGNED_OUT = "signed out"
        private val STOPS = mapOf(OFFLINE to OFFLINE_NOTICE, SIGNED_OUT to SIGN_IN_NOTICE)
        private const val OFFLINE_MS = 600_000L
        private const val OFFLINE_RETRY_MS = 10_000L
        private const val LIMITED = "limited"
        private const val UNSEEN = "unseen"
        private const val UNCONFIRMED_NOTICE = "Discord has not confirmed this quest yet. Refresh in a minute."
        private const val ENROLL_NOTICE = "You reached Discord\u2019s join limit. The queue continues when the wait is over."
        private const val JOIN_GAP_MS = 2000L
        private const val WATCH_STEP_SEC = 5
        private const val MAX_VIDEO_SPEED = 4
        private const val MAX_WATCH_SEC = 7200.0
        private const val MAX_WATCH_ERRORS = 3
        private const val RETRY_MS = 2000L
        private const val BEAT_MS = 20_000L
        private const val TERMINAL_CLOSE_MS = 5_000L
        private const val MAX_STALLED_BEATS = 9
        private const val REFUSED_NOTICE = "Discord refused this quest from your phone. Play it on a computer."
        private const val NOT_COUNTED_NOTICE = "Discord is not counting this quest from your phone."
        private const val CAPTCHA_FINISH_NOTICE = "Discord asks for a captcha. Finish this quest on Discord\u2019s page."
    }
}
