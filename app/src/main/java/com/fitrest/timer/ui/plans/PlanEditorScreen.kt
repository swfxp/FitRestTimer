package com.fitrest.timer.ui.plans

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitrest.timer.data.db.dao.PlanItemView
import com.fitrest.timer.data.repository.PlanItemDraft
import com.fitrest.timer.domain.PlanValidation
import com.fitrest.timer.domain.TimerMath
import com.fitrest.timer.ui.components.AppSubHeader
import com.fitrest.timer.ui.components.CircleIconButton
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSizes
import com.fitrest.timer.ui.theme.AppSpacing
import java.util.Locale

@Composable
fun PlanEditorScreen(
    viewModel: PlansViewModel,
    planId: String,
) {
    val plan by viewModel.editorPlan.collectAsStateWithLifecycle()
    val itemsOrNull by viewModel.editorItems.collectAsStateWithLifecycle()
    val items = itemsOrNull ?: emptyList()
    val loading = itemsOrNull == null

    var showAdd by remember { mutableStateOf(false) }
    var editTarget by remember { mutableStateOf<PlanItemView?>(null) }
    var deleteTarget by remember { mutableStateOf<PlanItemView?>(null) }
    var showRename by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = AppSpacing.pageHorizontal,
                vertical = AppSpacing.pageVertical,
            ),
    ) {
        AppSubHeader(
            title = plan?.name ?: "计划",
            subtitle = if (loading) "加载中…" else "${items.size} 个动作 · 修改立即保存",
            onBack = viewModel::closeEditor,
            trailing = {
                CircleIconButton(
                    onClick = { showRename = true },
                    contentDescription = "重命名计划",
                    icon = Icons.Filled.Edit,
                    enabled = plan != null && !loading,
                )
            },
        )

        Spacer(Modifier.height(AppSpacing.cardGap))

        when {
            // 加载时保持空白，不显示转圈或“还没有动作”，避免闪一下。
            loading -> Unit

            plan == null -> {
                Text(
                    text = "计划不存在或已被删除。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            items.isEmpty() -> {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ),
                    shape = AppShapes.card,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(AppSpacing.largeCardPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.item),
                    ) {
                        Text(
                            text = "还没有动作",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "添加动作后才能开始训练。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { showAdd = true },
                            modifier = Modifier.heightIn(min = AppSizes.primaryButton),
                            shape = AppShapes.pill,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(Modifier.width(AppSpacing.compact))
                            Text("添加动作", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            else -> {
                Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.item)) {
                    items.forEachIndexed { index, item ->
                        PlanItemCard(
                            view = item,
                            index = index,
                            total = items.size,
                            onMoveUp = { viewModel.moveItem(planId, item.item.id, -1) },
                            onMoveDown = { viewModel.moveItem(planId, item.item.id, 1) },
                            onEdit = { editTarget = item },
                            onDelete = { deleteTarget = item },
                        )
                    }
                    Button(
                        onClick = { showAdd = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppSizes.primaryButton),
                        shape = AppShapes.pill,
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("添加动作", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(AppSpacing.sectionLarge))
    }

    if (showAdd && plan != null && !loading) {
        PlanItemDialog(
            existing = null,
            onDismiss = { showAdd = false },
            onSave = { draft ->
                viewModel.saveItem(planId, null, draft)
                showAdd = false
            },
        )
    }

    editTarget?.let { view ->
        PlanItemDialog(
            existing = view,
            onDismiss = { editTarget = null },
            onSave = { draft ->
                viewModel.saveItem(planId, view.item.id, draft)
                editTarget = null
            },
        )
    }

    deleteTarget?.let { view ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            shape = AppShapes.dialog,
            title = { Text("删除动作？") },
            text = {
                Text("将「${view.exerciseName}」从本计划移除。已保存的训练记录不受影响。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteItem(planId, view.item.id)
                        deleteTarget = null
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    if (showRename && plan != null) {
        PlanNameDialog(
            title = "重命名计划",
            initialName = plan!!.name,
            confirmLabel = "保存",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                viewModel.renamePlan(planId, name)
                showRename = false
            },
        )
    }
}

@Composable
private fun PlanItemCard(
    view: PlanItemView,
    index: Int,
    total: Int,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val item = view.item
    val restLabel = if (item.restSeconds == 0) {
        "无休息"
    } else {
        TimerMath.formatSeconds(item.restSeconds.toLong())
    }
    val targets = buildList {
        item.targetReps?.let { add("目标 $it 次") }
        item.targetWeightKg?.let { add("目标 ${formatWeight(it)} kg") }
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        shape = AppShapes.card,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = AppSpacing.cardPadding, end = 4.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 2.dp, end = 12.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = view.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${item.targetSets} 组 · 休息 $restLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (targets.isNotEmpty()) {
                    Text(
                        text = targets.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item.note?.takeIf { it.isNotBlank() }?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    IconButton(onClick = onMoveUp, enabled = index > 0) {
                        Icon(
                            Icons.Filled.KeyboardArrowUp,
                            contentDescription = "上移",
                        )
                    }
                    IconButton(onClick = onMoveDown, enabled = index < total - 1) {
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = "下移",
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "编辑动作")
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除动作")
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanItemDialog(
    existing: PlanItemView?,
    onDismiss: () -> Unit,
    onSave: (PlanItemDraft) -> Unit,
) {
    val item = existing?.item
    var name by remember { mutableStateOf(existing?.exerciseName ?: "") }
    var sets by remember { mutableStateOf((item?.targetSets ?: 3).toString()) }
    var restMinutes by remember {
        mutableStateOf(((item?.restSeconds ?: 90) / 60).toString())
    }
    var restSeconds by remember {
        mutableStateOf(((item?.restSeconds ?: 90) % 60).toString())
    }
    var targetReps by remember {
        mutableStateOf(item?.targetReps?.toString() ?: "")
    }
    var targetWeight by remember {
        mutableStateOf(item?.targetWeightKg?.let { formatWeight(it) } ?: "")
    }
    var note by remember { mutableStateOf(item?.note ?: "") }
    var attempted by remember { mutableStateOf(false) }

    val setsValue = sets.toIntOrNull() ?: 0
    val restMinutesValue = restMinutes.toIntOrNull() ?: 0
    val restSecondsValue = restSeconds.toIntOrNull() ?: 0
    val totalRestSeconds = PlanValidation.restSeconds(restMinutesValue, restSecondsValue)
    val repsValue = targetReps.toIntOrNull()
    val weightValue = targetWeight.replace(',', '.').toDoubleOrNull()

    val nameValid = PlanValidation.isValidExerciseName(name)
    val setsValid = PlanValidation.isValidSets(setsValue)
    val restValid = PlanValidation.isValidRestSeconds(totalRestSeconds)
    val repsValid = targetReps.isBlank() ||
        (repsValue != null && PlanValidation.isValidTargetReps(repsValue))
    val weightValid = targetWeight.isBlank() ||
        (weightValue != null && PlanValidation.isValidTargetWeight(weightValue))
    val noteValid = PlanValidation.isValidNote(note)
    val allValid = nameValid && setsValid && restValid && repsValid && weightValid && noteValid

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = AppSpacing.item,
                            vertical = AppSpacing.compact,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (existing == null) "添加动作" else "编辑动作",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = onDismiss) { Text("取消") }
                    TextButton(
                        onClick = {
                            attempted = true
                            if (allValid) {
                                onSave(
                                    PlanItemDraft(
                                        exerciseName = name.trim(),
                                        sets = setsValue,
                                        restSeconds = totalRestSeconds,
                                        targetReps = if (targetReps.isBlank()) null else repsValue,
                                        targetWeightKg = if (targetWeight.isBlank()) null else weightValue,
                                        note = note.trim().ifBlank { null },
                                    )
                                )
                            }
                        }
                    ) { Text("保存") }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = AppSpacing.pageHorizontal,
                            vertical = AppSpacing.pageVertical,
                        ),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(PlanValidation.MAX_EXERCISE_NAME) },
                        label = { Text("动作名称") },
                        singleLine = true,
                        isError = attempted && !nameValid,
                        shape = AppShapes.input,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = sets,
                        onValueChange = { sets = it.filter(Char::isDigit).take(2) },
                        label = { Text("训练组数") },
                        singleLine = true,
                        isError = attempted && !setsValid,
                        shape = AppShapes.input,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = restMinutes,
                            onValueChange = {
                                restMinutes = it.filter(Char::isDigit).take(2)
                            },
                            label = { Text("休息（分钟）") },
                            singleLine = true,
                            isError = attempted && !restValid,
                            shape = AppShapes.input,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = restSeconds,
                            onValueChange = {
                                restSeconds = it.filter(Char::isDigit).take(4)
                            },
                            label = { Text("秒") },
                            singleLine = true,
                            isError = attempted && !restValid,
                            shape = AppShapes.input,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = if (totalRestSeconds == 0) {
                            "休息总时长：无休息（0 秒）"
                        } else {
                            "休息总时长：${TimerMath.formatSeconds(totalRestSeconds.toLong())}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    OutlinedTextField(
                        value = targetReps,
                        onValueChange = {
                            targetReps = it.filter(Char::isDigit).take(3)
                        },
                        label = { Text("目标次数（可选）") },
                        singleLine = true,
                        isError = attempted && !repsValid,
                        shape = AppShapes.input,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = targetWeight,
                        onValueChange = { input ->
                            targetWeight = input
                                .filter { it.isDigit() || it == '.' || it == ',' }
                                .take(6)
                        },
                        label = { Text("目标重量 kg（可选）") },
                        singleLine = true,
                        isError = attempted && !weightValid,
                        shape = AppShapes.input,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(PlanValidation.MAX_NOTE) },
                        label = { Text("备注（可选）") },
                        minLines = 2,
                        maxLines = 4,
                        isError = attempted && !noteValid,
                        shape = AppShapes.input,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (attempted && !allValid) {
                        Text(
                            text = "请检查：动作名称不能为空；组数 1–20；休息 0–99:59；" +
                                "目标次数 1–999；目标重量 0–999.9；备注最多 200 字。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }

                    Text(
                        text = "目标次数和重量是计划目标值。没有实际填写/确认时，不会把它们记为实际完成数据。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(20.dp))
                }
            }
        }
    }
}

private fun formatWeight(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
