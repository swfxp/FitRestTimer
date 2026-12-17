package com.fitrest.timer.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.service.RestAlarmReceiver

/**
 * 精确闹钟是锁屏/Doze 下到点唤醒的主要保障；前台服务负责界面与进程存活。
 * Android 12+ 若用户未授予精确闹钟权限，退化为 setAndAllowWhileIdle（可能延迟）。
 */
class RestAlarmScheduler(context: Context) {

    private val appContext = context.applicationContext
    private val alarmManager = appContext.getSystemService(AlarmManager::class.java)

    fun schedule(rest: ActiveRest) {
        val pi = pendingIntent(rest)
        alarmManager.cancel(pi)

        val delay = (rest.endAtElapsed - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        val triggerAtWall = System.currentTimeMillis() + delay
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            alarmManager.canScheduleExactAlarms()
        Log.i(TAG, "schedule alarm exact=$canExact delayMs=$delay")

        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtWall,
                    pi,
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtWall,
                    pi,
                )
            }
        } catch (_: SecurityException) {
            // 权限在检查后被撤销等极端情况：退化为非精确闹钟，至少不会崩溃。
            Log.w(TAG, "exact alarm SecurityException, falling back to inexact")
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtWall, pi)
        }
    }

    fun cancel() {
        alarmManager.cancel(pendingIntent())
    }

    private fun pendingIntent(rest: ActiveRest? = null): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, RestAlarmReceiver::class.java)
                .setAction(ACTION_REST_ALARM)
                .apply {
                    if (rest != null) {
                        putExtra(EXTRA_RECORD_ID, rest.recordId)
                        putExtra(EXTRA_END_AT_ELAPSED, rest.endAtElapsed)
                    }
                },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        private const val TAG = "FitRestTimer"
        const val ACTION_REST_ALARM = "com.fitrest.timer.action.REST_ALARM"
        const val EXTRA_RECORD_ID = "record_id"
        const val EXTRA_END_AT_ELAPSED = "end_at_elapsed"
        private const val REQUEST_CODE = 4101
    }
}
