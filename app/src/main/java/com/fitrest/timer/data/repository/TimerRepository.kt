package com.fitrest.timer.data.repository

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.fitrest.timer.alarm.RestAlarmScheduler
import com.fitrest.timer.data.db.dao.RestRecordDao
import com.fitrest.timer.data.db.entity.RestRecordEntity
import com.fitrest.timer.data.prefs.TimerStateStore
import com.fitrest.timer.domain.CompletionNotificationPolicy
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.domain.model.RestEndReason
import com.fitrest.timer.domain.model.TimerPhase
import com.fitrest.timer.service.NotificationHelper
import com.fitrest.timer.service.RestAlertPlayer
import com.fitrest.timer.service.RestTimerService
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 计时器唯一的状态源。UI、前台服务、闹钟接收器都通过它读写状态，
 * 它同时负责写 rest_records。
 */
class TimerRepository(
    private val context: Context,
    private val restRecordDao: RestRecordDao,
    private val stateStore: TimerStateStore,
    private val alarmScheduler: RestAlarmScheduler,
    private val notifications: NotificationHelper,
) {

    private val _phase = MutableStateFlow(stateStore.restore())
    val phase: StateFlow<TimerPhase> = _phase.asStateFlow()

    private val _soundEnabled = MutableStateFlow(stateStore.isSoundEnabled())
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    private val _keyHapticsEnabled = MutableStateFlow(stateStore.isKeyHapticsEnabled())
    val keyHapticsEnabled: StateFlow<Boolean> = _keyHapticsEnabled.asStateFlow()

    /**
     * 用户当前是否正在前台看对应的休息页面。
     * 仅用于决定到点时是否还需要发结束通知；不改变计时状态。
     */
    @Volatile
    private var timerPageVisible: Boolean = false

    @Volatile
    private var workoutRestVisible: Boolean = false

    /** 串行化“完成通知”的发布与撤回，避免到点瞬间开始新一轮时旧通知残留。 */
    private val reminderLock = Any()

    /** 自动模式切组后仍允许发布“已进入下一组”通知的那次休息。 */
    @Volatile
    private var autoSwitchedRecordId: String? = null

    /**
     * 所有休息记录的写入串行化，保证“插入 -> 调整 -> 到点 -> 结束”
     * 在数据库中的顺序与事件发生顺序一致。
     */
    private val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dbDispatcher)

    init {
        when (val restored = _phase.value) {
            is TimerPhase.Running -> Unit
            is TimerPhase.Paused -> alarmScheduler.cancel()
            is TimerPhase.Finished -> {
                alarmScheduler.cancel()
                if (!restored.rest.alerted) {
                    // 进程重建时发现倒计时已结束：补记“到点”事件。
                    // 不在这里补播提醒，避免用户一打开应用就被响；
                    // 若闹钟随后到达，claimCompletion 仍会正常提醒一次。
                    val rest = restored.rest
                    scope.launch {
                        restRecordDao.markCountdownCompleted(rest.recordId, rest.endAtWall)
                    }
                }
            }
            TimerPhase.Idle -> alarmScheduler.cancel()
        }
    }

    // ------------------------------------------------------------- user actions

    /**
     * 开始一次休息。正在休息（或暂离）时只有 replace=true（界面已确认）才会替换。
     * 训练组间休息通过 sessionId / workoutSetId 与训练关联。
     */
    fun startRest(
        presetId: Long?,
        presetName: String,
        durationMillis: Long,
        replace: Boolean,
        sessionId: String? = null,
        workoutSetId: String? = null,
        autoStartNextSet: Boolean = false,
    ) {
        val nowWall = System.currentTimeMillis()
        val nowElapsed = SystemClock.elapsedRealtime()

        val recordId = UUID.randomUUID().toString()
        val rest = ActiveRest(
            recordId = recordId,
            presetId = presetId,
            presetName = presetName,
            targetDurationMillis = durationMillis,
            adjustmentMillis = 0L,
            startedAtWall = nowWall,
            startedAtElapsed = nowElapsed,
            endAtWall = nowWall + durationMillis,
            endAtElapsed = nowElapsed + durationMillis,
            alerted = false,
            sessionId = sessionId,
            workoutSetId = workoutSetId,
            autoStartNextSet = autoStartNextSet,
        )

        // 先切到新休息并落盘，再撤掉上一轮残留的“休息已结束”提醒；
        // 与到点回调/通知发布共用 reminderLock，避免旧提醒在换轮瞬间回弹。
        val current = synchronized(reminderLock) {
            val phaseNow = _phase.value
            if ((phaseNow is TimerPhase.Running || phaseNow is TimerPhase.Paused) && !replace) {
                return
            }
            autoSwitchedRecordId = null
            _phase.value = TimerPhase.Running(rest)
            stateStore.saveRunning(rest)
            notifications.clearCompleted()
            phaseNow
        }

        when (current) {
            is TimerPhase.Running ->
                dismissEarly(current.rest, nowWall, RestEndReason.REPLACED)
            is TimerPhase.Finished ->
                dismissCompleted(current.rest, nowWall)
            is TimerPhase.Paused ->
                dismissEarly(current.rest, nowWall, RestEndReason.REPLACED)
            TimerPhase.Idle -> Unit
        }

        Log.i(
            TAG,
            "start rest record=$recordId preset=$presetName " +
                "durationMs=$durationMillis session=$sessionId set=$workoutSetId"
        )

        scope.launch {
            restRecordDao.insert(
                RestRecordEntity(
                    id = recordId,
                    sessionId = sessionId,
                    workoutSetId = workoutSetId,
                    presetId = presetId,
                    presetNameSnapshot = presetName,
                    targetDurationMillis = durationMillis,
                    adjustmentMillis = 0L,
                    countdownStartedAt = nowWall,
                    plannedEndAt = nowWall + durationMillis,
                    countdownEndedAt = null,
                    dismissedAt = null,
                    endReason = null,
                    nextSetStartedAt = null,
                    autoStartNextSet = autoStartNextSet,
                    autoSwitchedAt = null,
                )
            )
        }

        alarmScheduler.schedule(rest)
        RestTimerService.start(context)
    }

    /** 使用当前预设再休息一次（保留刚才使用的名称与时长）。 */
    fun repeatLast() {
        val finished = _phase.value as? TimerPhase.Finished ?: return
        if (finished.rest.isWorkoutRest) return
        startRest(
            presetId = finished.rest.presetId,
            presetName = finished.rest.presetName,
            durationMillis = finished.rest.targetDurationMillis,
            replace = true,
        )
    }

    fun addTime(millis: Long = 30_000L) {
        val running = _phase.value as? TimerPhase.Running ?: return
        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed >= running.rest.endAtElapsed) {
            scope.launch {
                checkCompletion(
                    expectedRecordId = running.rest.recordId,
                    expectedEndAtElapsed = running.rest.endAtElapsed,
                )
            }
            return
        }

        val updated = running.rest.copy(
            adjustmentMillis = running.rest.adjustmentMillis + millis,
            endAtWall = running.rest.endAtWall + millis,
            endAtElapsed = running.rest.endAtElapsed + millis,
        )
        _phase.value = TimerPhase.Running(updated)
        stateStore.saveRunning(updated)
        alarmScheduler.schedule(updated)
        Log.i(TAG, "add time +$millis -> adjustment=${updated.adjustmentMillis}")
        scope.launch {
            restRecordDao.updateAdjustment(
                id = updated.recordId,
                adjustmentMillis = updated.adjustmentMillis,
                plannedEndAt = updated.endAtWall,
            )
        }
    }

    /** 用户结束休息（倒计时中、暂离或已完成状态都适用）。 */
    fun endRest(reason: RestEndReason = RestEndReason.USER_ENDED) {
        val nowWall = System.currentTimeMillis()
        val current = synchronized(reminderLock) {
            val phaseNow = _phase.value
            autoSwitchedRecordId = null
            _phase.value = TimerPhase.Idle
            stateStore.clear()
            notifications.clearCompleted()
            phaseNow
        }
        alarmScheduler.cancel()
        when (current) {
            is TimerPhase.Running ->
                dismissEarly(current.rest, nowWall, reason)
            is TimerPhase.Finished ->
                dismissCompleted(current.rest, nowWall)
            is TimerPhase.Paused ->
                dismissEarly(current.rest, nowWall, reason)
            TimerPhase.Idle -> Unit
        }
        RestTimerService.stop(context)
        Log.i(TAG, "end rest -> idle reason=${reason.dbValue}")
    }

    /**
     * 训练暂离时冻结休息：记录剩余时间、取消闹钟并停止前台服务。
     * 恢复时从冻结的剩余时间重新开始，不会触发过期提醒。
     */
    fun pauseRest(): Boolean {
        val running = _phase.value as? TimerPhase.Running ?: return false
        val nowElapsed = SystemClock.elapsedRealtime()
        val remaining = running.rest.endAtElapsed - nowElapsed
        if (remaining <= 0L) {
            scope.launch {
                checkCompletion(
                    expectedRecordId = running.rest.recordId,
                    expectedEndAtElapsed = running.rest.endAtElapsed,
                )
            }
            return false
        }
        _phase.value = TimerPhase.Paused(running.rest, remaining)
        stateStore.savePaused(running.rest, remaining)
        alarmScheduler.cancel()
        RestTimerService.stop(context)
        Log.i(TAG, "rest paused remaining=$remaining")
        return true
    }

    fun resumeRest(): Boolean {
        val paused = _phase.value as? TimerPhase.Paused ?: return false
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val remaining = paused.remainingMillis.coerceAtLeast(0L)
        val newEndElapsed = nowElapsed + remaining
        val updated = paused.rest.copy(
            // 进度条只反映真正的倒计时时间，不把暂离时长算进去。
            startedAtElapsed = newEndElapsed - paused.rest.totalPlannedMillis,
            endAtWall = nowWall + remaining,
            endAtElapsed = newEndElapsed,
        )
        _phase.value = TimerPhase.Running(updated)
        stateStore.saveRunning(updated)
        alarmScheduler.schedule(updated)
        RestTimerService.start(context)
        scope.launch {
            restRecordDao.updatePlannedEndAt(updated.recordId, updated.endAtWall)
        }
        Log.i(TAG, "rest resumed remaining=$remaining")
        return true
    }

    /** 撤销“完成本组”时丢弃由它启动的休息，不写结束原因（记录会被删除）。 */
    fun discardRest(recordId: String): Boolean {
        synchronized(reminderLock) {
            val current = currentRest() ?: return false
            if (current.recordId != recordId) return false
            autoSwitchedRecordId = null
            _phase.value = TimerPhase.Idle
            stateStore.clear()
            notifications.clearCompleted()
        }
        alarmScheduler.cancel()
        RestTimerService.stop(context)
        Log.i(TAG, "rest discarded record=$recordId")
        return true
    }

    fun currentRest(): ActiveRest? = when (val current = _phase.value) {
        is TimerPhase.Running -> current.rest
        is TimerPhase.Finished -> current.rest
        is TimerPhase.Paused -> current.rest
        TimerPhase.Idle -> null
    }

    /**
     * 自动模式切换后清除计时器的 Finished 状态，避免训练结束后独立计时器
     * 还残留一条“休息已完成”。休息记录本身保留 auto_switched_at。
     */
    fun clearFinishedRest(recordId: String): Boolean {
        synchronized(reminderLock) {
            val current = _phase.value
            if (current !is TimerPhase.Finished || current.rest.recordId != recordId) {
                return false
            }
            // 自动模式在后台仍保留“已进入下一组”完成通知，因此这里不撤完成通知。
            autoSwitchedRecordId = recordId
            _phase.value = TimerPhase.Idle
            stateStore.clear()
        }
        alarmScheduler.cancel()
        RestTimerService.stop(context)
        Log.i(TAG, "finished rest cleared after auto switch record=$recordId")
        return true
    }

    fun isAutoNextSetEnabled(): Boolean = stateStore.isAutoNextSetEnabled()

    fun setAutoNextSet(enabled: Boolean) = stateStore.setAutoNextSet(enabled)

    fun setSoundEnabled(enabled: Boolean) {
        _soundEnabled.value = enabled
        stateStore.setSoundEnabled(enabled)
    }

    fun setKeyHapticsEnabled(enabled: Boolean) {
        _keyHapticsEnabled.value = enabled
        stateStore.setKeyHapticsEnabled(enabled)
    }

    fun setTimerPageVisible(visible: Boolean) {
        timerPageVisible = visible
    }

    fun setWorkoutRestVisible(visible: Boolean) {
        workoutRestVisible = visible
    }

    /**
     * 用户回到应用、开始下一组或开始新一轮时调用：
     * 只撤掉“休息已结束”通知并记录已查看，不改变计时阶段、超时显示或休息记录。
     * 重复调用安全。
     */
    fun clearCompletedReminder() {
        synchronized(reminderLock) {
            val finished = _phase.value as? TimerPhase.Finished
            if (finished != null) {
                stateStore.markCompletionViewed(finished.rest.recordId)
            }
            autoSwitchedRecordId = null
            notifications.clearCompleted()
        }
    }

    /** Activity 进入前台或收到新的打开 Intent 时调用。 */
    fun onAppForeground() {
        clearCompletedReminder()
    }

    // ------------------------------------------------------------- completion

    /**
     * 领取“倒计时到点”事件并播放一次提醒。三个入口（前台服务延时检查、
     * AlarmManager 广播、界面到 0 检查）共用这一个原子操作，保证只提醒一次。
     * 传入 expectedRecordId / expectedEndAtElapsed 后，迟到的旧回调会被拒绝。
     */
    suspend fun checkCompletion(
        expectedRecordId: String? = null,
        expectedEndAtElapsed: Long? = null,
    ): Boolean {
        val claimed = stateStore.claimCompletion(
            expectedRecordId = expectedRecordId,
            expectedEndAtElapsed = expectedEndAtElapsed,
        ) ?: return false
        Log.i(TAG, "completion claimed record=${claimed.recordId}")

        // 领取后再次确认当前仍是这次休息；如果用户恰好在到点瞬间
        // 结束了旧休息或开启了新一轮，不再播放旧提醒。
        // 进程在到点后才启动时，内存阶段可能已经是 restore() 得到的 Finished。
        val accepted = synchronized(reminderLock) {
            val current = _phase.value
            val sameRest = when (current) {
                is TimerPhase.Running -> current.rest.recordId == claimed.recordId
                is TimerPhase.Finished -> current.rest.recordId == claimed.recordId
                else -> false
            }
            if (sameRest) {
                _phase.value = TimerPhase.Finished(claimed)
                true
            } else {
                false
            }
        }
        if (!accepted) {
            synchronized(reminderLock) { notifications.clearCompleted() }
            Log.i(TAG, "completion ignored, rest changed record=${claimed.recordId}")
            return false
        }

        withContext(NonCancellable) {
            withContext(dbDispatcher) {
                restRecordDao.markCountdownCompleted(claimed.recordId, claimed.endAtWall)
            }
            RestAlertPlayer.play(context, _soundEnabled.value)
            synchronized(reminderLock) {
                val current = _phase.value
                val stillRelevant = (current is TimerPhase.Finished &&
                    current.rest.recordId == claimed.recordId) ||
                    autoSwitchedRecordId == claimed.recordId
                if (!stillRelevant) {
                    // 到点后用户已经结束或开始了新一轮，不留下旧结束通知。
                    notifications.clearCompleted()
                } else {
                    val shouldPost = CompletionNotificationPolicy.shouldPostCompleted(
                        isWorkoutRest = claimed.isWorkoutRest,
                        timerPageVisible = timerPageVisible,
                        workoutRestVisible = workoutRestVisible,
                    )
                    if (shouldPost) {
                        notifications.showCompleted(claimed)
                    } else {
                        // 用户正在前台看对应的休息页面：保留页面提示和声音/振动，
                        // 不留下结束通知。已到点（alerted）与已查看（completionViewed）分开记录。
                        stateStore.markCompletionViewed(claimed.recordId)
                        notifications.clearCompleted()
                        Log.i(
                            TAG,
                            "completion visible in foreground, notification skipped record=${claimed.recordId}",
                        )
                    }
                }
            }
        }
        return true
    }

    /** 服务被系统重建时，重新挂上闹钟。 */
    fun ensureAlarmScheduled() {
        val running = _phase.value as? TimerPhase.Running ?: return
        alarmScheduler.schedule(running.rest)
    }

    fun wasNotificationPermissionAsked(): Boolean =
        stateStore.wasNotificationPermissionAsked()

    fun markNotificationPermissionAsked() {
        stateStore.markNotificationPermissionAsked()
    }

    // --------------------------------------------------------------- db writes

    private fun dismissEarly(rest: ActiveRest, nowWall: Long, reason: RestEndReason) {
        scope.launch {
            restRecordDao.dismissEarly(rest.recordId, nowWall, reason.dbValue)
        }
    }

    private fun dismissCompleted(rest: ActiveRest, nowWall: Long) {
        scope.launch {
            restRecordDao.dismissCompleted(
                id = rest.recordId,
                dismissedAt = nowWall,
                endedAt = rest.endAtWall,
            )
        }
    }

    companion object {
        private const val TAG = "FitRestTimer"
    }
}
