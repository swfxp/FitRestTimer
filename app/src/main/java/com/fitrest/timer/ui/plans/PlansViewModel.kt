package com.fitrest.timer.ui.plans

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitrest.timer.FitRestApp
import com.fitrest.timer.data.db.dao.PlanItemView
import com.fitrest.timer.data.db.entity.PlanEntity
import com.fitrest.timer.data.repository.PlanItemDraft
import com.fitrest.timer.data.repository.PlanRepository
import com.fitrest.timer.data.repository.TimerRepository
import com.fitrest.timer.data.repository.WorkoutHistoryRepository
import com.fitrest.timer.data.repository.WorkoutRepository
import com.fitrest.timer.domain.model.WorkoutHistoryDetail
import com.fitrest.timer.domain.model.WorkoutHistoryEntry
import com.fitrest.timer.domain.model.WorkoutPhase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PlansViewModel(
    private val planRepository: PlanRepository,
    private val workoutRepository: WorkoutRepository,
    private val timerRepository: TimerRepository,
    private val historyRepository: WorkoutHistoryRepository,
) : ViewModel() {

    val plans: StateFlow<List<PlanEntity>> = planRepository.plans.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val itemCounts: StateFlow<Map<String, Int>> = planRepository.itemCounts.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyMap(),
    )

    private val _editorPlanId = MutableStateFlow<String?>(null)
    val editorPlanId: StateFlow<String?> = _editorPlanId.asStateFlow()

    val editorPlan: StateFlow<PlanEntity?> = _editorPlanId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(null)
            } else {
                flow<PlanEntity?> {
                    // 先发 loading 占位，避免切换计划时短暂显示上一个计划。
                    emit(null)
                    emitAll(planRepository.observePlan(id))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val editorItems: StateFlow<List<PlanItemView>?> = _editorPlanId
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(null)
            } else {
                flow<List<PlanItemView>?> {
                    // null 表示还在加载；空列表才代表“没有动作”。
                    emit(null)
                    emitAll(planRepository.observeItemViews(id))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val runtime = workoutRepository.runtime
    val session = workoutRepository.session
    val workoutItems = workoutRepository.items
    val summary = workoutRepository.summary
    val loading = workoutRepository.loading
    val timerPhase = timerRepository.phase

    /**
     * null 表示历史记录还在读取；空列表才表示“确实没有记录”，
     * 避免打开记录页时先闪一下空状态。
     */
    val historyEntries: StateFlow<List<WorkoutHistoryEntry>?> = historyRepository
        .observeHistory()
        .stateIn<List<WorkoutHistoryEntry>?>(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            null,
        )

    private val _historyRoute = MutableStateFlow<HistoryRoute?>(null)
    val historyRoute: StateFlow<HistoryRoute?> = _historyRoute.asStateFlow()

    val historyDetail: StateFlow<WorkoutHistoryDetail?> = _historyRoute
        .map { route -> (route as? HistoryRoute.Detail)?.entry?.sessionId }
        .distinctUntilChanged()
        .flatMapLatest { sessionId ->
            if (sessionId == null) {
                flowOf(null)
            } else {
                flow<WorkoutHistoryDetail?> {
                    // 先发加载占位，避免显示上一条记录。
                    emit(null)
                    emitAll(historyRepository.observeDetail(sessionId))
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    // -------------------------------------------------------------- plan CRUD

    fun openEditor(planId: String) {
        _editorPlanId.value = planId
    }

    fun closeEditor() {
        _editorPlanId.value = null
    }

    fun createPlan(name: String) = launchAction {
        val id = planRepository.createPlan(name)
        if (id == null) {
            emit("计划名称不能为空，最多 30 个字")
        } else {
            _editorPlanId.value = id
        }
    }

    fun renamePlan(planId: String, name: String) = launchAction {
        if (!planRepository.renamePlan(planId, name)) {
            emit("计划名称不能为空，最多 30 个字")
        }
    }

    fun copyPlan(planId: String) = launchAction {
        if (planRepository.copyPlan(planId) == null) {
            emit("复制计划失败")
        } else {
            emit("已复制计划")
        }
    }

    fun deletePlan(planId: String) = launchAction {
        planRepository.deletePlan(planId)
        if (_editorPlanId.value == planId) _editorPlanId.value = null
        emit("已删除计划")
    }

    fun saveItem(planId: String, itemId: String?, draft: PlanItemDraft) = launchAction {
        if (!planRepository.saveItem(planId, itemId, draft)) {
            emit("保存失败，请检查输入")
        }
    }

    fun deleteItem(planId: String, itemId: String) = launchAction {
        planRepository.deleteItem(planId, itemId)
    }

    fun moveItem(planId: String, itemId: String, direction: Int) = launchAction {
        planRepository.moveItem(planId, itemId, direction)
    }

    // ------------------------------------------------------------- history

    fun openHistory() {
        _historyRoute.value = HistoryRoute.List
    }

    fun openHistoryDetail(entry: WorkoutHistoryEntry, fromList: Boolean) {
        _historyRoute.value = HistoryRoute.Detail(entry = entry, fromList = fromList)
    }

    fun historyBack() {
        val route = _historyRoute.value ?: return
        _historyRoute.value = if (route is HistoryRoute.Detail && route.fromList) {
            HistoryRoute.List
        } else {
            null
        }
    }

    // -------------------------------------------------------------- workout

    fun startWorkout(planId: String) = launchAction {
        if (workoutRepository.startWorkout(planId)) {
            _editorPlanId.value = null
        } else {
            emit("无法开始训练：计划为空、数据不完整，或已有训练进行中")
        }
    }

    fun completeSet() = launchAction {
        if (!workoutRepository.completeCurrentSet()) {
            emit("当前无法完成本组")
        }
    }

    fun startNextSet() = launchAction {
        if (!workoutRepository.startNextSet()) {
            emit("当前无法开始下一组")
        }
    }

    fun startPreparedItem() = launchAction {
        if (!workoutRepository.startPreparedItem()) {
            emit("当前无法开始动作")
        }
    }

    fun addTime() = launchAction {
        timerRepository.addTime()
    }

    fun pauseWorkout() = launchAction {
        if (!workoutRepository.pauseWorkout()) {
            emit("当前无法暂离")
        }
    }

    fun resumeWorkout() = launchAction {
        if (!workoutRepository.resumeWorkout()) {
            emit("当前无法继续训练")
        }
    }

    fun skipItem(itemId: String) = launchAction {
        if (!workoutRepository.skipItem(itemId)) {
            emit("当前无法跳过该动作")
        }
    }

    fun unskipItem(itemId: String) = launchAction {
        if (!workoutRepository.unskipItem(itemId)) {
            emit("当前无法恢复该动作")
        }
    }

    fun switchToItem(itemId: String) = launchAction {
        if (!workoutRepository.switchToItem(itemId)) {
            emit("当前无法切换到该动作")
        }
    }

    fun reorderWorkoutItem(itemId: String, direction: Int) = launchAction {
        workoutRepository.reorderItem(itemId, direction)
    }

    fun undoLastSet() = launchAction {
        if (!workoutRepository.undoLastSet()) {
            emit("没有可撤销的完成记录")
        }
    }

    fun endWorkoutEarly() = launchAction {
        if (!workoutRepository.endWorkoutEarly()) {
            emit("当前无法结束训练")
        }
    }

    fun dismissSummary() = workoutRepository.dismissSummary()

    fun reopenItem(itemId: String) = launchAction {
        if (!workoutRepository.reopenItem(itemId)) {
            emit("无法继续该动作")
        }
    }

    fun hasActiveRest(): Boolean = timerRepository.currentRest() != null

    fun isWorkoutActive(): Boolean = runtime.value.phase != WorkoutPhase.IDLE

    fun setWorkoutRestVisible(visible: Boolean) = timerRepository.setWorkoutRestVisible(visible)

    fun clearCompletedReminder() = timerRepository.clearCompletedReminder()

    // -------------------------------------------------------------- helpers

    private fun launchAction(block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            try {
                block()
            } catch (t: Throwable) {
                emit("操作失败：${t.message ?: "未知错误"}")
            } finally {
                _busy.value = false
            }
        }
    }

    private fun emit(text: String) {
        _messages.tryEmit(text)
    }

    companion object {
        fun factory(app: FitRestApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PlansViewModel(
                    planRepository = app.planRepository,
                    workoutRepository = app.workoutRepository,
                    timerRepository = app.timerRepository,
                    historyRepository = app.workoutHistoryRepository,
                )
            }
        }
    }
}

/** 计划页内部的训练记录导航。 */
sealed interface HistoryRoute {
    data object List : HistoryRoute

    data class Detail(
        val entry: WorkoutHistoryEntry,
        /** 从记录列表进入时返回列表；从首页“上次训练”进入时返回计划首页。 */
        val fromList: Boolean,
    ) : HistoryRoute
}
