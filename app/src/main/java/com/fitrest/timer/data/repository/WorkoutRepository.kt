package com.fitrest.timer.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.fitrest.timer.data.db.AppDatabase
import com.fitrest.timer.data.db.dao.PlanDao
import com.fitrest.timer.data.db.dao.RestRecordDao
import com.fitrest.timer.data.db.dao.WorkoutDao
import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.data.db.entity.WorkoutSetEntity
import com.fitrest.timer.data.prefs.WorkoutStateStore
import com.fitrest.timer.domain.PlanValidation
import com.fitrest.timer.domain.RestModePolicy
import com.fitrest.timer.domain.WorkoutSummaryCalculator
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.domain.model.PlanItemSnapshot
import com.fitrest.timer.domain.model.PlanSnapshot
import com.fitrest.timer.domain.model.RestEndReason
import com.fitrest.timer.domain.model.TimerPhase
import com.fitrest.timer.domain.model.WorkoutPhase
import com.fitrest.timer.domain.model.WorkoutRuntime
import com.fitrest.timer.domain.model.WorkoutSummary
import com.fitrest.timer.domain.model.toJson
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 训练执行的唯一状态机。
 *
 * 记录（session / session items / sets / rest records）在 Room；
 * 当前阶段、当前动作/组、暂离信息在 WorkoutStateStore，进程重建可恢复。
 * 组间休息复用第一阶段 TimerRepository（前台服务 + 精确闹钟 + WakeLock）。
 */
class WorkoutRepository(
    private val database: AppDatabase,
    private val planDao: PlanDao,
    private val workoutDao: WorkoutDao,
    private val restRecordDao: RestRecordDao,
    private val timerRepository: TimerRepository,
    private val stateStore: WorkoutStateStore,
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutex = Mutex()

    private val _runtime = MutableStateFlow(stateStore.load())
    val runtime: StateFlow<WorkoutRuntime> = _runtime.asStateFlow()

    private val _session = MutableStateFlow<WorkoutSessionEntity?>(null)
    val session: StateFlow<WorkoutSessionEntity?> = _session.asStateFlow()

    private val _items = MutableStateFlow<List<WorkoutSessionItemEntity>>(emptyList())
    val items: StateFlow<List<WorkoutSessionItemEntity>> = _items.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    val summary: StateFlow<WorkoutSummary?> =
        combine(_session, _items) { session, items ->
            if (session == null) null
            else WorkoutSummaryCalculator.build(session, items, System.currentTimeMillis())
        }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        scope.launch { restore() }
        scope.launch { observeTimer() }
    }

    // ------------------------------------------------------------------ restore

    private suspend fun restore() {
        try {
            val stored = stateStore.load()
            if (stored.phase != WorkoutPhase.IDLE && stored.sessionId != null) {
                var session = withContext(Dispatchers.IO) {
                    workoutDao.findSession(stored.sessionId)
                }
                if (session == null || session.status == "ABANDONED") {
                    clearRuntimeState()
                    return
                }
                val items = withContext(Dispatchers.IO) {
                    workoutDao.getSessionItems(session.id)
                }
                if (items.isEmpty()) {
                    clearRuntimeState()
                    return
                }

                if (stored.phase == WorkoutPhase.SUMMARY && session.endedAt == null) {
                    session = session.copy(
                        endedAt = System.currentTimeMillis(),
                        status = "COMPLETED",
                    )
                    withContext(Dispatchers.IO) { workoutDao.updateSession(session) }
                }

                // 恢复过程中发现“暂离已结束但数据库还没落盘”的中间态，补上暂停时长。
                if (stored.phase != WorkoutPhase.PAUSED && session.pausedStartedAt != null) {
                    val gap = (System.currentTimeMillis() - session.pausedStartedAt)
                        .coerceAtLeast(0L)
                    session = session.copy(
                        pausedTotalMillis = session.pausedTotalMillis + gap,
                        pausedStartedAt = null,
                    )
                    withContext(Dispatchers.IO) { workoutDao.updateSession(session) }
                }
                if (stored.phase == WorkoutPhase.PAUSED && session.pausedStartedAt == null) {
                    session = session.copy(
                        pausedStartedAt = stored.pausedAtWall ?: System.currentTimeMillis()
                    )
                    withContext(Dispatchers.IO) { workoutDao.updateSession(session) }
                }

                _session.value = session
                _items.value = items
                var reconciled = reconcile(stored, session, items)
                if (reconciled.phase == WorkoutPhase.SUMMARY && session.endedAt == null) {
                    session = (_session.value ?: session).copy(
                        endedAt = System.currentTimeMillis(),
                        status = "COMPLETED",
                    )
                    withContext(Dispatchers.IO) { workoutDao.updateSession(session) }
                    _session.value = session
                }
                _runtime.value = reconciled
                stateStore.save(reconciled)
                Log.i(TAG, "restored workout phase=${reconciled.phase}")
            } else {
                // 运行时指针丢失，但数据库里可能仍有未结束的训练（例如刚建好 session 就崩溃）。
                val running = withContext(Dispatchers.IO) { workoutDao.findRunningSession() }
                if (running != null) {
                    val items = withContext(Dispatchers.IO) {
                        workoutDao.getSessionItems(running.id)
                    }
                    if (items.isNotEmpty()) {
                        var session = running
                        val rebuilt = rebuildRuntime(session, items)
                        if (rebuilt.phase == WorkoutPhase.SUMMARY) {
                            session = session.copy(
                                endedAt = System.currentTimeMillis(),
                                status = "COMPLETED",
                            )
                            withContext(Dispatchers.IO) { workoutDao.updateSession(session) }
                        }
                        _session.value = session
                        _items.value = items
                        _runtime.value = rebuilt
                        stateStore.save(rebuilt)
                        Log.i(TAG, "recovered running workout phase=${rebuilt.phase}")
                    } else {
                        clearRuntimeState()
                    }
                } else {
                    clearRuntimeState()
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "restore workout failed", t)
            clearRuntimeState()
        } finally {
            _loading.value = false
        }
    }

    private suspend fun reconcile(
        stored: WorkoutRuntime,
        session: WorkoutSessionEntity,
        items: List<WorkoutSessionItemEntity>,
    ): WorkoutRuntime {
        if (session.status == "COMPLETED" || session.endedAt != null) {
            return stored.copy(
                phase = WorkoutPhase.SUMMARY,
                pausedFromPhase = null,
                pausedAtWall = null,
            )
        }

        var timerRest = timerRepository.currentRest()?.takeIf { it.sessionId == session.id }
        var timerPhase = timerRepository.phase.value
        if (timerPhase is TimerPhase.Finished && timerRest != null && !timerRest.alerted) {
            // 进程重建时如果到点提醒还没领取，先补一次，再决定是否自动切组。
            timerRepository.checkCompletion(
                expectedRecordId = timerRest.recordId,
                expectedEndAtElapsed = timerRest.endAtElapsed,
            )
            timerPhase = timerRepository.phase.value
            timerRest = timerRepository.currentRest()?.takeIf { it.sessionId == session.id }
        }
        val fallback = items
            .filter { it.completedSets < it.targetSets && it.status != "SKIPPED" }
            .minByOrNull { it.sortOrder }

        var item = stored.currentItemId?.let { id -> items.find { it.id == id } }
        if (item != null && (item.completedSets >= item.targetSets || item.status == "SKIPPED")) {
            item = null
        }
        var phase = stored.phase
        var setIndex = stored.currentSetIndex
        var pausedFrom = stored.pausedFromPhase
        var lastRest = stored.lastRestRecordId

        if (timerRest?.workoutSetId != null) {
            val set = withContext(Dispatchers.IO) {
                workoutDao.findSetById(timerRest.workoutSetId)
            }
            val restItem = set?.sessionItemId?.let { id -> items.find { it.id == id } }
            if (set != null && restItem != null) {
                item = restItem
                setIndex = set.setIndex + 1
                val autoFinished = timerPhase is TimerPhase.Finished &&
                    timerRest.autoStartNextSet
                if (stored.phase == WorkoutPhase.PAUSED) {
                    phase = WorkoutPhase.PAUSED
                    pausedFrom = when {
                        autoFinished -> WorkoutPhase.EXERCISING
                        timerPhase is TimerPhase.Finished -> WorkoutPhase.REST_FINISHED
                        timerPhase is TimerPhase.Paused -> WorkoutPhase.RESTING
                        timerPhase is TimerPhase.Running -> WorkoutPhase.RESTING
                        else -> stored.pausedFromPhase ?: WorkoutPhase.EXERCISING
                    }
                    lastRest = if (autoFinished) null else timerRest.recordId
                } else if (autoFinished) {
                    phase = WorkoutPhase.EXERCISING
                    lastRest = null
                } else {
                    phase = when (timerPhase) {
                        is TimerPhase.Running -> WorkoutPhase.RESTING
                        is TimerPhase.Finished -> WorkoutPhase.REST_FINISHED
                        is TimerPhase.Paused -> WorkoutPhase.PAUSED
                        else -> WorkoutPhase.EXERCISING
                    }
                    lastRest = timerRest.recordId
                }
                if (autoFinished) {
                    withContext(Dispatchers.IO) {
                        restRecordDao.markAutoSwitched(
                            timerRest.recordId,
                            System.currentTimeMillis(),
                        )
                    }
                    timerRepository.clearFinishedRest(timerRest.recordId)
                }
                if (phase == WorkoutPhase.PAUSED) {
                    pausedFrom = pausedFrom ?: WorkoutPhase.RESTING
                }
            }
        } else {
            if (phase == WorkoutPhase.RESTING || phase == WorkoutPhase.REST_FINISHED) {
                phase = WorkoutPhase.EXERCISING
                lastRest = null
            }
            if (phase == WorkoutPhase.PAUSED && pausedFrom == WorkoutPhase.RESTING) {
                pausedFrom = when (timerPhase) {
                    is TimerPhase.Finished -> WorkoutPhase.REST_FINISHED
                    is TimerPhase.Running -> WorkoutPhase.RESTING
                    else -> WorkoutPhase.EXERCISING
                }
            }
        }

        if (item == null) item = fallback
        if (item == null) {
            phase = WorkoutPhase.SUMMARY
            setIndex = 1
        } else {
            if (phase == WorkoutPhase.SUMMARY) phase = WorkoutPhase.EXERCISING
            setIndex = item.completedSets + 1
        }

        // 恢复时如果阶段已经不是暂离，但数据库还留着暂停开始时间，补记暂离时长。
        if (phase != WorkoutPhase.PAUSED && session.pausedStartedAt != null) {
            val gap = (System.currentTimeMillis() - session.pausedStartedAt)
                .coerceAtLeast(0L)
            val resumed = session.copy(
                pausedTotalMillis = session.pausedTotalMillis + gap,
                pausedStartedAt = null,
            )
            _session.value = resumed
            withContext(Dispatchers.IO) { workoutDao.updateSession(resumed) }
        }

        return stored.copy(
            phase = phase,
            currentItemId = item?.id,
            currentSetIndex = setIndex.coerceAtLeast(1),
            pausedFromPhase = if (phase == WorkoutPhase.PAUSED) pausedFrom else null,
            pausedAtWall = if (phase == WorkoutPhase.PAUSED) {
                stored.pausedAtWall ?: System.currentTimeMillis()
            } else {
                null
            },
            lastRestRecordId = lastRest,
        )
    }

    private suspend fun rebuildRuntime(
        session: WorkoutSessionEntity,
        items: List<WorkoutSessionItemEntity>,
    ): WorkoutRuntime {
        val fallback = items
            .filter { it.completedSets < it.targetSets && it.status != "SKIPPED" }
            .minByOrNull { it.sortOrder }
        var timerRest = timerRepository.currentRest()?.takeIf { it.sessionId == session.id }
        var timerPhase = timerRepository.phase.value
        if (timerPhase is TimerPhase.Finished && timerRest != null && !timerRest.alerted) {
            timerRepository.checkCompletion(
                expectedRecordId = timerRest.recordId,
                expectedEndAtElapsed = timerRest.endAtElapsed,
            )
            timerPhase = timerRepository.phase.value
            timerRest = timerRepository.currentRest()?.takeIf { it.sessionId == session.id }
        }

        if (session.pausedStartedAt != null) {
            val autoFinished = timerRest != null &&
                timerPhase is TimerPhase.Finished &&
                timerRest.autoStartNextSet
            if (autoFinished) {
                val rest = requireNotNull(timerRest)
                withContext(Dispatchers.IO) {
                    restRecordDao.markAutoSwitched(
                        rest.recordId,
                        System.currentTimeMillis(),
                    )
                }
                timerRepository.clearFinishedRest(rest.recordId)
            }
            val pausedFrom = when {
                autoFinished -> WorkoutPhase.EXERCISING
                timerRest != null -> WorkoutPhase.RESTING
                else -> WorkoutPhase.EXERCISING
            }
            return WorkoutRuntime(
                phase = WorkoutPhase.PAUSED,
                sessionId = session.id,
                currentItemId = fallback?.id,
                currentSetIndex = (fallback?.completedSets ?: 0) + 1,
                pausedFromPhase = pausedFrom,
                pausedAtWall = session.pausedStartedAt,
                lastRestRecordId = if (autoFinished) null else timerRest?.recordId,
            )
        }

        if (fallback == null) {
            return WorkoutRuntime(phase = WorkoutPhase.SUMMARY, sessionId = session.id)
        }

        if (timerRest?.workoutSetId != null) {
            val rest = timerRest
            val autoFinished = timerPhase is TimerPhase.Finished &&
                rest.autoStartNextSet
            val phase = if (autoFinished) {
                WorkoutPhase.EXERCISING
            } else {
                when (timerPhase) {
                    is TimerPhase.Running -> WorkoutPhase.RESTING
                    is TimerPhase.Finished -> WorkoutPhase.REST_FINISHED
                    is TimerPhase.Paused -> WorkoutPhase.PAUSED
                    else -> WorkoutPhase.EXERCISING
                }
            }
            if (autoFinished) {
                withContext(Dispatchers.IO) {
                    restRecordDao.markAutoSwitched(
                        rest.recordId,
                        System.currentTimeMillis(),
                    )
                }
                timerRepository.clearFinishedRest(rest.recordId)
            }
            return WorkoutRuntime(
                phase = phase,
                sessionId = session.id,
                currentItemId = fallback.id,
                currentSetIndex = fallback.completedSets + 1,
                pausedFromPhase = if (phase == WorkoutPhase.PAUSED) {
                    WorkoutPhase.RESTING
                } else {
                    null
                },
                pausedAtWall = if (phase == WorkoutPhase.PAUSED) {
                    System.currentTimeMillis()
                } else {
                    null
                },
                lastRestRecordId = if (autoFinished) null else rest.recordId,
            )
        }

        return WorkoutRuntime(
            phase = WorkoutPhase.EXERCISING,
            sessionId = session.id,
            currentItemId = fallback.id,
            currentSetIndex = fallback.completedSets + 1,
        )
    }

    private suspend fun observeTimer() {
        timerRepository.phase.collect { timer ->
            val current = _runtime.value
            val session = _session.value ?: return@collect
            if (current.sessionId != session.id) return@collect

            when (current.phase) {
                WorkoutPhase.RESTING -> when (timer) {
                    is TimerPhase.Finished -> {
                        if (timer.rest.sessionId == session.id) {
                            // 先确保到点提醒已被领取，再切组，避免漏掉提醒。
                            if (!timer.rest.alerted) {
                                timerRepository.checkCompletion(
                                    expectedRecordId = timer.rest.recordId,
                                    expectedEndAtElapsed = timer.rest.endAtElapsed,
                                )
                            }
                            val rest = timerRepository.currentRest()
                            if (rest != null && rest.alerted) {
                                if (RestModePolicy.shouldAutoSwitch(rest)) {
                                    autoSwitchToNextSet(rest)
                                } else {
                                    setPhase(WorkoutPhase.REST_FINISHED)
                                }
                            }
                        }
                    }
                    is TimerPhase.Idle -> {
                        setPhase(WorkoutPhase.EXERCISING, clearLastRest = true)
                    }
                    is TimerPhase.Paused -> {
                        if (timer.rest.sessionId == session.id) {
                            enterPausedFromRest(session)
                        }
                    }
                    is TimerPhase.Running -> Unit
                }

                WorkoutPhase.REST_FINISHED -> when (timer) {
                    is TimerPhase.Running -> {
                        if (timer.rest.sessionId == session.id) {
                            setPhase(WorkoutPhase.RESTING)
                        }
                    }
                    is TimerPhase.Idle -> {
                        setPhase(WorkoutPhase.EXERCISING, clearLastRest = true)
                    }
                    is TimerPhase.Paused -> {
                        if (timer.rest.sessionId == session.id) {
                            setPhase(
                                WorkoutPhase.PAUSED,
                                pausedFrom = WorkoutPhase.REST_FINISHED,
                            )
                        }
                    }
                    is TimerPhase.Finished -> Unit
                }

                else -> Unit
            }
        }
    }

    /**
     * 自动模式：到点后直接进入下一组训练状态。
     * 只记录系统切换时间，不写 next_set_started_at（用户确认开始时间留空）。
     */
    private suspend fun autoSwitchToNextSet(rest: ActiveRest) {
        mutex.withLock {
            val runtime = _runtime.value
            if (runtime.phase != WorkoutPhase.RESTING ||
                runtime.sessionId != rest.sessionId
            ) {
                return@withLock
            }
            val now = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                restRecordDao.markAutoSwitched(rest.recordId, now)
            }
            // DB 写入期间用户可能切换/暂离/结束，重新确认阶段后再切。
            val current = _runtime.value
            if (current.phase != WorkoutPhase.RESTING ||
                current.sessionId != rest.sessionId
            ) {
                return@withLock
            }
            val updated = current.copy(
                phase = WorkoutPhase.EXERCISING,
                lastRestRecordId = null,
            )
            _runtime.value = updated
            stateStore.save(updated)
            timerRepository.clearFinishedRest(rest.recordId)
            Log.i(
                TAG,
                "auto switch to next set item=${current.currentItemId} " +
                    "set=${current.currentSetIndex}",
            )
        }
    }

    private suspend fun enterPausedFromRest(session: WorkoutSessionEntity) {
        mutex.withLock {
            val current = _runtime.value
            if (current.phase != WorkoutPhase.RESTING) return@withLock
            val updated = current.copy(
                phase = WorkoutPhase.PAUSED,
                pausedFromPhase = WorkoutPhase.RESTING,
                pausedAtWall = System.currentTimeMillis(),
            )
            _runtime.value = updated
            stateStore.save(updated)
            if (session.pausedStartedAt == null) {
                val updatedSession = session.copy(
                    pausedStartedAt = System.currentTimeMillis()
                )
                _session.value = updatedSession
                withContext(Dispatchers.IO) { workoutDao.updateSession(updatedSession) }
            }
        }
    }

    // ------------------------------------------------------------- start / end

    suspend fun startWorkout(planId: String): Boolean = mutex.withLock {
        if (_runtime.value.phase != WorkoutPhase.IDLE) return@withLock false

        val plan = withContext(Dispatchers.IO) { planDao.findPlan(planId) }
            ?: return@withLock false
        val views = withContext(Dispatchers.IO) { planDao.getItemViews(planId) }
        if (views.isEmpty()) return@withLock false
        if (!PlanValidation.isValidPlanName(plan.name)) return@withLock false
        val validItems = views.all { view ->
            PlanValidation.isValidExerciseName(view.exerciseName) &&
                PlanValidation.isValidSets(view.item.targetSets) &&
                PlanValidation.isValidRestSeconds(view.item.restSeconds) &&
                PlanValidation.isValidTargetReps(view.item.targetReps) &&
                PlanValidation.isValidTargetWeight(view.item.targetWeightKg) &&
                PlanValidation.isValidNote(view.item.note)
        }
        if (!validItems) return@withLock false

        // 开始新训练前先清掉上一轮休息可能残留的结束提醒。
        timerRepository.clearCompletedReminder()

        // 训练期间不允许同时存在独立计时器休息。
        if (timerRepository.currentRest() != null) {
            timerRepository.endRest(RestEndReason.USER_ENDED)
        }

        val now = System.currentTimeMillis()
        val sessionId = UUID.randomUUID().toString()
        val sessionItems = views.map { view ->
            WorkoutSessionItemEntity(
                id = UUID.randomUUID().toString(),
                sessionId = sessionId,
                planItemId = view.item.id,
                exerciseId = view.item.exerciseId,
                exerciseName = view.exerciseName,
                sortOrder = view.item.sortOrder,
                targetSets = view.item.targetSets,
                restSeconds = view.item.restSeconds,
                targetReps = view.item.targetReps,
                targetWeightKg = view.item.targetWeightKg,
                note = view.item.note,
                completedSets = 0,
                status = "PENDING",
            )
        }
        val snapshot = PlanSnapshot(
            planId = plan.id,
            planName = plan.name,
            takenAt = now,
            items = views.map { view ->
                PlanItemSnapshot(
                    exerciseId = view.item.exerciseId,
                    exerciseName = view.exerciseName,
                    sortOrder = view.item.sortOrder,
                    targetSets = view.item.targetSets,
                    restSeconds = view.item.restSeconds,
                    targetReps = view.item.targetReps,
                    targetWeightKg = view.item.targetWeightKg,
                    note = view.item.note,
                )
            },
        )
        val session = WorkoutSessionEntity(
            id = sessionId,
            planId = plan.id,
            planNameSnapshot = plan.name,
            planSnapshotJson = snapshot.toJson(),
            startedAt = now,
            endedAt = null,
            pausedTotalMillis = 0L,
            pausedStartedAt = null,
            status = "RUNNING",
        )

        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.insertSession(session)
                workoutDao.insertSessionItems(sessionItems)
            }
        }

        _session.value = session
        _items.value = sessionItems
        val runtime = WorkoutRuntime(
            phase = WorkoutPhase.EXERCISING,
            sessionId = sessionId,
            currentItemId = sessionItems.first().id,
            currentSetIndex = 1,
        )
        _runtime.value = runtime
        stateStore.save(runtime)
        Log.i(TAG, "start workout session=$sessionId plan=${plan.name} items=${sessionItems.size}")
        true
    }

    /**
     * 完成当前组。快速双击时第二次会因为阶段已改变而直接返回；
     * 同时用 Mutex 串行化，保证一组只会写入一次。
     */
    suspend fun completeCurrentSet(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.EXERCISING) return@withLock false
        val session = _session.value ?: return@withLock false
        if (session.status != "RUNNING") return@withLock false
        val item = _items.value.find { it.id == runtime.currentItemId }
            ?: return@withLock false
        if (item.completedSets >= item.targetSets) return@withLock false

        val now = System.currentTimeMillis()
        val setIndex = item.completedSets + 1
        val set = WorkoutSetEntity(
            id = UUID.randomUUID().toString(),
            sessionId = session.id,
            sessionItemId = item.id,
            exerciseId = item.exerciseId,
            exerciseNameSnapshot = item.exerciseName,
            planItemId = item.planItemId,
            setIndex = setIndex,
            status = "COMPLETED",
            completedAt = now,
            weightKg = null,
            reps = null,
            note = null,
        )
        val newCompleted = item.completedSets + 1
        val itemFinished = newCompleted >= item.targetSets
        val updatedItem = item.copy(
            completedSets = newCompleted,
            status = if (itemFinished) "COMPLETED" else "PENDING",
        )

        val nextItem = if (itemFinished) {
            _items.value
                .filter {
                    it.id != item.id &&
                        it.completedSets < it.targetSets &&
                        it.status != "SKIPPED"
                }
                .minByOrNull { it.sortOrder }
        } else {
            null
        }

        val nextPhase = when {
            !itemFinished && item.restSeconds > 0 -> WorkoutPhase.RESTING
            !itemFinished -> WorkoutPhase.EXERCISING
            nextItem != null -> WorkoutPhase.PREPARE_NEXT
            else -> WorkoutPhase.SUMMARY
        }
        val nextItemId = when {
            !itemFinished -> item.id
            nextItem != null -> nextItem.id
            else -> null
        }
        val nextSetIndex = when {
            !itemFinished -> newCompleted + 1
            nextItem != null -> nextItem.completedSets + 1
            else -> 1
        }
        val endedSession = if (nextPhase == WorkoutPhase.SUMMARY) {
            // 只有所有动作的所有组都实际完成才算“正常完成”；
            // 如果本次训练里跳过过动作，仍标为提前结束，避免显示成已完成。
            val allSetsCompleted = _items.value.all { current ->
                val completed = if (current.id == item.id) {
                    newCompleted
                } else {
                    current.completedSets
                }
                completed >= current.targetSets
            }
            session.copy(
                endedAt = now,
                status = "COMPLETED",
                endedEarly = !allSetsCompleted,
            )
        } else {
            session
        }

        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.insertSet(set)
                workoutDao.updateSessionItem(updatedItem)
                if (nextPhase == WorkoutPhase.SUMMARY) {
                    workoutDao.updateSession(endedSession)
                }
            }
        }

        _items.value = _items.value.map { if (it.id == item.id) updatedItem else it }
        if (nextPhase == WorkoutPhase.SUMMARY) _session.value = endedSession

        var newRuntime = runtime.copy(
            phase = nextPhase,
            currentItemId = nextItemId,
            currentSetIndex = nextSetIndex,
            lastRestRecordId = null,
        )

        if (nextPhase == WorkoutPhase.RESTING) {
            if (timerRepository.currentRest() != null) {
                timerRepository.endRest(RestEndReason.USER_ENDED)
            }
            timerRepository.startRest(
                presetId = null,
                presetName = "${item.exerciseName} · 第 ${newCompleted + 1}/${item.targetSets} 组前休息",
                durationMillis = item.restSeconds * 1000L,
                replace = false,
                sessionId = session.id,
                workoutSetId = set.id,
                autoStartNextSet = timerRepository.isAutoNextSetEnabled(),
            )
            val restRecordId = timerRepository.currentRest()?.recordId
            if (timerRepository.phase.value is TimerPhase.Running && restRecordId != null) {
                newRuntime = newRuntime.copy(lastRestRecordId = restRecordId)
            } else {
                // 极端情况下休息未能启动：仍然让用户进入下一组训练，避免卡在休息页。
                newRuntime = newRuntime.copy(
                    phase = WorkoutPhase.EXERCISING,
                    lastRestRecordId = null,
                )
            }
        }

        _runtime.value = newRuntime
        stateStore.save(newRuntime)
        Log.i(
            TAG,
            "complete set item=${item.id} set=$setIndex next=${nextPhase.name}",
        )
        true
    }

    /**
     * 开始下一组。点击时间会写入 rest_records.next_set_started_at，
     * 作为“用户实际报告休息结束”的时间；不点击就不会推断。
     */
    suspend fun startNextSet(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.RESTING &&
            runtime.phase != WorkoutPhase.REST_FINISHED
        ) {
            return@withLock false
        }
        val item = _items.value.find { it.id == runtime.currentItemId }
            ?: return@withLock false
        val nextSetIndex = item.completedSets + 1
        if (nextSetIndex > item.targetSets) return@withLock false

        // 暂离中不允许开始下一组，也不写 nextSetStartedAt。
        if (timerRepository.phase.value is TimerPhase.Paused) {
            return@withLock false
        }
        // 手动开始下一组前，清掉上一轮休息残留的结束通知（包括自动切组后的通知）。
        timerRepository.clearCompletedReminder()
        val timerBeforeStart = timerRepository.phase.value
        if (timerBeforeStart is TimerPhase.Finished && !timerBeforeStart.rest.alerted) {
            // 到点提醒还没领取时，先补一次，再结束休息。
            timerRepository.checkCompletion(
                expectedRecordId = timerBeforeStart.rest.recordId,
                expectedEndAtElapsed = timerBeforeStart.rest.endAtElapsed,
            )
        }

        val now = System.currentTimeMillis()
        runtime.lastRestRecordId?.let { restId ->
            withContext(Dispatchers.IO) {
                restRecordDao.setNextSetStartedAt(restId, now)
            }
        }

        when (timerRepository.phase.value) {
            is TimerPhase.Running -> timerRepository.endRest(RestEndReason.USER_ENDED)
            is TimerPhase.Finished -> timerRepository.endRest()
            is TimerPhase.Paused -> return@withLock false
            TimerPhase.Idle -> Unit
        }

        val updated = runtime.copy(
            phase = WorkoutPhase.EXERCISING,
            currentItemId = item.id,
            currentSetIndex = nextSetIndex,
            lastRestRecordId = null,
        )
        _runtime.value = updated
        stateStore.save(updated)
        Log.i(TAG, "start next set item=${item.id} set=$nextSetIndex")
        true
    }

    /** 从“下一动作准备”进入训练状态；不开始休息、不标记任何组完成。 */
    suspend fun startPreparedItem(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.PREPARE_NEXT) return@withLock false
        val item = _items.value.find { it.id == runtime.currentItemId }
            ?: return@withLock false
        if (item.completedSets >= item.targetSets || item.status == "SKIPPED") {
            return@withLock false
        }
        val updated = runtime.copy(
            phase = WorkoutPhase.EXERCISING,
            currentItemId = item.id,
            currentSetIndex = item.completedSets + 1,
        )
        _runtime.value = updated
        stateStore.save(updated)
        Log.i(TAG, "start prepared item=${item.id}")
        true
    }

    suspend fun pauseWorkout(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.EXERCISING &&
            runtime.phase != WorkoutPhase.RESTING &&
            runtime.phase != WorkoutPhase.REST_FINISHED &&
            runtime.phase != WorkoutPhase.PREPARE_NEXT
        ) {
            return@withLock false
        }
        val session = _session.value ?: return@withLock false
        if (session.pausedStartedAt != null) return@withLock false

        val now = System.currentTimeMillis()
        var pausedFrom = runtime.phase
        if (runtime.phase == WorkoutPhase.RESTING) {
            val paused = timerRepository.pauseRest()
            if (!paused) {
                val finishedBefore = timerRepository.phase.value as? TimerPhase.Finished
                if (finishedBefore != null && !finishedBefore.rest.alerted) {
                    timerRepository.checkCompletion(
                        expectedRecordId = finishedBefore.rest.recordId,
                        expectedEndAtElapsed = finishedBefore.rest.endAtElapsed,
                    )
                }
                val finished = timerRepository.phase.value as? TimerPhase.Finished
                pausedFrom = when {
                    finished != null && finished.rest.autoStartNextSet -> {
                        withContext(Dispatchers.IO) {
                            restRecordDao.markAutoSwitched(
                                finished.rest.recordId,
                                System.currentTimeMillis(),
                            )
                        }
                        timerRepository.clearFinishedRest(finished.rest.recordId)
                        WorkoutPhase.EXERCISING
                    }
                    finished != null -> WorkoutPhase.REST_FINISHED
                    timerRepository.phase.value is TimerPhase.Running -> WorkoutPhase.RESTING
                    else -> WorkoutPhase.EXERCISING
                }
            }
        }

        val updatedSession = session.copy(pausedStartedAt = now)
        _session.value = updatedSession
        withContext(Dispatchers.IO) { workoutDao.updateSession(updatedSession) }

        val updatedRuntime = runtime.copy(
            phase = WorkoutPhase.PAUSED,
            pausedFromPhase = pausedFrom,
            pausedAtWall = now,
        )
        _runtime.value = updatedRuntime
        stateStore.save(updatedRuntime)
        Log.i(TAG, "pause workout from=${pausedFrom.name}")
        true
    }

    suspend fun resumeWorkout(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.PAUSED) return@withLock false
        val session = _session.value ?: return@withLock false

        val now = System.currentTimeMillis()
        val pauseMillis = session.pausedStartedAt
            ?.let { (now - it).coerceAtLeast(0L) }
            ?: 0L
        val updatedSession = session.copy(
            pausedTotalMillis = session.pausedTotalMillis + pauseMillis,
            pausedStartedAt = null,
        )

        var target = runtime.pausedFromPhase ?: WorkoutPhase.EXERCISING
        if (target == WorkoutPhase.RESTING) {
            val resumed = timerRepository.resumeRest()
            if (!resumed) {
                target = when (timerRepository.phase.value) {
                    is TimerPhase.Finished -> WorkoutPhase.REST_FINISHED
                    is TimerPhase.Running -> WorkoutPhase.RESTING
                    is TimerPhase.Paused -> WorkoutPhase.RESTING
                    else -> WorkoutPhase.EXERCISING
                }
            }
        }

        _session.value = updatedSession
        withContext(Dispatchers.IO) { workoutDao.updateSession(updatedSession) }

        val updatedRuntime = runtime.copy(
            phase = target,
            pausedFromPhase = null,
            pausedAtWall = null,
        )
        _runtime.value = updatedRuntime
        stateStore.save(updatedRuntime)
        Log.i(TAG, "resume workout to=${target.name} pauseMs=$pauseMillis")
        true
    }

    // ----------------------------------------------------- real-gym operations

    suspend fun skipItem(itemId: String): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.EXERCISING &&
            runtime.phase != WorkoutPhase.RESTING &&
            runtime.phase != WorkoutPhase.REST_FINISHED &&
            runtime.phase != WorkoutPhase.PREPARE_NEXT
        ) {
            return@withLock false
        }
        val item = _items.value.find { it.id == itemId } ?: return@withLock false
        if (item.completedSets >= item.targetSets ||
            item.status == "COMPLETED" ||
            item.status == "SKIPPED"
        ) {
            return@withLock false
        }

        val skipped = item.copy(status = "SKIPPED")
        // 为“尚未完成的每一组”写 SKIPPED 记录，保留已完成组。
        val skippedRows = (item.completedSets + 1..item.targetSets).map { index ->
            WorkoutSetEntity(
                id = UUID.randomUUID().toString(),
                sessionId = item.sessionId,
                sessionItemId = item.id,
                exerciseId = item.exerciseId,
                exerciseNameSnapshot = item.exerciseName,
                planItemId = item.planItemId,
                setIndex = index,
                status = "SKIPPED",
                completedAt = null,
                weightKg = null,
                reps = null,
                note = null,
            )
        }
        _items.value = _items.value.map { if (it.id == itemId) skipped else it }
        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.updateSessionItem(skipped)
                if (skippedRows.isNotEmpty()) workoutDao.insertSets(skippedRows)
            }
        }

        if (runtime.currentItemId != itemId) {
            // 只跳过其他动作，不影响当前训练。
            return@withLock true
        }

        when (timerRepository.phase.value) {
            is TimerPhase.Running -> timerRepository.endRest(RestEndReason.USER_ENDED)
            is TimerPhase.Finished -> timerRepository.endRest()
            is TimerPhase.Paused -> return@withLock false
            TimerPhase.Idle -> Unit
        }

        val remaining = _items.value
            .filter {
                it.id != itemId &&
                    it.completedSets < it.targetSets &&
                    it.status != "SKIPPED"
            }
            .minByOrNull { it.sortOrder }
        val session = _session.value ?: return@withLock true

        if (remaining == null) {
            val ended = session.copy(
                endedAt = System.currentTimeMillis(),
                status = "COMPLETED",
                endedEarly = true,
            )
            _session.value = ended
            withContext(Dispatchers.IO) { workoutDao.updateSession(ended) }
            val updatedRuntime = runtime.copy(
                phase = WorkoutPhase.SUMMARY,
                currentItemId = null,
                currentSetIndex = 1,
                lastRestRecordId = null,
            )
            _runtime.value = updatedRuntime
            stateStore.save(updatedRuntime)
        } else {
            val updatedRuntime = runtime.copy(
                phase = WorkoutPhase.PREPARE_NEXT,
                currentItemId = remaining.id,
                currentSetIndex = remaining.completedSets + 1,
                lastRestRecordId = null,
            )
            _runtime.value = updatedRuntime
            stateStore.save(updatedRuntime)
        }
        Log.i(TAG, "skip item=$itemId")
        true
    }

    suspend fun unskipItem(itemId: String): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase == WorkoutPhase.PAUSED ||
            runtime.phase == WorkoutPhase.SUMMARY ||
            runtime.phase == WorkoutPhase.IDLE
        ) {
            return@withLock false
        }
        val item = _items.value.find { it.id == itemId } ?: return@withLock false
        if (item.status != "SKIPPED") return@withLock false
        val restored = item.copy(status = "PENDING")
        _items.value = _items.value.map { if (it.id == itemId) restored else it }
        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.updateSessionItem(restored)
                workoutDao.deleteSkippedSets(itemId)
            }
        }
        Log.i(TAG, "unskip item=$itemId")
        true
    }

    suspend fun switchToItem(itemId: String): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.EXERCISING &&
            runtime.phase != WorkoutPhase.RESTING &&
            runtime.phase != WorkoutPhase.REST_FINISHED &&
            runtime.phase != WorkoutPhase.PREPARE_NEXT
        ) {
            return@withLock false
        }
        val item = _items.value.find { it.id == itemId } ?: return@withLock false
        if (item.completedSets >= item.targetSets ||
            item.status == "COMPLETED" ||
            item.status == "SKIPPED"
        ) {
            return@withLock false
        }
        if (runtime.currentItemId == itemId && runtime.phase == WorkoutPhase.EXERCISING) {
            return@withLock true
        }

        when (timerRepository.phase.value) {
            is TimerPhase.Running -> timerRepository.endRest(RestEndReason.REPLACED)
            is TimerPhase.Finished -> timerRepository.endRest()
            is TimerPhase.Paused -> return@withLock false
            TimerPhase.Idle -> Unit
        }

        val updated = runtime.copy(
            phase = WorkoutPhase.EXERCISING,
            currentItemId = item.id,
            currentSetIndex = item.completedSets + 1,
            lastRestRecordId = null,
        )
        _runtime.value = updated
        stateStore.save(updated)
        Log.i(TAG, "switch to item=$itemId")
        true
    }

    /** direction = -1 上移，+1 下移；只改本次训练的剩余动作顺序。 */
    suspend fun reorderItem(itemId: String, direction: Int): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase == WorkoutPhase.IDLE ||
            runtime.phase == WorkoutPhase.SUMMARY ||
            runtime.phase == WorkoutPhase.PAUSED
        ) {
            return@withLock false
        }
        val reorderable = _items.value
            .filter { it.completedSets < it.targetSets }
            .sortedBy { it.sortOrder }
        val index = reorderable.indexOfFirst { it.id == itemId }
        if (index < 0) return@withLock false
        val target = index + direction
        if (target !in reorderable.indices) return@withLock false

        val a = reorderable[index]
        val b = reorderable[target]
        val updatedA = a.copy(sortOrder = b.sortOrder)
        val updatedB = b.copy(sortOrder = a.sortOrder)
        _items.value = _items.value.map {
            when (it.id) {
                a.id -> updatedA
                b.id -> updatedB
                else -> it
            }
        }
        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.updateItemSortOrder(a.id, b.sortOrder)
                workoutDao.updateItemSortOrder(b.id, a.sortOrder)
            }
        }
        true
    }

    suspend fun undoLastSet(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase != WorkoutPhase.EXERCISING &&
            runtime.phase != WorkoutPhase.RESTING &&
            runtime.phase != WorkoutPhase.REST_FINISHED &&
            runtime.phase != WorkoutPhase.PREPARE_NEXT &&
            runtime.phase != WorkoutPhase.SUMMARY
        ) {
            return@withLock false
        }
        var session = _session.value ?: return@withLock false
        val lastSet = withContext(Dispatchers.IO) {
            workoutDao.findLastSet(session.id)
        } ?: return@withLock false

        // 从摘要撤销时重新打开本次训练；摘要停留时间按暂离处理。
        if (runtime.phase == WorkoutPhase.SUMMARY) {
            val now = System.currentTimeMillis()
            val summaryGap = session.endedAt
                ?.let { (now - it).coerceAtLeast(0L) }
                ?: 0L
            session = session.copy(
                endedAt = null,
                status = "RUNNING",
                pausedTotalMillis = session.pausedTotalMillis + summaryGap,
                pausedStartedAt = null,
                endedEarly = null,
            )
            _session.value = session
            withContext(Dispatchers.IO) { workoutDao.updateSession(session) }
        }

        val item = _items.value.find { it.id == lastSet.sessionItemId }
            ?: return@withLock false

        val rest = withContext(Dispatchers.IO) {
            workoutDao.findRestByWorkoutSet(lastSet.id)
        }
        if (rest != null) {
            timerRepository.discardRest(rest.id)
        }
        val updatedItem = item.copy(
            completedSets = (item.completedSets - 1).coerceAtLeast(0),
            status = "PENDING",
        )
        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.deleteRestsByWorkoutSet(lastSet.id)
                workoutDao.deleteSet(lastSet.id)
                workoutDao.updateSessionItem(updatedItem)
                workoutDao.deleteSkippedSets(item.id)
            }
        }

        _items.value = _items.value.map {
            if (it.id == item.id) updatedItem else it
        }

        val updatedRuntime = runtime.copy(
            phase = WorkoutPhase.EXERCISING,
            currentItemId = item.id,
            currentSetIndex = lastSet.setIndex,
            lastRestRecordId = if (rest != null && runtime.lastRestRecordId == rest.id) {
                null
            } else {
                runtime.lastRestRecordId
            },
        )
        _runtime.value = updatedRuntime
        stateStore.save(updatedRuntime)
        Log.i(TAG, "undo set=${lastSet.id} item=${item.id}")
        true
    }

    suspend fun endWorkoutEarly(): Boolean = mutex.withLock {
        val runtime = _runtime.value
        if (runtime.phase == WorkoutPhase.IDLE || runtime.phase == WorkoutPhase.SUMMARY) {
            return@withLock false
        }
        val session = _session.value ?: return@withLock false

        when (timerRepository.phase.value) {
            is TimerPhase.Running -> timerRepository.endRest(RestEndReason.USER_ENDED)
            is TimerPhase.Finished -> timerRepository.endRest()
            is TimerPhase.Paused -> timerRepository.endRest(RestEndReason.USER_ENDED)
            TimerPhase.Idle -> Unit
        }

        val now = System.currentTimeMillis()
        val pauseMillis = session.pausedStartedAt
            ?.let { (now - it).coerceAtLeast(0L) }
            ?: 0L
        val ended = session.copy(
            endedAt = now,
            status = "COMPLETED",
            pausedTotalMillis = session.pausedTotalMillis + pauseMillis,
            pausedStartedAt = null,
            endedEarly = true,
        )
        _session.value = ended
        withContext(Dispatchers.IO) { workoutDao.updateSession(ended) }

        val updatedRuntime = runtime.copy(
            phase = WorkoutPhase.SUMMARY,
            currentItemId = null,
            currentSetIndex = 1,
            pausedFromPhase = null,
            pausedAtWall = null,
            lastRestRecordId = null,
        )
        _runtime.value = updatedRuntime
        stateStore.save(updatedRuntime)
        Log.i(TAG, "end workout early")
        true
    }

    fun dismissSummary() {
        if (_runtime.value.phase != WorkoutPhase.SUMMARY) return
        clearRuntimeState()
    }

    /**
     * 从摘要恢复某个未完成/已跳过的动作。摘要停留时间按暂离处理，
     * 因此“扣除暂离”仍然只表示总时长减去暂离。
     */
    suspend fun reopenItem(itemId: String): Boolean = mutex.withLock {
        if (_runtime.value.phase != WorkoutPhase.SUMMARY) return@withLock false
        val session = _session.value ?: return@withLock false
        val item = _items.value.find { it.id == itemId } ?: return@withLock false
        if (item.completedSets >= item.targetSets) return@withLock false

        val now = System.currentTimeMillis()
        val summaryGap = session.endedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L
        val reopenedSession = session.copy(
            endedAt = null,
            status = "RUNNING",
            pausedTotalMillis = session.pausedTotalMillis + summaryGap,
            pausedStartedAt = null,
            endedEarly = null,
        )
        val reopenedItem = item.copy(status = "PENDING")

        _session.value = reopenedSession
        _items.value = _items.value.map {
            if (it.id == item.id) reopenedItem else it
        }
        withContext(Dispatchers.IO) {
            database.withTransaction {
                workoutDao.updateSession(reopenedSession)
                workoutDao.updateSessionItem(reopenedItem)
                workoutDao.deleteSkippedSets(item.id)
            }
        }

        val updatedRuntime = WorkoutRuntime(
            phase = WorkoutPhase.EXERCISING,
            sessionId = session.id,
            currentItemId = item.id,
            currentSetIndex = item.completedSets + 1,
        )
        _runtime.value = updatedRuntime
        stateStore.save(updatedRuntime)
        Log.i(TAG, "reopen item=$itemId")
        true
    }

    // ----------------------------------------------------------------- helpers

    private suspend fun setPhase(
        phase: WorkoutPhase,
        clearLastRest: Boolean = false,
        pausedFrom: WorkoutPhase? = null,
    ) {
        mutex.withLock {
            val current = _runtime.value
            // 观察者只处理 RESTING / REST_FINISHED 的转换；
            // 用户动作已经把阶段改掉时不要覆盖。
            if (current.phase != WorkoutPhase.RESTING &&
                current.phase != WorkoutPhase.REST_FINISHED
            ) {
                return@withLock
            }
            if (current.phase == phase) return@withLock
            val updated = current.copy(
                phase = phase,
                lastRestRecordId = if (clearLastRest) null else current.lastRestRecordId,
                pausedFromPhase = if (phase == WorkoutPhase.PAUSED) {
                    pausedFrom ?: current.pausedFromPhase
                } else {
                    null
                },
                pausedAtWall = if (phase == WorkoutPhase.PAUSED) {
                    System.currentTimeMillis()
                } else {
                    null
                },
            )
            _runtime.value = updated
            stateStore.save(updated)
        }
    }

    private fun clearRuntimeState() {
        _runtime.value = WorkoutRuntime()
        _session.value = null
        _items.value = emptyList()
        stateStore.clear()
    }

    companion object {
        private const val TAG = "FitRestTimer"
    }
}
