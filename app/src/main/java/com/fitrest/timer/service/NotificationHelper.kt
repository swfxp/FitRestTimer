package com.fitrest.timer.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fitrest.timer.R
import com.fitrest.timer.domain.RestModePolicy
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.ui.MainActivity

class NotificationHelper(private val context: Context) {

    private val notificationManager =
        context.getSystemService(NotificationManager::class.java)
    private val compat = NotificationManagerCompat.from(context)

    fun createChannels() {
        val running = NotificationChannel(
            CHANNEL_RUNNING,
            context.getString(R.string.channel_rest_running_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_rest_running_desc)
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        // 提醒音和震动由应用自己播放，因此通知渠道保持静音；
        // 这样“关闭提示音”开关才能真正生效，也避免系统再响一次。
        val completed = NotificationChannel(
            CHANNEL_COMPLETED,
            context.getString(R.string.channel_rest_done_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_rest_done_desc)
            setShowBadge(true)
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        notificationManager.createNotificationChannels(listOf(running, completed))
    }

    /**
     * 休息进行中的常驻通知。倒计时交给系统 Chronometer 显示，
     * 不依赖应用逐秒刷新；服务只在开始、＋30 秒等状态变化时重建通知。
     */
    fun buildOngoing(rest: ActiveRest): Notification =
        NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                context.getString(R.string.notif_running_title, rest.presetName)
            )
            .setContentText(context.getString(R.string.notif_running_text))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(rest.endAtWall)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(
                0,
                context.getString(R.string.notif_add_time),
                servicePendingIntent(RestTimerService.ACTION_ADD_TIME),
            )
            .addAction(
                0,
                context.getString(R.string.notif_end_rest),
                servicePendingIntent(RestTimerService.ACTION_END),
            )
            .build()

    /** 前台服务在“没有进行中休息”的极短过渡期使用的通知。 */
    fun buildTransient(): Notification =
        NotificationCompat.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notif_running_text))
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

    fun showCompleted(rest: ActiveRest) {
        if (!compat.areNotificationsEnabled()) return
        val autoNextSet = RestModePolicy.shouldAutoSwitch(rest)
        val title = if (autoNextSet) {
            context.getString(R.string.notif_next_set_title)
        } else {
            context.getString(R.string.notif_done_title)
        }
        val text = if (autoNextSet) {
            context.getString(R.string.notif_next_set_text, rest.presetName)
        } else {
            context.getString(R.string.notif_done_text, rest.presetName)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETED)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
        try {
            // 先取消旧通知再发新的，避免 setOnlyAlertOnce 让第二次完成提醒
            // 只是静默更新而不重新弹出。
            compat.cancel(NOTIFICATION_ID_COMPLETED)
            compat.notify(NOTIFICATION_ID_COMPLETED, notification)
            Log.i(TAG, "completion notification posted for ${rest.presetName}")
        } catch (_: SecurityException) {
            Log.w(TAG, "completion notification blocked by permission")
        }
    }

    /**
     * 定向撤掉“休息已结束”通知（只撤完成通知 ID，不影响前台计时通知）。
     * 用户回到应用、开始下一组或开始新一轮时调用，重复调用安全。
     */
    fun clearCompleted() {
        try {
            compat.cancel(NOTIFICATION_ID_COMPLETED)
            Log.i(TAG, "completion notification cleared")
        } catch (_: SecurityException) {
            Log.w(TAG, "clear completion notification blocked")
        }
    }

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            context,
            REQUEST_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun servicePendingIntent(action: String): PendingIntent =
        PendingIntent.getService(
            context,
            action.hashCode(),
            Intent(context, RestTimerService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    companion object {
        private const val TAG = "FitRestTimer"

        const val CHANNEL_RUNNING = "rest_running"
        const val CHANNEL_COMPLETED = "rest_completed"

        const val NOTIFICATION_ID_ONGOING = 1001
        const val NOTIFICATION_ID_COMPLETED = 1002

        private const val REQUEST_OPEN_APP = 5001
    }
}
