package com.fitrest.timer.data.prefs

import android.annotation.SuppressLint
import android.content.Context
import com.fitrest.timer.domain.model.WorkoutPhase
import com.fitrest.timer.domain.model.WorkoutRuntime

/**
 * 训练执行进度（走到哪个动作/哪一组/是否暂离）的本地持久化。
 * 训练记录本身在 Room；这里只保存运行时指针，进程重建后用于恢复。
 */
@SuppressLint("ApplySharedPref")
class WorkoutStateStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): WorkoutRuntime = synchronized(LOCK) {
        val phase = prefs.getString(KEY_PHASE, null)
            ?.let { runCatching { WorkoutPhase.valueOf(it) }.getOrNull() }
            ?: WorkoutPhase.IDLE
        val sessionId = prefs.getString(KEY_SESSION_ID, null)
        if (phase == WorkoutPhase.IDLE || sessionId == null) {
            return@synchronized WorkoutRuntime()
        }
        val pausedFrom = prefs.getString(KEY_PAUSED_FROM, null)
            ?.let { runCatching { WorkoutPhase.valueOf(it) }.getOrNull() }
        WorkoutRuntime(
            phase = phase,
            sessionId = sessionId,
            currentItemId = prefs.getString(KEY_CURRENT_ITEM_ID, null),
            currentSetIndex = prefs.getInt(KEY_CURRENT_SET_INDEX, 1).coerceAtLeast(1),
            pausedFromPhase = pausedFrom,
            pausedAtWall = prefs.getLong(KEY_PAUSED_AT_WALL, 0L).takeIf { it > 0L },
            lastRestRecordId = prefs.getString(KEY_LAST_REST_RECORD_ID, null),
        )
    }

    fun save(runtime: WorkoutRuntime) = synchronized(LOCK) {
        prefs.edit()
            .putString(KEY_PHASE, runtime.phase.name)
            .putString(KEY_SESSION_ID, runtime.sessionId)
            .putString(KEY_CURRENT_ITEM_ID, runtime.currentItemId)
            .putInt(KEY_CURRENT_SET_INDEX, runtime.currentSetIndex)
            .putString(KEY_PAUSED_FROM, runtime.pausedFromPhase?.name)
            .putLong(KEY_PAUSED_AT_WALL, runtime.pausedAtWall ?: 0L)
            .putString(KEY_LAST_REST_RECORD_ID, runtime.lastRestRecordId)
            .commit()
    }

    fun clear() = synchronized(LOCK) {
        prefs.edit().clear().commit()
    }

    companion object {
        private const val PREFS = "workout_state"

        private const val KEY_PHASE = "phase"
        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_CURRENT_ITEM_ID = "current_item_id"
        private const val KEY_CURRENT_SET_INDEX = "current_set_index"
        private const val KEY_PAUSED_FROM = "paused_from"
        private const val KEY_PAUSED_AT_WALL = "paused_at_wall"
        private const val KEY_LAST_REST_RECORD_ID = "last_rest_record_id"

        private val LOCK = Any()
    }
}
