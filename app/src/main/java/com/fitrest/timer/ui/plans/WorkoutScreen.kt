package com.fitrest.timer.ui.plans

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.domain.TimerMath
import com.fitrest.timer.domain.model.TimerPhase
import com.fitrest.timer.domain.model.WorkoutPhase
import com.fitrest.timer.domain.model.WorkoutRuntime
import com.fitrest.timer.domain.model.WorkoutSummary
import com.fitrest.timer.ui.components.AppSubHeader
import com.fitrest.timer.ui.components.CountdownText
import com.fitrest.timer.ui.components.HapticKind
import com.fitrest.timer.ui.components.rememberHapticInteractionSource
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSizes
import com.fitrest.timer.ui.theme.AppSpacing
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun WorkoutScreen(viewModel: PlansViewModel) {
    val runtime by viewModel.runtime.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val items by viewModel.workoutItems.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val timerPhase by viewModel.timerPhase.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val endConfirmHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    var showAllExercises by remember { mutableStateOf(false) }
    var showEndConfirm by remember { mutableStateOf(false) }
    var nowElapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var nowWall by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowElapsed = SystemClock.elapsedRealtime()
            nowWall = System.currentTimeMillis()
            delay(200L)
        }
    }

    // 提前结束训练时，等状态真正进入摘要再退出“全部动作”页，
    // 避免中间一帧闪回当前动作。
    LaunchedEffect(runtime.phase) {
        if (runtime.phase == WorkoutPhase.SUMMARY) {
            showAllExercises = false
        }
    }

    val currentSession = session
    if (currentSession == null) {
        BoxLoading()
        return
    }

    // 训练页在前台且没有打开“全部动作”时，到点由页面直接提示，不再保留结束通知。
    LifecycleResumeEffect(showAllExercises) {
        val visible = !showAllExercises
        viewModel.setWorkoutRestVisible(visible)
        if (visible) {
            viewModel.clearCompletedReminder()
        }
        onPauseOrDispose {
            viewModel.setWorkoutRestVisible(false)
        }
    }

    BackHandler(enabled = showAllExercises) {
        showAllExercises = false
    }

    if (showAllExercises) {
        WorkoutExercisesScreen(
            viewModel = viewModel,
            runtime = runtime,
            items = items,
            busy = busy,
            onBack = { showAllExercises = false },
            onEndWorkout = { showEndConfirm = true },
        )
    } else {
        val currentItem = items.find { it.id == runtime.currentItemId }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = AppSpacing.pageHorizontal,
                    vertical = AppSpacing.pageVertical,
                ),
        ) {
            WorkoutHeader(
                session = currentSession,
                runtime = runtime,
                nowWall = nowWall,
                busy = busy,
                onAllExercises = { showAllExercises = true },
                onPause = viewModel::pauseWorkout,
                onResume = viewModel::resumeWorkout,
            )

            Spacer(Modifier.height(AppSpacing.cardGap))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                when (runtime.phase) {
                    WorkoutPhase.EXERCISING -> ExercisingInfo(
                        runtime = runtime,
                        item = currentItem,
                    )

                    WorkoutPhase.RESTING -> RestingInfo(
                        runtime = runtime,
                        item = currentItem,
                        timerPhase = timerPhase,
                        nowElapsed = nowElapsed,
                    )

                    WorkoutPhase.REST_FINISHED -> RestFinishedInfo(
                        runtime = runtime,
                        item = currentItem,
                        timerPhase = timerPhase,
                        nowWall = nowWall,
                    )

                    WorkoutPhase.PREPARE_NEXT -> PrepareNextInfo(
                        runtime = runtime,
                        item = currentItem,
                    )

                    WorkoutPhase.PAUSED -> PausedWorkoutInfo(
                        runtime = runtime,
                        session = currentSession,
                        timerPhase = timerPhase,
                        nowWall = nowWall,
                    )

                    WorkoutPhase.SUMMARY -> SummaryInfo(
                        summary = summary,
                        busy = busy,
                        onReopenItem = viewModel::reopenItem,
                    )

                    WorkoutPhase.IDLE -> Unit
                }
            }

            Spacer(Modifier.height(AppSpacing.cardGap))

            WorkoutActionBar(
                phase = runtime.phase,
                runtime = runtime,
                item = currentItem,
                busy = busy,
                onComplete = viewModel::completeSet,
                onStartNext = viewModel::startNextSet,
                onAddTime = viewModel::addTime,
                onStartPrepared = viewModel::startPreparedItem,
                onResume = viewModel::resumeWorkout,
                onDismiss = viewModel::dismissSummary,
                onUndo = viewModel::undoLastSet,
            )
        }
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            shape = AppShapes.dialog,
            title = { Text("结束训练？") },
            text = { Text("未完成的组不会记为完成。结束后会显示本次训练摘要。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.endWorkoutEarly()
                        showEndConfirm = false
                        // showAllExercises 等 runtime 进入 SUMMARY 后由 LaunchedEffect 关闭。
                    },
                    interactionSource = endConfirmHaptic,
                ) { Text("结束训练") }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirm = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun BoxLoading() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun WorkoutHeader(
    session: WorkoutSessionEntity,
    runtime: WorkoutRuntime,
    nowWall: Long,
    busy: Boolean,
    onAllExercises: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
) {
    val totalMillis = (nowWall - session.startedAt).coerceAtLeast(0L)
    val pausedMillis = session.pausedTotalMillis +
        (session.pausedStartedAt?.let { (nowWall - it).coerceAtLeast(0L) } ?: 0L)
    val activeMillis = (totalMillis - pausedMillis).coerceAtLeast(0L)
    val isPaused = runtime.phase == WorkoutPhase.PAUSED
    val pauseHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = session.planNameSnapshot,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "训练总时长 ${formatDuration(totalMillis)}" +
                        if (pausedMillis > 0) " · 暂离 ${formatDuration(pausedMillis)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (runtime.phase != WorkoutPhase.SUMMARY) {
                TextButton(
                    onClick = onAllExercises,
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = AppSizes.minTouch),
                ) { Text("全部动作") }
                TextButton(
                    onClick = if (isPaused) onResume else onPause,
                    enabled = !busy,
                    modifier = Modifier.heightIn(min = AppSizes.minTouch),
                    interactionSource = pauseHaptic,
                ) { Text(if (isPaused) "继续训练" else "暂离") }
            }
        }
        if (pausedMillis > 0) {
            Text(
                text = "扣除暂离后：${formatDuration(activeMillis)}（只是总时长减去暂离，不代表实际运动时长）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ExercisingInfo(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
) {
    if (item == null) {
        Text("正在加载当前动作…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val setIndex = runtime.currentSetIndex.coerceIn(1, item.targetSets)
    val isLastSet = setIndex >= item.targetSets

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "当前动作",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = item.exerciseName,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "第 $setIndex / ${item.targetSets} 组",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TargetInfo(item)

        Text(
            text = when {
                isLastSet -> "最后一组，完成后进入下一动作，不自动开始休息。"
                item.restSeconds > 0 ->
                    "完成后休息 ${TimerMath.formatSeconds(item.restSeconds.toLong())}。"
                else -> "该动作组间休息为 0，完成后直接进入下一组。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RestingInfo(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    timerPhase: TimerPhase,
    nowElapsed: Long,
) {
    val running = timerPhase as? TimerPhase.Running
    val remaining = running?.let {
        TimerMath.remainingMillis(it.rest.endAtElapsed, nowElapsed)
    } ?: 0L
    val progress = running?.let {
        TimerMath.progressFraction(it.rest.startedAtElapsed, it.rest.endAtElapsed, nowElapsed)
    } ?: 0f
    val setIndex = runtime.currentSetIndex.coerceAtLeast(1)
    val autoNextSet = running?.rest?.autoStartNextSet ?: false
    val timeText = TimerMath.formatCountdown(remaining)
    val timeFontSize = when {
        timeText.length >= 7 -> 48.sp
        timeText.length >= 5 -> 64.sp
        else -> 92.sp
    }
    val timeLineHeight = when {
        timeText.length >= 7 -> 56.sp
        timeText.length >= 5 -> 72.sp
        else -> 100.sp
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = "组间休息",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        item?.let {
            Text(
                text = it.exerciseName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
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
        Text(
            text = "下一组：第 $setIndex / ${item?.targetSets ?: 0} 组",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (autoNextSet) {
                "到点后会自动进入下一组，并提醒一次。"
            } else {
                "到点后会显示已超时多久，点「开始下一组」再开练。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RestFinishedInfo(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    timerPhase: TimerPhase,
    nowWall: Long,
) {
    val finished = timerPhase as? TimerPhase.Finished
    val overtime = finished?.let {
        TimerMath.overtimeMillis(it.rest.endAtWall, nowWall)
    } ?: 0L
    val setIndex = runtime.currentSetIndex.coerceAtLeast(1)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "休息已完成",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        item?.let {
            Text(
                text = it.exerciseName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = "已超时 ${TimerMath.formatOvertime(overtime)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
        Text(
            text = "下一组：第 $setIndex / ${item?.targetSets ?: 0} 组",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = "点击下方按钮后才记录实际开始下一组的时间；不点击不会推断。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PrepareNextInfo(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
) {
    if (item == null) {
        Text("正在加载下一动作…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "下一动作",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = item.exerciseName,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "${item.targetSets} 组 · 组间休息 " +
                if (item.restSeconds == 0) "无" else TimerMath.formatSeconds(item.restSeconds.toLong()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TargetInfo(item)
        Text(
            text = "上一动作已完成，这里不会自动开始一轮休息。准备好后点击下方按钮。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PausedWorkoutInfo(
    runtime: WorkoutRuntime,
    session: WorkoutSessionEntity,
    timerPhase: TimerPhase,
    nowWall: Long,
) {
    val frozenRemaining = (timerPhase as? TimerPhase.Paused)?.remainingMillis
    val totalMillis = (nowWall - session.startedAt).coerceAtLeast(0L)
    val pausedMillis = session.pausedTotalMillis +
        (session.pausedStartedAt?.let { (nowWall - it).coerceAtLeast(0L) } ?: 0L)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            text = "已暂离",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "训练总时长 ${formatDuration(totalMillis)} · 暂离 ${formatDuration(pausedMillis)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (runtime.pausedFromPhase == WorkoutPhase.RESTING && frozenRemaining != null) {
            val remainingText = TimerMath.formatCountdown(frozenRemaining)
            val remainingFontSize = when {
                remainingText.length >= 7 -> 36.sp
                remainingText.length >= 5 -> 48.sp
                else -> 56.sp
            }
            val remainingLineHeight = when {
                remainingText.length >= 7 -> 44.sp
                remainingText.length >= 5 -> 56.sp
                else -> 64.sp
            }
            Text(
                text = "休息剩余",
                style = MaterialTheme.typography.labelLarge,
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
        }
    }
}

@Composable
private fun SummaryInfo(
    summary: WorkoutSummary?,
    busy: Boolean,
    onReopenItem: (String) -> Unit,
) {
    if (summary == null) {
        Text("正在生成摘要…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "训练摘要",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = summary.planName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ),
            shape = AppShapes.largeCard,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(AppSpacing.largeCardPadding),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
            ) {
                SummaryRow("总时长", formatDuration(summary.totalMillis))
                SummaryRow("暂离时长", formatDuration(summary.pausedMillis))
                SummaryRow("扣除暂离", formatDuration(summary.activeMillis))
                HorizontalDivider()
                SummaryRow(
                    "完成动作",
                    "${summary.completedExercises} / ${summary.totalExercises}",
                )
                SummaryRow(
                    "完成组数",
                    "${summary.completedSets} / ${summary.totalSets}",
                )
            }
        }

        if (summary.unfinishedItems.isNotEmpty()) {
            Text(
                text = "未完成或跳过",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            summary.unfinishedItems.forEach { item ->
                val reopenHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    shape = AppShapes.card,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = AppSpacing.cardPadding, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "${item.completedSets} / ${item.targetSets} 组" +
                                    if (item.skipped) " · 已跳过" else " · 未完成",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(
                            onClick = { onReopenItem(item.itemId) },
                            enabled = !busy,
                            modifier = Modifier.heightIn(min = AppSizes.minTouch),
                            interactionSource = reopenHaptic,
                        ) { Text("继续") }
                    }
                }
            }
        }

        Text(
            text = "“扣除暂离” = 总时长 − 暂离时长，不代表实际运动时长。" +
                "未完成的组没有计入完成数据。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WorkoutActionBar(
    phase: WorkoutPhase,
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    busy: Boolean,
    onComplete: () -> Unit,
    onStartNext: () -> Unit,
    onAddTime: () -> Unit,
    onStartPrepared: () -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
    onUndo: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
    ) {
        when (phase) {
            WorkoutPhase.EXERCISING -> {
                if (item != null) {
                    val setIndex = runtime.currentSetIndex.coerceIn(1, item.targetSets)
                    val completeHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                    Button(
                        onClick = onComplete,
                        enabled = !busy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppSizes.primaryButtonLarge),
                        shape = AppShapes.pill,
                        interactionSource = completeHaptic,
                    ) {
                        Text(
                            text = "完成第 $setIndex 组",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            WorkoutPhase.RESTING -> {
                val addHaptic = rememberHapticInteractionSource(HapticKind.Tick)
                val startHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                OutlinedButton(
                    onClick = onAddTime,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.primaryButton),
                    shape = AppShapes.pill,
                    interactionSource = addHaptic,
                ) {
                    Text("＋30秒", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onStartNext,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.primaryButton),
                    shape = AppShapes.pill,
                    interactionSource = startHaptic,
                ) {
                    Text("提前开始下一组", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            WorkoutPhase.REST_FINISHED -> {
                val startHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                Button(
                    onClick = onStartNext,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.primaryButtonLarge),
                    shape = AppShapes.pill,
                    interactionSource = startHaptic,
                ) {
                    Text("开始下一组", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            WorkoutPhase.PREPARE_NEXT -> {
                val startHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                Button(
                    onClick = onStartPrepared,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.primaryButtonLarge),
                    shape = AppShapes.pill,
                    interactionSource = startHaptic,
                ) {
                    Text("开始动作", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            WorkoutPhase.PAUSED -> {
                val resumeHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                Button(
                    onClick = onResume,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.primaryButtonLarge),
                    shape = AppShapes.pill,
                    interactionSource = resumeHaptic,
                ) {
                    Text("继续训练", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            WorkoutPhase.SUMMARY -> {
                val endHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                val undoHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                Button(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.primaryButtonLarge),
                    shape = AppShapes.pill,
                    interactionSource = endHaptic,
                ) {
                    Text("结束训练", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = onUndo,
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppSizes.minTouch),
                    interactionSource = undoHaptic,
                ) {
                    Text("撤销上一组完成")
                }
            }

            WorkoutPhase.IDLE -> Unit
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun TargetInfo(item: WorkoutSessionItemEntity) {
    val targets = buildList {
        item.targetReps?.let { add("目标 $it 次") }
        item.targetWeightKg?.let { add("目标 ${formatWeight(it)} kg") }
    }
    if (targets.isEmpty() && item.note.isNullOrBlank()) return

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        shape = AppShapes.card,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "计划目标值",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (targets.isNotEmpty()) {
                Text(
                    text = targets.joinToString(" · "),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            item.note?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WorkoutExercisesScreen(
    viewModel: PlansViewModel,
    runtime: WorkoutRuntime,
    items: List<WorkoutSessionItemEntity>,
    busy: Boolean,
    onBack: () -> Unit,
    onEndWorkout: () -> Unit,
) {
    val paused = runtime.phase == WorkoutPhase.PAUSED
    val orderedItems = items.sortedBy { it.sortOrder }
    val reorderable = orderedItems
        .filter { it.completedSets < it.targetSets }
        .sortedBy { it.sortOrder }
    val undoHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
    val endHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = AppSpacing.pageHorizontal,
                vertical = AppSpacing.pageVertical,
            ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.item),
    ) {
        AppSubHeader(
            title = "全部动作",
            subtitle = "临时调整只影响本次训练",
            onBack = onBack,
        )

        if (paused) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                shape = AppShapes.card,
            ) {
                Text(
                    text = "训练已暂离，先回到训练页继续后再操作。",
                    modifier = Modifier.padding(AppSpacing.cardPadding),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        orderedItems.forEachIndexed { index, item ->
            val completed = item.completedSets >= item.targetSets
            val skipped = item.status == "SKIPPED"
            val isCurrent = item.id == runtime.currentItemId
            val reorderIndex = reorderable.indexOfFirst { it.id == item.id }
            val canUp = reorderIndex > 0
            val canDown = reorderIndex in 0 until reorderable.lastIndex
            val actionsEnabled = !busy && !paused && runtime.phase != WorkoutPhase.SUMMARY

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = when {
                        isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    }
                ),
                shape = AppShapes.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = AppSpacing.item),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = item.exerciseName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${item.completedSets} / ${item.targetSets} 组" +
                                    when {
                                        completed -> " · 已完成"
                                        skipped -> " · 已跳过"
                                        isCurrent && runtime.phase == WorkoutPhase.PREPARE_NEXT ->
                                            " · 下一动作"
                                        isCurrent -> " · 进行中"
                                        else -> " · 待训练"
                                    },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    viewModel.reorderWorkoutItem(item.id, -1)
                                },
                                enabled = actionsEnabled && !completed && canUp,
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "上移",
                                )
                            }
                            IconButton(
                                onClick = {
                                    viewModel.reorderWorkoutItem(item.id, 1)
                                },
                                enabled = actionsEnabled && !completed && canDown,
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "下移",
                                )
                            }
                        }
                    }

                    if (!completed) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (skipped) {
                                val unskipHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                                TextButton(
                                    onClick = { viewModel.unskipItem(item.id) },
                                    enabled = actionsEnabled,
                                    modifier = Modifier.heightIn(min = AppSizes.minTouch),
                                    interactionSource = unskipHaptic,
                                ) { Text("恢复") }
                            } else {
                                if (!isCurrent) {
                                    val switchHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                                    TextButton(
                                        onClick = { viewModel.switchToItem(item.id) },
                                        enabled = actionsEnabled,
                                        modifier = Modifier.heightIn(min = AppSizes.minTouch),
                                        interactionSource = switchHaptic,
                                    ) { Text("切换到该动作") }
                                }
                                val skipHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)
                                TextButton(
                                    onClick = { viewModel.skipItem(item.id) },
                                    enabled = actionsEnabled,
                                    modifier = Modifier.heightIn(min = AppSizes.minTouch),
                                    interactionSource = skipHaptic,
                                ) { Text("跳过") }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        OutlinedButton(
            onClick = viewModel::undoLastSet,
            enabled = !busy && !paused,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButton),
            shape = AppShapes.pill,
            interactionSource = undoHaptic,
        ) {
            Text("撤销上一组完成")
        }
        Text(
            text = "撤销会同时删除最近一组记录和由它启动的休息，并把进度退回该组。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
            onClick = onEndWorkout,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = AppSizes.primaryButton),
            shape = AppShapes.pill,
            interactionSource = endHaptic,
        ) {
            Text("结束训练", color = MaterialTheme.colorScheme.error)
        }

        Spacer(Modifier.height(AppSpacing.sectionLarge))
    }
}

private fun formatDuration(millis: Long): String =
    TimerMath.formatSeconds(millis.coerceAtLeast(0L) / 1000L)

private fun formatWeight(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
