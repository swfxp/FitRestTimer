package com.fitrest.timer.ui.timer

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitrest.timer.data.db.entity.PresetEntity
import com.fitrest.timer.domain.TimerMath
import com.fitrest.timer.domain.model.ActiveRest
import com.fitrest.timer.domain.model.TimerPhase
import com.fitrest.timer.ui.components.AppPageHeader
import com.fitrest.timer.ui.components.CircleIconButton
import com.fitrest.timer.ui.components.CountdownText
import com.fitrest.timer.ui.components.HapticKind
import com.fitrest.timer.ui.components.cappedSp
import com.fitrest.timer.ui.components.rememberHapticInteractionSource
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSizes
import com.fitrest.timer.ui.theme.AppSpacing
import kotlinx.coroutines.delay

@Composable
fun TimerScreen(
    viewModel: TimerViewModel,
    modifier: Modifier = Modifier,
    workoutActive: Boolean = false,
    workoutPlanName: String? = null,
    onReturnToWorkout: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
) {
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val presets by viewModel.presets.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notificationsEnabled by remember { mutableStateOf(areNotificationsEnabledNow(context)) }
    var exactAlarmsAllowed by remember { mutableStateOf(canScheduleExactAlarms(context)) }
    var batteryOptimizationsIgnored by remember {
        mutableStateOf(isIgnoringBatteryOptimizations(context))
    }
    var showExactAlarmPrompt by remember { mutableStateOf(false) }
    var showBackgroundGuide by remember { mutableStateOf(false) }
    var lifecycleResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    fun maybeShowBackgroundGuide() {
        if (!viewModel.wasBackgroundGuideShown()) {
            viewModel.markBackgroundGuideShown()
            showBackgroundGuide = true
        }
    }

    fun requestExactAlarmPromptIfNeeded() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !canScheduleExactAlarms(context) &&
            !viewModel.wasExactAlarmPermissionAsked()
        ) {
            viewModel.markExactAlarmPermissionAsked()
            showExactAlarmPrompt = true
        } else {
            maybeShowBackgroundGuide()
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsEnabled = granted
        // 通知权限流程结束后，再引导精确闹钟、自启动/后台运行，避免弹窗叠加。
        requestExactAlarmPromptIfNeeded()
    }

    // 首次进入依次请求通知权限、精确闹钟权限；被拒绝后只保留页面上的设置提示。
    LaunchedEffect(Unit) {
        val needsNotificationPermission =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !notificationsEnabled &&
                !viewModel.wasNotificationPermissionAsked()

        if (needsNotificationPermission) {
            viewModel.markNotificationPermissionAsked()
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestExactAlarmPromptIfNeeded()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> lifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> lifecycleResumed = false
                else -> Unit
            }
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationsEnabled = areNotificationsEnabledNow(context)
                exactAlarmsAllowed = canScheduleExactAlarms(context)
                batteryOptimizationsIgnored = isIgnoringBatteryOptimizations(context)
                // 用户可能刚在系统设置里授予精确闹钟权限，重新挂一次。
                viewModel.rescheduleAlarm()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 只有计时页处于前台且当前没有进行中的训练时，才视为用户正在看独立计时器。
    LifecycleResumeEffect(workoutActive) {
        viewModel.setTimerPageVisible(!workoutActive)
        onPauseOrDispose {
            viewModel.setTimerPageVisible(false)
        }
    }

    // 正在看计时页时到点：页面提示和声音/振动照常，结束通知不保留。
    LaunchedEffect(workoutActive, phase, lifecycleResumed) {
        if (lifecycleResumed && !workoutActive && phase is TimerPhase.Finished) {
            viewModel.clearCompletedReminder()
        }
    }

    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var nowWall by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowElapsed = SystemClock.elapsedRealtime()
            nowWall = System.currentTimeMillis()
            delay(200L)
        }
    }

    var editingPreset by remember { mutableStateOf<PresetEntity?>(null) }
    var pendingReplace by remember { mutableStateOf<PresetEntity?>(null) }

    val running = phase as? TimerPhase.Running
    var completionRequested by remember(running?.rest?.recordId, running?.rest?.endAtElapsed) {
        mutableStateOf(false)
    }

    // 前台兜底：到点后立即走与服务/闹钟相同的原子领取逻辑，保证只提醒一次。
    LaunchedEffect(running?.rest?.recordId, running?.rest?.endAtElapsed, nowElapsed) {
        val current = running
        if (
            current != null &&
            !completionRequested &&
            nowElapsed >= current.rest.endAtElapsed
        ) {
            completionRequested = true
            viewModel.checkCompletion(
                expectedRecordId = current.rest.recordId,
                expectedEndAtElapsed = current.rest.endAtElapsed,
            )
        }
    }

    val replaceHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = AppSpacing.pageHorizontal,
                vertical = AppSpacing.pageVertical,
            ),
    ) {
        AppPageHeader(
            title = "组间休息",
            subtitle = "点选预设，开始休息",
            onOpenSettings = onOpenSettings,
        )

        if (workoutActive) {
            ActiveWorkoutCard(
                planName = workoutPlanName,
                onReturnToWorkout = onReturnToWorkout,
            )
        } else {
            when (val current = phase) {
                TimerPhase.Idle -> IdleContent(
                    presets = presets,
                    notificationsEnabled = notificationsEnabled,
                    exactAlarmsAllowed = exactAlarmsAllowed,
                    batteryOptimizationsIgnored = batteryOptimizationsIgnored,
                    onStart = viewModel::start,
                    onEdit = { editingPreset = it },
                    onOpenNotificationSettings = { openNotificationSettings(context) },
                    onOpenExactAlarmSettings = { openExactAlarmSettings(context) },
                    onOpenBatterySettings = { requestIgnoreBatteryOptimizations(context) },
                )

                is TimerPhase.Running -> RunningContent(
                    rest = current.rest,
                    nowElapsed = nowElapsed,
                    presets = presets,
                    onAddTime = viewModel::addTime,
                    onEnd = viewModel::endRest,
                    onSwitchPreset = { pendingReplace = it },
                )

                is TimerPhase.Finished -> FinishedContent(
                    rest = current.rest,
                    nowWall = nowWall,
                    onAgain = viewModel::repeatLast,
                    onEnd = viewModel::endRest,
                )

                is TimerPhase.Paused -> PausedContent(
                    rest = current.rest,
                    remainingMillis = current.remainingMillis,
                    onResume = viewModel::resumeRest,
                    onEnd = viewModel::endRest,
                )
            }
        }

        Spacer(Modifier.height(AppSpacing.sectionLarge))
    }

    editingPreset?.let { preset ->
        PresetEditDialog(
            preset = preset,
            onDismiss = { editingPreset = null },
            onSave = { name, durationSeconds ->
                viewModel.updatePreset(preset.id, name, durationSeconds)
                editingPreset = null
            },
        )
    }

    pendingReplace?.let { preset ->
        AlertDialog(
            onDismissRequest = { pendingReplace = null },
            shape = AppShapes.dialog,
            title = { Text("正在休息中") },
            text = {
                Text(
                    "切换到「${preset.name}」会结束当前休息并重新计时。\n" +
                        "当前这次休息会记录为“被替换”。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.replace(preset)
                        pendingReplace = null
                    },
                    interactionSource = replaceHaptic,
                ) { Text("切换并重新计时") }
            },
            dismissButton = {
                TextButton(onClick = { pendingReplace = null }) { Text("取消") }
            },
        )
    }

    if (showExactAlarmPrompt) {
        AlertDialog(
            onDismissRequest = {
                showExactAlarmPrompt = false
                maybeShowBackgroundGuide()
            },
            shape = AppShapes.dialog,
            title = { Text("允许“闹钟和提醒”") },
            text = {
                Text(
                    "锁屏或深度省电时，系统需要此权限才能准时触发休息结束提醒。\n\n" +
                        "点击“去开启”后，请在系统页面允许本应用。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExactAlarmPrompt = false
                        openExactAlarmSettings(context)
                        maybeShowBackgroundGuide()
                    }
                ) { Text("去开启") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExactAlarmPrompt = false
                        maybeShowBackgroundGuide()
                    }
                ) {
                    Text("暂不")
                }
            },
        )
    }

    if (showBackgroundGuide) {
        AlertDialog(
            onDismissRequest = { showBackgroundGuide = false },
            shape = AppShapes.dialog,
            title = { Text("允许自启动与后台运行") },
            text = {
                Text(
                    "为保证锁屏到点提醒，请在系统设置中：\n\n" +
                        "1. 允许本应用自启动；\n" +
                        "2. 将电池耗电管理设为“不限制”或“允许后台活动”。\n\n" +
                        "不同品牌入口不同，可在应用详情页查找。"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showBackgroundGuide = false
                        openAppDetails(context)
                    }
                ) { Text("打开应用详情") }
            },
            dismissButton = {
                TextButton(onClick = { showBackgroundGuide = false }) {
                    Text("知道了")
                }
            },
        )
    }
}

// ------------------------------------------------------------------- idle

@Composable
private fun IdleContent(
    presets: List<PresetEntity>,
    notificationsEnabled: Boolean,
    exactAlarmsAllowed: Boolean,
    batteryOptimizationsIgnored: Boolean,
    onStart: (PresetEntity) -> Unit,
    onEdit: (PresetEntity) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap)) {
        if (!notificationsEnabled) {
            PermissionHint(
                text = "通知权限未开启，锁屏时可能看不到到点提醒。前台计时仍可正常使用。",
                action = "去开启通知",
                onClick = onOpenNotificationSettings,
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !exactAlarmsAllowed) {
            PermissionHint(
                text = "未允许“闹钟和提醒”，锁屏到点提醒可能延迟。",
                action = "去设置",
                onClick = onOpenExactAlarmSettings,
            )
        }

        // 通知与精确闹钟都正常时，再提示关闭电池优化，避免一次堆太多提示。
        val primaryPermissionsReady = notificationsEnabled &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || exactAlarmsAllowed)
        if (primaryPermissionsReady && !batteryOptimizationsIgnored) {
            PermissionHint(
                text = "系统可能限制后台运行。允许本应用后台运行后，锁屏提醒更可靠。",
                action = "去设置",
                onClick = onOpenBatterySettings,
            )
        }

        if (presets.isEmpty()) {
            Text(
                text = "正在加载预设…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            presets.forEach { preset ->
                PresetCard(
                    preset = preset,
                    onStart = { onStart(preset) },
                    onEdit = { onEdit(preset) },
                )
            }
        }
    }
}

@Composable
private fun PresetCard(
    preset: PresetEntity,
    onStart: () -> Unit,
    onEdit: () -> Unit,
) {
    val hapticSource = rememberHapticInteractionSource(HapticKind.KeyPress)
    Card(
        onClick = onStart,
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.largeCard,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        ),
        interactionSource = hapticSource,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = AppSpacing.largeCardPadding,
                    end = 16.dp,
                    top = AppSpacing.largeCardPadding,
                    bottom = AppSpacing.largeCardPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = preset.name,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = TimerMath.formatPresetDuration(preset.durationSeconds),
                fontSize = cappedSp(34f),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.width(8.dp))
            CircleIconButton(
                onClick = onEdit,
                contentDescription = "编辑「${preset.name}」",
                icon = Icons.Filled.Edit,
                containerColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.10f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun PermissionHint(
    text: String,
    action: String,
    onClick: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        shape = AppShapes.card,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.cardPadding, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(
                onClick = onClick,
                modifier = Modifier.heightIn(min = AppSizes.minTouch),
            ) { Text(action) }
        }
    }
}

// ---------------------------------------------------------------- running

@Composable
private fun RunningContent(
    rest: ActiveRest,
    nowElapsed: Long,
    presets: List<PresetEntity>,
    onAddTime: () -> Unit,
    onEnd: () -> Unit,
    onSwitchPreset: (PresetEntity) -> Unit,
) {
    val remaining = TimerMath.remainingMillis(rest.endAtElapsed, nowElapsed)
    val progress = TimerMath.progressFraction(
        startedAtElapsed = rest.startedAtElapsed,
        endAtElapsed = rest.endAtElapsed,
        nowElapsed = nowElapsed,
    )
    val timeText = TimerMath.formatCountdown(remaining)
    val timeFontSize = when {
        timeText.length >= 7 -> 52.sp
        timeText.length >= 5 -> 68.sp
        else -> 96.sp
    }
    val timeLineHeight = when {
        timeText.length >= 7 -> 60.sp
        timeText.length >= 5 -> 76.sp
        else -> 104.sp
    }
    val tickHaptic = rememberHapticInteractionSource(HapticKind.Tick)
    val keyHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(12.dp))
        Text(
            text = "正在休息",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = rest.presetName,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
        )
        CountdownText(
            text = timeText,
            fontSize = timeFontSize,
            lineHeight = timeLineHeight,
        )
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape),
        )

        OutlinedButton(
            onClick = onAddTime,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButton),
            shape = AppShapes.pill,
            interactionSource = tickHaptic,
        ) {
            Text("＋30秒", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = onEnd,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButtonLarge),
            shape = AppShapes.pill,
            interactionSource = keyHaptic,
        ) {
            Text("结束休息", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = "切换预设",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Start),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            presets.forEach { preset ->
                val selected = preset.id == rest.presetId
                val chipHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                FilterChip(
                    selected = selected,
                    onClick = { if (!selected) onSwitchPreset(preset) },
                    shape = AppShapes.pill,
                    interactionSource = if (selected) null else chipHaptic,
                    label = {
                        Text(
                            "${preset.name} ${TimerMath.formatPresetDuration(preset.durationSeconds)}"
                        )
                    },
                )
            }
        }
        Text(
            text = "切换会先确认，不会静默重置当前计时。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}

// ---------------------------------------------------------------- finished

@Composable
private fun FinishedContent(
    rest: ActiveRest,
    nowWall: Long,
    onAgain: () -> Unit,
    onEnd: () -> Unit,
) {
    val overtime = TimerMath.overtimeMillis(rest.endAtWall, nowWall)
    val overtimeText = TimerMath.formatOvertime(overtime)
    val overtimeFontSize = when {
        overtimeText.length >= 7 -> 48.sp
        overtimeText.length >= 5 -> 60.sp
        else -> 76.sp
    }
    val endHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
    val againHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        Text(
            text = "休息已完成",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = rest.presetName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(4.dp))

        Text(
            text = "已超时",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CountdownText(
            text = overtimeText,
            fontSize = overtimeFontSize,
            lineHeight = 84.sp,
            color = MaterialTheme.colorScheme.secondary,
        )

        OutlinedButton(
            onClick = onEnd,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButton),
            shape = AppShapes.pill,
            interactionSource = endHaptic,
        ) {
            Text("结束", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = onAgain,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButtonLarge),
            shape = AppShapes.pill,
            interactionSource = againHaptic,
        ) {
            Text("再来一次", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ---------------------------------------------------------------- paused

@Composable
private fun PausedContent(
    rest: ActiveRest,
    remainingMillis: Long,
    onResume: () -> Unit,
    onEnd: () -> Unit,
) {
    val remainingText = TimerMath.formatCountdown(remainingMillis)
    val remainingFontSize = when {
        remainingText.length >= 7 -> 44.sp
        remainingText.length >= 5 -> 56.sp
        else -> 76.sp
    }
    val remainingLineHeight = when {
        remainingText.length >= 7 -> 52.sp
        remainingText.length >= 5 -> 64.sp
        else -> 88.sp
    }
    val endHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
    val resumeHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text(
            text = "休息已暂离",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = rest.presetName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CountdownText(
            text = remainingText,
            fontSize = remainingFontSize,
            lineHeight = remainingLineHeight,
        )
        Text(
            text = "恢复后会从剩余时间继续，不会触发过期提醒。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        OutlinedButton(
            onClick = onEnd,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButton),
            shape = AppShapes.pill,
            interactionSource = endHaptic,
        ) {
            Text("结束", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        Button(
            onClick = onResume,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButtonLarge),
            shape = AppShapes.pill,
            interactionSource = resumeHaptic,
        ) {
            Text("继续休息", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

// ------------------------------------------------------- active workout

@Composable
private fun ActiveWorkoutCard(
    planName: String?,
    onReturnToWorkout: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
        ),
        shape = AppShapes.largeCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.largeCardPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "正在进行训练",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = planName ?: "训练中",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "组间休息和训练进度请回到训练页面操作，避免同时开启第二个计时流程。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onReturnToWorkout,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSizes.primaryButton),
                shape = AppShapes.pill,
            ) {
                Text("返回训练", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------------------------------------------------------- helpers

private fun areNotificationsEnabledNow(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

private fun canScheduleExactAlarms(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    } else {
        true
    }

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetails(context) }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val intent = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}"),
        )
        runCatching { context.startActivity(intent) }
            .onFailure { openAppDetails(context) }
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)
        .isIgnoringBatteryOptimizations(context.packageName)

// 个人侧载应用：引导用户关闭电池优化以保证锁屏提醒。
// 若将来上架 Google Play，需要移除此引导或说明用途。
@SuppressLint("BatteryLife")
private fun requestIgnoreBatteryOptimizations(context: Context) {
    val intent = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetails(context) }
}

private fun openAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }
}
