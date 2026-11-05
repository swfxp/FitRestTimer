package com.fitrest.timer.ui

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
        // 进程被系统重建后，如果休息仍在进行，重新拉起前台服务恢复通知与兜底检查。
        val repository = (application as FitRestApp).timerRepository
        if (repository.phase.value is TimerPhase.Running) {
            RestTimerService.start(this)
        }
    }
}
