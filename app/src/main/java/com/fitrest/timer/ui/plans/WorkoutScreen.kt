package com.fitrest.timer.ui.plans

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitrest.timer.data.db.entity.WorkoutSessionEntity
import com.fitrest.timer.data.db.entity.WorkoutSessionItemEntity
import com.fitrest.timer.domain.TimerMath
import com.fitrest.timer.domain.model.TimerPhase
import com.fitrest.timer.domain.model.WorkoutPhase
import com.fitrest.timer.domain.model.WorkoutRuntime
import com.fitrest.timer.domain.model.WorkoutSummary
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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

            when (runtime.phase) {
                WorkoutPhase.EXERCISING -> ExercisingContent(
                    runtime = runtime,
                    item = items.find { it.id == runtime.currentItemId },
                    busy = busy,
                    onComplete = viewModel::completeSet,
                )

                WorkoutPhase.RESTING -> RestingContent(
                    runtime = runtime,
                    item = items.find { it.id == runtime.currentItemId },
                    timerPhase = timerPhase,
                    nowElapsed = nowElapsed,
                    busy = busy,
                    onStartNext = viewModel::startNextSet,
                    onAddTime = viewModel::addTime,
                )

                WorkoutPhase.REST_FINISHED -> RestFinishedContent(
                    runtime = runtime,
                    item = items.find { it.id == runtime.currentItemId },
                    timerPhase = timerPhase,
                    nowWall = nowWall,
                    busy = busy,
                    onStartNext = viewModel::startNextSet,
                )

                WorkoutPhase.PREPARE_NEXT -> PrepareNextContent(
                    runtime = runtime,
                    item = items.find { it.id == runtime.currentItemId },
                    busy = busy,
                    onStart = viewModel::startPreparedItem,
                )

                WorkoutPhase.PAUSED -> PausedWorkoutContent(
                    runtime = runtime,
                    session = currentSession,
                    timerPhase = timerPhase,
                    nowWall = nowWall,
                    busy = busy,
                    onResume = viewModel::resumeWorkout,
                )

                WorkoutPhase.SUMMARY -> SummaryContent(
                    summary = summary,
                    busy = busy,
                    onDismiss = viewModel::dismissSummary,
                    onReopenItem = viewModel::reopenItem,
                    onUndo = viewModel::undoLastSet,
                )

                WorkoutPhase.IDLE -> Unit
            }
        }
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            title = { Text("结束训练？") },
            text = { Text("未完成的组不会记为完成。结束后会显示本次训练摘要。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.endWorkoutEarly()
                        showEndConfirm = false
                        // showAllExercises 等 runtime 进入 SUMMARY 后由 LaunchedEffect 关闭。
                    }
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
                ) { Text("全部动作") }
                TextButton(
                    onClick = if (isPaused) onResume else onPause,
                    enabled = !busy,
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
private fun ExercisingContent(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    busy: Boolean,
    onComplete: () -> Unit,
) {
    if (item == null) {
        Text("正在加载当前动作…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    val setIndex = runtime.currentSetIndex.coerceIn(1, item.targetSets)
    val isLastSet = setIndex >= item.targetSets
    val buttonLabel = "完成第 $setIndex 组"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(12.dp))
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

        Button(
            onClick = onComplete,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Text(buttonLabel, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RestingContent(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    timerPhase: TimerPhase,
    nowElapsed: Long,
    busy: Boolean,
    onStartNext: () -> Unit,
    onAddTime: () -> Unit,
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

    Column(
        modifier = Modifier.fillMaxWidth(),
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
        Text(
            text = TimerMath.formatCountdown(remaining),
            fontSize = 92.sp,
            lineHeight = 100.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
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

        OutlinedButton(
            onClick = onStartNext,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text("提前开始下一组", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        }
        TextButton(onClick = onAddTime, enabled = !busy) {
            Text("＋30秒")
        }
    }
}

@Composable
private fun RestFinishedContent(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    timerPhase: TimerPhase,
    nowWall: Long,
    busy: Boolean,
    onStartNext: () -> Unit,
) {
    val finished = timerPhase as? TimerPhase.Finished
    val overtime = finished?.let {
        TimerMath.overtimeMillis(it.rest.endAtWall, nowWall)
    } ?: 0L
    val setIndex = runtime.currentSetIndex.coerceAtLeast(1)

    Column(
        modifier = Modifier.fillMaxWidth(),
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
        Button(
            onClick = onStartNext,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Text("开始下一组", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
        Text(
            text = "点击后才记录实际开始下一组的时间；不点击不会推断。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PrepareNextContent(
    runtime: WorkoutRuntime,
    item: WorkoutSessionItemEntity?,
    busy: Boolean,
    onStart: () -> Unit,
) {
    if (item == null) {
        Text("正在加载下一动作…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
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
            text = "上一动作已完成，这里不会自动开始一轮休息。准备好后点击开始。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = onStart,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Text("开始动作", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun PausedWorkoutContent(
    runtime: WorkoutRuntime,
    session: WorkoutSessionEntity,
    timerPhase: TimerPhase,
    nowWall: Long,
    busy: Boolean,
    onResume: () -> Unit,
) {
    val frozenRemaining = (timerPhase as? TimerPhase.Paused)?.remainingMillis
    val totalMillis = (nowWall - session.startedAt).coerceAtLeast(0L)
    val pausedMillis = session.pausedTotalMillis +
        (session.pausedStartedAt?.let { (nowWall - it).coerceAtLeast(0L) } ?: 0L)

    Column(
        modifier = Modifier.fillMaxWidth(),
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
            Text(
                text = "休息剩余 ${TimerMath.formatCountdown(frozenRemaining)}",
                fontSize = 56.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "恢复后会从剩余时间继续，不会触发过期提醒。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Button(
            onClick = onResume,
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            Text("继续训练", fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SummaryContent(
    summary: WorkoutSummary?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onReopenItem: (String) -> Unit,
    onUndo: () -> Unit,
) {
    if (summary == null) {
        Text("正在生成摘要…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            shape = RoundedCornerShape(18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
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
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    ),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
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
                        ) { Text("继续") }
                    }
                }
            }
        }

        Button(
            onClick = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            shape = RoundedCornerShape(18.dp),
        ) {
            Text("结束训练", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        }
        TextButton(
            onClick = onUndo,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("撤销上一组完成")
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
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = "全部动作",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "临时调整只影响本次训练",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (paused) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                ),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    text = "训练已暂离，先回到训练页继续后再操作。",
                    modifier = Modifier.padding(14.dp),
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
                shape = RoundedCornerShape(16.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${index + 1}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 10.dp),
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
                                TextButton(
                                    onClick = { viewModel.unskipItem(item.id) },
                                    enabled = actionsEnabled,
                                ) { Text("恢复") }
                            } else {
                                if (!isCurrent) {
                                    TextButton(
                                        onClick = { viewModel.switchToItem(item.id) },
                                        enabled = actionsEnabled,
                                    ) { Text("切换到该动作") }
                                }
                                TextButton(
                                    onClick = { viewModel.skipItem(item.id) },
                                    enabled = actionsEnabled,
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
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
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
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) {
            Text("结束训练", color = MaterialTheme.colorScheme.error)
        }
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
