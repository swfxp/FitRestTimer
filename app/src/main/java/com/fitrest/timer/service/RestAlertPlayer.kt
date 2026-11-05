package com.fitrest.timer.service

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/**
 * 到点提醒：震动 + 可关闭的短提示音。
 * 由 TimerRepository 的原子领取逻辑保证每次休息只调用一次。
 */
object RestAlertPlayer {

    fun play(context: Context, soundEnabled: Boolean) {
        vibrate(context)
        if (soundEnabled) {
            beep()
        }
    }

    private fun vibrate(context: Context) {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        if (vibrator == null || !vibrator.hasVibrator()) return
        try {
            vibrator.vibrate(
                VibrationEffect.createWaveform(longArrayOf(0L, 400L, 180L, 400L), -1)
            )
            Log.i(TAG, "alert vibration played")
        } catch (_: Exception) {
            // 某些设备/省电模式下震动可能被系统拒绝，不影响计时。
            Log.w(TAG, "alert vibration failed")
        }
    }

    private fun beep() {
        try {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 300)
            Log.i(TAG, "alert beep played")
            Handler(Looper.getMainLooper()).postDelayed(
                {
                    try {
                        tone.release()
                    } catch (_: Exception) {
                        // ignore
                    }
                },
                900L,
            )
        } catch (_: Exception) {
            // 音频设备不可用时静默失败。
            Log.w(TAG, "alert beep failed")
        }
    }

    private const val TAG = "FitRestTimer"
}
