package com.fitrest.timer.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fitrest.timer.FitRestApp
import com.fitrest.timer.alarm.RestAlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 精确闹钟到点广播。即使应用进程已被系统回收，系统也会拉起进程并投递此广播，
 * 从而在锁屏/Doze 下完成提醒。
 */
class RestAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        Log.i(TAG, "alarm broadcast received")
        val pendingResult = goAsync()
        val app = context.applicationContext as FitRestApp
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val recordId = intent.getStringExtra(RestAlarmScheduler.EXTRA_RECORD_ID)
                val endAtElapsed = intent
                    .getLongExtra(RestAlarmScheduler.EXTRA_END_AT_ELAPSED, -1L)
                    .takeIf { it >= 0L }
                val claimed = app.timerRepository.checkCompletion(
                    expectedRecordId = recordId,
                    expectedEndAtElapsed = endAtElapsed,
                )
                Log.i(TAG, "alarm completion claimed=$claimed")
                if (!claimed) {
                    // 闹钟提前到达（例如系统时间被修改）或状态已变化：
                    // 若仍在休息，按当前结束时间重新挂一次。
                    app.timerRepository.ensureAlarmScheduled()
                }
                // 让短提示音播放完、数据库写入完成后再释放广播。
                delay(1_500L)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "FitRestTimer"
    }
}
