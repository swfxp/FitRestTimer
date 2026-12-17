package com.fitrest.timer.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitrest.timer.FitRestApp
import com.fitrest.timer.domain.model.WorkoutPhase
import com.fitrest.timer.ui.components.LocalKeyHapticsEnabled
import com.fitrest.timer.ui.plans.PlansScreen
import com.fitrest.timer.ui.plans.PlansViewModel
import com.fitrest.timer.ui.settings.SettingsScreen
import com.fitrest.timer.ui.theme.FitRestTheme
import com.fitrest.timer.ui.timer.TimerScreen
import com.fitrest.timer.ui.timer.TimerViewModel

@Composable
fun FitRestRoot(app: FitRestApp) {
    val timerViewModel: TimerViewModel = viewModel(factory = TimerViewModel.factory(app))
    val plansViewModel: PlansViewModel = viewModel(factory = PlansViewModel.factory(app))

    val workoutRuntime by plansViewModel.runtime.collectAsStateWithLifecycle()
    val workoutSession by plansViewModel.session.collectAsStateWithLifecycle()
    val workoutLoading by plansViewModel.loading.collectAsStateWithLifecycle()
    val autoNextSet by timerViewModel.autoNextSet.collectAsStateWithLifecycle()
    val soundEnabled by timerViewModel.soundEnabled.collectAsStateWithLifecycle()
    val keyHapticsEnabled by
        timerViewModel.keyHapticsEnabled.collectAsStateWithLifecycle()
    val followSystemDarkMode by
        timerViewModel.followSystemDarkMode.collectAsStateWithLifecycle()
    val workoutActive = workoutRuntime.phase != WorkoutPhase.IDLE

    // 冷启动时如果运行时状态已经是训练中，直接选中“计划”页，避免先闪一下计时器页。
    var selectedTab by rememberSaveable {
        mutableIntStateOf(if (workoutActive) 1 else 0)
    }
    var initialTabApplied by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var settingsReturnTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(workoutActive, workoutLoading) {
        if (!initialTabApplied && !workoutLoading) {
            if (workoutActive) selectedTab = 1
            initialTabApplied = true
        }
    }

    val darkTheme = followSystemDarkMode && isSystemInDarkTheme()

    FitRestTheme(darkTheme = darkTheme) {
        CompositionLocalProvider(LocalKeyHapticsEnabled provides keyHapticsEnabled) {
            val backgroundColor = MaterialTheme.colorScheme.background
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as? Activity)?.window
                    if (window != null) {
                        window.decorView.setBackgroundColor(backgroundColor.toArgb())
                        WindowCompat.getInsetsController(window, view).apply {
                            isAppearanceLightStatusBars = !darkTheme
                            isAppearanceLightNavigationBars = !darkTheme
                        }
                    }
                }
            }

            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                showSettings = false
                            },
                            icon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                            label = { Text("计时器") },
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                showSettings = false
                            },
                            icon = {
                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                            },
                            label = { Text("计划") },
                        )
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when {
                        showSettings -> SettingsScreen(
                            autoNextSet = autoNextSet,
                            followSystemDarkMode = followSystemDarkMode,
                            soundEnabled = soundEnabled,
                            keyHapticsEnabled = keyHapticsEnabled,
                            onAutoNextSetChange = timerViewModel::setAutoNextSet,
                            onFollowSystemDarkModeChange = timerViewModel::setFollowSystemDarkMode,
                            onSoundEnabledChange = timerViewModel::setSoundEnabled,
                            onKeyHapticsEnabledChange = timerViewModel::setKeyHapticsEnabled,
                            onBack = {
                                showSettings = false
                                selectedTab = settingsReturnTab
                            },
                        )

                        // 训练恢复完成前先显示加载态，避免闪出“返回训练”卡片。
                        workoutLoading -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }

                        selectedTab == 0 -> TimerScreen(
                            viewModel = timerViewModel,
                            workoutActive = workoutActive,
                            workoutPlanName = workoutSession?.planNameSnapshot,
                            onReturnToWorkout = { selectedTab = 1 },
                            onOpenSettings = {
                                settingsReturnTab = 0
                                showSettings = true
                            },
                        )

                        else -> PlansScreen(
                            viewModel = plansViewModel,
                            onOpenSettings = {
                                settingsReturnTab = 1
                                showSettings = true
                            },
                        )
                    }
                }
            }
        }
    }
}
