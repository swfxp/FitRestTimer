package com.fitrest.timer.ui.timer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitrest.timer.FitRestApp
import com.fitrest.timer.data.db.entity.PresetEntity
import com.fitrest.timer.data.prefs.TimerStateStore
import com.fitrest.timer.data.repository.PresetRepository
import com.fitrest.timer.data.repository.TimerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class TimerViewModel(
    private val timerRepository: TimerRepository,
    private val presetRepository: PresetRepository,
    private val stateStore: TimerStateStore,
) : ViewModel() {

    val phase = timerRepository.phase
    val soundEnabled = timerRepository.soundEnabled
    val keyHapticsEnabled = timerRepository.keyHapticsEnabled

    private val _autoNextSet = MutableStateFlow(timerRepository.isAutoNextSetEnabled())
    val autoNextSet: StateFlow<Boolean> = _autoNextSet.asStateFlow()

    private val _followSystemDarkMode = MutableStateFlow(stateStore.isFollowSystemDarkMode())
    val followSystemDarkMode: StateFlow<Boolean> = _followSystemDarkMode.asStateFlow()

    val presets: StateFlow<List<PresetEntity>> = presetRepository.presets.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun start(preset: PresetEntity) {
        timerRepository.startRest(
            presetId = preset.id,
            presetName = preset.name,
            durationMillis = preset.durationSeconds * 1000L,
            replace = false,
        )
    }

    fun replace(preset: PresetEntity) {
        timerRepository.startRest(
            presetId = preset.id,
            presetName = preset.name,
            durationMillis = preset.durationSeconds * 1000L,
            replace = true,
        )
    }

    fun addTime() = timerRepository.addTime()

    fun endRest() = timerRepository.endRest()

    fun resumeRest() = timerRepository.resumeRest()

    fun repeatLast() = timerRepository.repeatLast()

    fun setSoundEnabled(enabled: Boolean) = timerRepository.setSoundEnabled(enabled)

    fun setKeyHapticsEnabled(enabled: Boolean) = timerRepository.setKeyHapticsEnabled(enabled)

    fun setTimerPageVisible(visible: Boolean) = timerRepository.setTimerPageVisible(visible)

    fun clearCompletedReminder() = timerRepository.clearCompletedReminder()

    fun setAutoNextSet(enabled: Boolean) {
        timerRepository.setAutoNextSet(enabled)
        _autoNextSet.value = enabled
    }

    fun setFollowSystemDarkMode(enabled: Boolean) {
        stateStore.setFollowSystemDarkMode(enabled)
        _followSystemDarkMode.value = enabled
    }

    fun updatePreset(id: Long, name: String, durationSeconds: Int) {
        viewModelScope.launch {
            presetRepository.update(id, name, durationSeconds)
        }
    }

    /** 前台界面的兜底检查；与服务、闹钟共用原子领取逻辑。 */
    fun checkCompletion(
        expectedRecordId: String? = null,
        expectedEndAtElapsed: Long? = null,
    ) {
        viewModelScope.launch {
            timerRepository.checkCompletion(expectedRecordId, expectedEndAtElapsed)
        }
    }

    fun rescheduleAlarm() = timerRepository.ensureAlarmScheduled()

    fun wasNotificationPermissionAsked(): Boolean =
        stateStore.wasNotificationPermissionAsked()

    fun markNotificationPermissionAsked() =
        stateStore.markNotificationPermissionAsked()

    fun wasExactAlarmPermissionAsked(): Boolean =
        stateStore.wasExactAlarmPermissionAsked()

    fun markExactAlarmPermissionAsked() =
        stateStore.markExactAlarmPermissionAsked()

    fun wasBackgroundGuideShown(): Boolean =
        stateStore.wasBackgroundGuideShown()

    fun markBackgroundGuideShown() =
        stateStore.markBackgroundGuideShown()

    companion object {
        fun factory(app: FitRestApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TimerViewModel(
                    timerRepository = app.timerRepository,
                    presetRepository = app.presetRepository,
                    stateStore = app.timerStateStore,
                )
            }
        }
    }
}
