package com.fitrest.timer.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.fitrest.timer.FitRestApp
import com.fitrest.timer.data.repository.TimerRepository
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.domain.model.TimerPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 休息期间的常驻前台服务：
 * - 常驻通知使用系统 Chronometer 显示倒计时；
 * - 持有 PARTIAL_WAKE_LOCK，保证屏幕熄灭/Doze 时进程内的到点检查仍能执行；
 * - 进程被杀后由 START_STICKY 重建，状态从 SharedPreferences 恢复。
 *
 * 精确到点唤醒仍由 AlarmManager 作为第二重保障，见 RestAlarmReceiver。
 */
class RestTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: TimerRepository
    private lateinit var notifications: NotificationHelper
    private var endCheckJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as FitRestApp
        repository = app.timerRepository
        notifications = app.notificationHelper
        Log.i(TAG, "service created")

        // drop(1)：初始状态由 onStartCommand 处理；这里只响应运行期间的变化。
        scope.launch {
            repository.phase.drop(1).collect { phase ->
                when (phase) {
                    is TimerPhase.Running -> {
                        ensureForeground(phase.rest)
                        scheduleEndCheck(phase.rest)
                        acquireWakeLock()
                    }
                    is TimerPhase.Finished,
                    is TimerPhase.Paused,
                    TimerPhase.Idle -> {
                        stopRestArtifacts()
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i(TAG, "onStartCommand action=${intent?.action}")

        // 先满足 startForegroundService 的 5 秒限制。
        ensureForegroundFromCurrentState()

        when (intent?.action) {
            ACTION_ADD_TIME -> repository.addTime(30_000L)
            ACTION_END -> {
                repository.endRest()
                return START_NOT_STICKY
            }
            ACTION_CHECK -> scope.launch {
                val running = repository.phase.value as? TimerPhase.Running
                if (running != null) {
                    repository.checkCompletion(
                        expectedRecordId = running.rest.recordId,
                        expectedEndAtElapsed = running.rest.endAtElapsed,
                    )
                } else {
                    repository.checkCompletion()
                }
            }
            else -> Unit
        }

        when (val phase = repository.phase.value) {
            is TimerPhase.Running -> {
                scheduleEndCheck(phase.rest)
                acquireWakeLock()
                // 进程重建后重新挂上闹钟。
                repository.ensureAlarmScheduled()
            }
            is TimerPhase.Finished -> {
                stopRestArtifacts()
                scope.launch {
                    if (!repository.checkCompletion()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
            is TimerPhase.Paused, TimerPhase.Idle -> {
                stopRestArtifacts()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        Log.i(TAG, "service destroyed")
        stopRestArtifacts()
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureForegroundFromCurrentState() {
        val phase = repository.phase.value
        val notification = when (phase) {
            is TimerPhase.Running -> notifications.buildOngoing(phase.rest)
            else -> notifications.buildTransient()
        }
        startForegroundCompat(notification)
    }

    private fun ensureForeground(rest: ActiveRest) {
        startForegroundCompat(notifications.buildOngoing(rest))
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.NOTIFICATION_ID_ONGOING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NotificationHelper.NOTIFICATION_ID_ONGOING, notification)
        }
    }

    private fun scheduleEndCheck(rest: ActiveRest) {
        endCheckJob?.cancel()
        endCheckJob = scope.launch {
            val remaining = rest.endAtElapsed - SystemClock.elapsedRealtime()
            if (remaining > 0L) delay(remaining + 80L)
            repository.checkCompletion(
                expectedRecordId = rest.recordId,
                expectedEndAtElapsed = rest.endAtElapsed,
            )
        }
    }

    /**
     * 屏幕熄灭后 CPU 可能进入休眠，单靠前台服务的 delay 不保证执行。
     * 在休息期间持有 Partial WakeLock，使进程内的到点检查可靠触发；
     * 最长 4 小时（预设上限 99:59，足够覆盖多次 ＋30 秒）。
     */
    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val powerManager = getSystemService(PowerManager::class.java)
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "FitRestTimer:rest",
            ).apply {
                setReferenceCounted(false)
            }
        }
        val lock = wakeLock ?: return
        if (!lock.isHeld) {
            lock.acquire(WAKE_LOCK_TIMEOUT_MS)
            Log.i(TAG, "wake lock acquired")
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            if (lock.isHeld) {
                lock.release()
                Log.i(TAG, "wake lock released")
            }
        }
        wakeLock = null
    }

    private fun stopRestArtifacts() {
        endCheckJob?.cancel()
        endCheckJob = null
        releaseWakeLock()
    }

    companion object {
        private const val TAG = "FitRestTimer"
        private const val WAKE_LOCK_TIMEOUT_MS = 4 * 60 * 60 * 1000L

        const val ACTION_START = "com.fitrest.timer.action.START"
        const val ACTION_ADD_TIME = "com.fitrest.timer.action.ADD_TIME"
        const val ACTION_END = "com.fitrest.timer.action.END"
        const val ACTION_CHECK = "com.fitrest.timer.action.CHECK"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, RestTimerService::class.java).setAction(ACTION_START),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RestTimerService::class.java))
        }
    }
}
