package com.fitrest.timer.ui.plans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitrest.timer.data.db.entity.PlanEntity
import com.fitrest.timer.domain.PlanValidation
import com.fitrest.timer.domain.model.WorkoutPhase

@Composable
fun PlansScreen(
    viewModel: PlansViewModel,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val runtime by viewModel.runtime.collectAsStateWithLifecycle()
    val editorPlanId by viewModel.editorPlanId.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = editorPlanId != null && runtime.phase == WorkoutPhase.IDLE) {
        viewModel.closeEditor()
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            runtime.phase != WorkoutPhase.IDLE -> WorkoutScreen(viewModel)
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            editorPlanId != null -> PlanEditorScreen(viewModel, editorPlanId!!)
            else -> PlanListScreen(
                viewModel = viewModel,
                onOpenSettings = onOpenSettings,
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

@Composable
private fun PlanListScreen(
    viewModel: PlansViewModel,
    onOpenSettings: () -> Unit,
) {
    val plans by viewModel.plans.collectAsStateWithLifecycle()
    val counts by viewModel.itemCounts.collectAsStateWithLifecycle()

    var showCreate by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlanEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<PlanEntity?>(null) }
    var startWithRestTarget by remember { mutableStateOf<PlanEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "训练计划",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "为动作设置组数与组间休息，逐组执行。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "设置")
            }
            Button(onClick = { showCreate = true }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text("新建")
            }
        }

        if (plans.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                shape = RoundedCornerShape(20.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "还没有训练计划",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "创建计划后即可开始训练。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = { showCreate = true }) {
                        Text("新建计划")
                    }
                }
            }
        } else {
            plans.forEach { plan ->
                val itemCount = counts[plan.id] ?: 0
                PlanCard(
                    plan = plan,
                    itemCount = itemCount,
                    onOpen = { viewModel.openEditor(plan.id) },
                    onStart = {
                        if (itemCount > 0) {
                            if (viewModel.hasActiveRest()) {
                                startWithRestTarget = plan
                            } else {
                                viewModel.startWorkout(plan.id)
                            }
                        }
                    },
                    onRename = { renameTarget = plan },
                    onCopy = { viewModel.copyPlan(plan.id) },
                    onDelete = { deleteTarget = plan },
                )
            }
        }

        Text(
            text = "开始训练时会保存计划快照；之后修改或删除模板不会影响历史训练记录。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (showCreate) {
        PlanNameDialog(
            title = "新建计划",
            initialName = "新计划",
            confirmLabel = "创建",
            onDismiss = { showCreate = false },
            onConfirm = { name ->
                viewModel.createPlan(name)
                showCreate = false
            },
        )
    }

    renameTarget?.let { plan ->
        PlanNameDialog(
            title = "重命名计划",
            initialName = plan.name,
            confirmLabel = "保存",
            onDismiss = { renameTarget = null },
            onConfirm = { name ->
                viewModel.renamePlan(plan.id, name)
                renameTarget = null
            },
        )
    }

    deleteTarget?.let { plan ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除计划？") },
            text = { Text("「${plan.name}」将从计划列表移除，已保存的训练记录不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePlan(plan.id)
                        deleteTarget = null
                    }
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("取消") }
            },
        )
    }

    startWithRestTarget?.let { plan ->
        AlertDialog(
            onDismissRequest = { startWithRestTarget = null },
            title = { Text("当前有休息计时") },
            text = { Text("开始训练会先结束当前休息，并记录为“用户结束”。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.startWorkout(plan.id)
                        startWithRestTarget = null
                    }
                ) { Text("结束休息并开始") }
            },
            dismissButton = {
                TextButton(onClick = { startWithRestTarget = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun PlanCard(
    plan: PlanEntity,
    itemCount: Int,
    onOpen: () -> Unit,
    onStart: () -> Unit,
    onRename: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "$itemCount 个动作",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "更多操作")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("重命名") },
                            onClick = {
                                menuExpanded = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("复制") },
                            onClick = {
                                menuExpanded = false
                                onCopy()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("删除") },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpen) { Text("编辑动作") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = onStart,
                    enabled = itemCount > 0,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("开始训练", fontWeight = FontWeight.SemiBold)
                }
            }

            if (itemCount == 0) {
                Text(
                    text = "空计划不能开始，请先添加动作。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun PlanNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val valid = PlanValidation.isValidPlanName(name)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(PlanValidation.MAX_PLAN_NAME) },
                label = { Text("计划名称") },
                singleLine = true,
                isError = name.isNotEmpty() && !valid,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (valid) onConfirm(name.trim()) },
                enabled = valid,
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
