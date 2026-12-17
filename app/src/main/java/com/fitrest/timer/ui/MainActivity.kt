package com.fitrest.timer.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fitrest.timer.FitRestApp
import com.fitrest.timer.domain.model.TimerPhase
import com.fitrest.timer.service.RestTimerService

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FitRestRoot(app = application as FitRestApp)
        }
    }

    override fun onStart() {
        super.onStart()
        val repository = (application as FitRestApp).timerRepository
        // 用户回到应用即视为已看到上一轮休息结束提醒：
        // 只撤掉完成通知，保留超时显示、训练记录和正在运行的计时通知。
        repository.onAppForeground()
        // 进程被系统重建后，如果休息仍在进行，重新拉起前台服务恢复通知与兜底检查。
        if (repository.phase.value is TimerPhase.Running) {
            RestTimerService.start(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // 已有 Activity 接收通知正文等新 Intent 时同样清理旧完成提醒。
        (application as FitRestApp).timerRepository.onAppForeground()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // 从通知栏、最近任务或其他窗口回到应用时，窗口重新获得焦点。
            (application as FitRestApp).timerRepository.onAppForeground()
        }
    }
}
