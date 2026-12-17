package com.fitrest.timer.data.prefs

import android.annotation.SuppressLint
import android.content.Context
import android.os.SystemClock
import com.fitrest.timer.domain.CompletionPolicy
import com.fitrest.timer.domain.SettingsDefaultPolicy
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.domain.model.TimerPhase

/**
 * 当前休息状态的本地持久化。刻意使用 commit()：
 * 状态切换必须在下一次进程死亡前落盘，这是进程重建后恢复的基础。
 */
@SuppressLint("ApplySharedPref")
class TimerStateStore(context: Context) {

    private val timerPrefs =
        context.getSharedPreferences(PREFS_TIMER, Context.MODE_PRIVATE)
    private val appPrefs =
        context.getSharedPreferences(PREFS_APP, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- restore

    /**
     * 从磁盘恢复。
     *
     * 主基准是 elapsedRealtime（不受用户改系统时间影响）。
     * 若发现 endAtElapsed 远大于“本次开机以来经过的时间”，说明设备重启过，
     * 此时退化为墙钟判断；墙钟也认为已结束时直接进入 Finished。
     */
    fun restore(): TimerPhase = synchronized(LOCK) {
        val phase = timerPrefs.getString(KEY_PHASE, PHASE_IDLE)
        if (phase != PHASE_RUNNING && phase != PHASE_FINISHED && phase != PHASE_PAUSED) {
            return@synchronized TimerPhase.Idle
        }
        val rest = readActiveRest() ?: return@synchronized TimerPhase.Idle

        if (phase == PHASE_FINISHED) {
            return@synchronized TimerPhase.Finished(rest)
        }
        if (phase == PHASE_PAUSED) {
            val remaining = timerPrefs.getLong(KEY_PAUSED_REMAINING_MS, 0L)
                .coerceAtLeast(0L)
            return@synchronized TimerPhase.Paused(rest, remaining)
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val remainingElapsed = rest.endAtElapsed - nowElapsed
        val plausibleMax = rest.totalPlannedMillis + CompletionPolicy.REBOOT_TOLERANCE_MS

        when {
            remainingElapsed in 1L..plausibleMax -> TimerPhase.Running(rest)

            remainingElapsed > plausibleMax -> {
                // 设备重启过，elapsedRealtime 基准已失效，改用墙钟。
                val remainingWall = rest.endAtWall - nowWall
                if (remainingWall > 0) {
                    val newEndElapsed = nowElapsed + remainingWall
                    val adjusted = rest.copy(
                        startedAtElapsed = newEndElapsed - rest.totalPlannedMillis,
                        endAtElapsed = newEndElapsed,
                    )
                    persist(adjusted, PHASE_RUNNING)
                    TimerPhase.Running(adjusted)
                } else {
                    TimerPhase.Finished(rest)
                }
            }

            else -> TimerPhase.Finished(rest)
        }
    }

    // ------------------------------------------------------------------ write

    fun saveRunning(rest: ActiveRest) = synchronized(LOCK) {
        persist(rest, PHASE_RUNNING)
    }

    fun savePaused(rest: ActiveRest, remainingMillis: Long) = synchronized(LOCK) {
        persist(rest, PHASE_PAUSED, remainingMillis.coerceAtLeast(0L))
    }

    fun clear() = synchronized(LOCK) {
        timerPrefs.edit().clear().commit()
    }

    /**
     * 原子地领取“倒计时到点”事件：
     * - 只有 prefs 仍处于 RUNNING 且尚未提醒时才成功；
     * - 如果调用方带了 recordId / endAtElapsed，必须与当前休息一致，
     *   迟到的旧回调（加时、提前结束、换组后）不会领取新休息的到点事件；
     * - 成功时立刻写入 FINISHED + alerted，保证 AlarmManager、前台服务、
     *   界面定时检查三个来源中只有一个能播放提醒。
     */
    fun claimCompletion(
        nowElapsed: Long = SystemClock.elapsedRealtime(),
        nowWall: Long = System.currentTimeMillis(),
        expectedRecordId: String? = null,
        expectedEndAtElapsed: Long? = null,
    ): ActiveRest? = synchronized(LOCK) {
        if (timerPrefs.getString(KEY_PHASE, PHASE_IDLE) != PHASE_RUNNING) {
            return@synchronized null
        }
        val rest = readActiveRest() ?: return@synchronized null
        if (rest.alerted) return@synchronized null
        if (!CompletionPolicy.matchesExpected(rest, expectedRecordId, expectedEndAtElapsed)) {
            return@synchronized null
        }
        if (!CompletionPolicy.hasReached(rest, nowElapsed, nowWall)) {
            return@synchronized null
        }

        val finished = rest.copy(alerted = true, completionViewed = false)
        persist(finished, PHASE_FINISHED)
        finished
    }

    /**
     * 记录用户已经看到这次休息的结束提醒。只更新“已查看”标记，
     * 不改变超时显示或休息记录。
     *
     * 如果进程是在到点后才启动的（prefs 仍是 RUNNING，但时间已经到点），
     * 恢复页面会直接显示“休息已完成”；此时也把状态落为 FINISHED + 已查看，
     * 避免迟到的闹钟再次播放已查看的提醒。
     */
    fun markCompletionViewed(
        recordId: String? = null,
        nowElapsed: Long = SystemClock.elapsedRealtime(),
        nowWall: Long = System.currentTimeMillis(),
    ): ActiveRest? = synchronized(LOCK) {
        val phase = timerPrefs.getString(KEY_PHASE, PHASE_IDLE)
        val rest = readActiveRest() ?: return@synchronized null
        if (recordId != null && rest.recordId != recordId) return@synchronized null
        when (phase) {
            PHASE_FINISHED -> {
                if (rest.completionViewed) return@synchronized rest
                val updated = rest.copy(completionViewed = true)
                persist(updated, PHASE_FINISHED)
                updated
            }

            PHASE_RUNNING -> {
                if (!CompletionPolicy.hasReached(rest, nowElapsed, nowWall)) {
                    return@synchronized null
                }
                if (rest.completionViewed) return@synchronized rest
                val updated = rest.copy(completionViewed = true)
                persist(updated, PHASE_FINISHED)
                updated
            }

            else -> null
        }
    }

    // ------------------------------------------------------------------ sound

    fun isSoundEnabled(): Boolean = appPrefs.getBoolean(KEY_SOUND_ENABLED, true)

    fun setSoundEnabled(enabled: Boolean) {
        appPrefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply()
    }

    // ---------------------------------------------------------------- haptics

    fun isKeyHapticsEnabled(): Boolean =
        appPrefs.getBoolean(KEY_KEY_HAPTICS_ENABLED, true)

    fun setKeyHapticsEnabled(enabled: Boolean) {
        appPrefs.edit().putBoolean(KEY_KEY_HAPTICS_ENABLED, enabled).apply()
    }

    fun wasNotificationPermissionAsked(): Boolean =
        appPrefs.getBoolean(KEY_NOTIFICATION_ASKED, false)

    fun markNotificationPermissionAsked() {
        appPrefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply()
    }

    fun wasExactAlarmPermissionAsked(): Boolean =
        appPrefs.getBoolean(KEY_EXACT_ALARM_ASKED, false)

    fun markExactAlarmPermissionAsked() {
        appPrefs.edit().putBoolean(KEY_EXACT_ALARM_ASKED, true).apply()
    }

    fun wasBackgroundGuideShown(): Boolean =
        appPrefs.getBoolean(KEY_BACKGROUND_GUIDE_SHOWN, false)

    fun markBackgroundGuideShown() {
        appPrefs.edit().putBoolean(KEY_BACKGROUND_GUIDE_SHOWN, true).apply()
    }

    // ------------------------------------------------------- rest-end behavior

    /**
     * 休息到点后是否自动进入下一组。
     *
     * 项目里没有专门记录“首次安装/升级”的标记。这里用旧版本一定会写过的
     * 偏好键判断是否已有用户数据：
     * - 有任一旧键（通知权限询问、精确闹钟询问、后台引导、提示音开关），
     *   或计时器状态非空 → 视为升级用户，沿用旧行为“手动”；
     * - 都没有 → 视为新安装，默认“自动”。
     * 判断结果写入 settings_initialized，只执行一次。
     *
     * 注意：如果用户从某个从未写过这些键的旧版本直接升级，会被当作新安装。
     * 本项目现有 0.1.1/0.2.0 首次打开都会写后台引导或通知询问标记。
     */
    fun isAutoNextSetEnabled(): Boolean = synchronized(LOCK) {
        if (!appPrefs.getBoolean(KEY_SETTINGS_INITIALIZED, false)) {
            val hasLegacyData =
                appPrefs.contains(KEY_NOTIFICATION_ASKED) ||
                    appPrefs.contains(KEY_EXACT_ALARM_ASKED) ||
                    appPrefs.contains(KEY_BACKGROUND_GUIDE_SHOWN) ||
                    appPrefs.contains(KEY_SOUND_ENABLED) ||
                    timerPrefs.all.isNotEmpty()
            appPrefs.edit()
                .putBoolean(
                    KEY_REST_AUTO_NEXT_SET,
                    SettingsDefaultPolicy.autoNextSetForInstall(hasLegacyData),
                )
                .putBoolean(KEY_SETTINGS_INITIALIZED, true)
                .commit()
        }
        appPrefs.getBoolean(KEY_REST_AUTO_NEXT_SET, true)
    }

    fun setAutoNextSet(enabled: Boolean) {
        appPrefs.edit()
            .putBoolean(KEY_REST_AUTO_NEXT_SET, enabled)
            .putBoolean(KEY_SETTINGS_INITIALIZED, true)
            .apply()
    }

    // --------------------------------------------------------------- appearance

    fun isFollowSystemDarkMode(): Boolean =
        appPrefs.getBoolean(KEY_FOLLOW_SYSTEM_DARK_MODE, true)

    fun setFollowSystemDarkMode(enabled: Boolean) {
        appPrefs.edit()
            .putBoolean(KEY_FOLLOW_SYSTEM_DARK_MODE, enabled)
            .apply()
    }

    // ---------------------------------------------------------------- helpers

    private fun persist(
        rest: ActiveRest,
        phase: String,
        pausedRemainingMillis: Long? = null,
    ) {
        val editor = timerPrefs.edit()
            .putString(KEY_PHASE, phase)
            .putString(KEY_RECORD_ID, rest.recordId)
            .putLong(KEY_PRESET_ID, rest.presetId ?: NO_PRESET)
            .putString(KEY_PRESET_NAME, rest.presetName)
            .putLong(KEY_TARGET_MS, rest.targetDurationMillis)
            .putLong(KEY_ADJUSTMENT_MS, rest.adjustmentMillis)
            .putLong(KEY_STARTED_WALL, rest.startedAtWall)
            .putLong(KEY_STARTED_ELAPSED, rest.startedAtElapsed)
            .putLong(KEY_END_WALL, rest.endAtWall)
            .putLong(KEY_END_ELAPSED, rest.endAtElapsed)
            .putBoolean(KEY_ALERTED, rest.alerted)
            .putBoolean(KEY_COMPLETION_VIEWED, rest.completionViewed)
            .putString(KEY_SESSION_ID, rest.sessionId)
            .putString(KEY_WORKOUT_SET_ID, rest.workoutSetId)
            .putBoolean(KEY_AUTO_START_NEXT_SET, rest.autoStartNextSet)
        if (pausedRemainingMillis != null) {
            editor.putLong(KEY_PAUSED_REMAINING_MS, pausedRemainingMillis)
        }
        editor.commit()
    }

    private fun readActiveRest(): ActiveRest? {
        val recordId = timerPrefs.getString(KEY_RECORD_ID, null) ?: return null
        val presetId = timerPrefs.getLong(KEY_PRESET_ID, NO_PRESET)
        return ActiveRest(
            recordId = recordId,
            presetId = if (presetId == NO_PRESET) null else presetId,
            presetName = timerPrefs.getString(KEY_PRESET_NAME, "") ?: "",
            targetDurationMillis = timerPrefs.getLong(KEY_TARGET_MS, 0L),
            adjustmentMillis = timerPrefs.getLong(KEY_ADJUSTMENT_MS, 0L),
            startedAtWall = timerPrefs.getLong(KEY_STARTED_WALL, 0L),
            startedAtElapsed = timerPrefs.getLong(KEY_STARTED_ELAPSED, 0L),
            endAtWall = timerPrefs.getLong(KEY_END_WALL, 0L),
            endAtElapsed = timerPrefs.getLong(KEY_END_ELAPSED, 0L),
            alerted = timerPrefs.getBoolean(KEY_ALERTED, false),
            completionViewed = timerPrefs.getBoolean(KEY_COMPLETION_VIEWED, false),
            sessionId = timerPrefs.getString(KEY_SESSION_ID, null),
            workoutSetId = timerPrefs.getString(KEY_WORKOUT_SET_ID, null),
            autoStartNextSet = timerPrefs.getBoolean(KEY_AUTO_START_NEXT_SET, false),
        )
    }

    companion object {
        private const val PREFS_TIMER = "timer_state"
        private const val PREFS_APP = "app_prefs"

        private const val KEY_PHASE = "phase"
        private const val KEY_RECORD_ID = "record_id"
        private const val KEY_PRESET_ID = "preset_id"
        private const val KEY_PRESET_NAME = "preset_name"
        private const val KEY_TARGET_MS = "target_ms"
        private const val KEY_ADJUSTMENT_MS = "adjustment_ms"
        private const val KEY_STARTED_WALL = "started_wall"
        private const val KEY_STARTED_ELAPSED = "started_elapsed"
        private const val KEY_END_WALL = "end_wall"
        private const val KEY_END_ELAPSED = "end_elapsed"
        private const val KEY_ALERTED = "alerted"
        private const val KEY_COMPLETION_VIEWED = "completion_viewed"
        private const val KEY_PAUSED_REMAINING_MS = "paused_remaining_ms"
        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_WORKOUT_SET_ID = "workout_set_id"
        private const val KEY_AUTO_START_NEXT_SET = "auto_start_next_set"

        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_KEY_HAPTICS_ENABLED = "key_haptics_enabled"
        private const val KEY_NOTIFICATION_ASKED = "notification_asked"
        private const val KEY_EXACT_ALARM_ASKED = "exact_alarm_asked"
        private const val KEY_BACKGROUND_GUIDE_SHOWN = "background_guide_shown"
        private const val KEY_REST_AUTO_NEXT_SET = "rest_auto_next_set"
        private const val KEY_SETTINGS_INITIALIZED = "settings_initialized"
        private const val KEY_FOLLOW_SYSTEM_DARK_MODE = "follow_system_dark_mode"

        private const val PHASE_IDLE = "idle"
        private const val PHASE_RUNNING = "running"
        private const val PHASE_FINISHED = "finished"
        private const val PHASE_PAUSED = "paused"

        private const val NO_PRESET = -1L

        private val LOCK = Any()
    }
}
