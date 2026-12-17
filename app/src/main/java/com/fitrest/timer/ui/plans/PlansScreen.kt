package com.fitrest.timer.ui.plans

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitrest.timer.data.db.entity.PlanEntity
import com.fitrest.timer.domain.HistoryFormat
import com.fitrest.timer.domain.PlanValidation
import com.fitrest.timer.domain.model.WorkoutEndStatus
import com.fitrest.timer.domain.model.WorkoutHistoryEntry
import com.fitrest.timer.domain.model.WorkoutPhase
import com.fitrest.timer.ui.components.AppPageHeader
import com.fitrest.timer.ui.components.CircleIconButton
import com.fitrest.timer.ui.components.HapticKind
import com.fitrest.timer.ui.components.HistoryIcon
import com.fitrest.timer.ui.components.StatusPill
import com.fitrest.timer.ui.components.rememberHapticInteractionSource
import com.fitrest.timer.ui.history.WorkoutHistoryDetailScreen
import com.fitrest.timer.ui.history.WorkoutHistoryListScreen
import com.fitrest.timer.ui.history.setsProgressText
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSizes
import com.fitrest.timer.ui.theme.AppSpacing

@Composable
fun PlansScreen(
    viewModel: PlansViewModel,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
) {
    val runtime by viewModel.runtime.collectAsStateWithLifecycle()
    val editorPlanId by viewModel.editorPlanId.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val historyRoute by viewModel.historyRoute.collectAsStateWithLifecycle()
    val historyDetail by viewModel.historyDetail.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = historyRoute != null && runtime.phase == WorkoutPhase.IDLE) {
        viewModel.historyBack()
    }

    BackHandler(
        enabled = historyRoute == null &&
            editorPlanId != null &&
            runtime.phase == WorkoutPhase.IDLE
    ) {
        viewModel.closeEditor()
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            runtime.phase != WorkoutPhase.IDLE -> WorkoutScreen(viewModel)
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            else -> when (val route = historyRoute) {
                is HistoryRoute.Detail -> WorkoutHistoryDetailScreen(
                    entry = route.entry,
                    detail = historyDetail,
                    onBack = viewModel::historyBack,
                )

                HistoryRoute.List -> WorkoutHistoryListScreen(
                    entries = historyEntries,
                    onBack = viewModel::historyBack,
                    onOpen = { entry ->
                        viewModel.openHistoryDetail(entry, fromList = true)
                    },
                )

                null -> if (editorPlanId != null) {
                    PlanEditorScreen(viewModel, editorPlanId!!)
                } else {
                    PlanListScreen(
                        viewModel = viewModel,
                        onOpenSettings = onOpenSettings,
                        lastWorkout = historyEntries?.firstOrNull(),
                    )
                }
            }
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
    lastWorkout: WorkoutHistoryEntry?,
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
            .padding(
                horizontal = AppSpacing.pageHorizontal,
                vertical = AppSpacing.pageVertical,
            ),
    ) {
        AppPageHeader(
            title = "训练计划",
            subtitle = "按计划训练，逐组完成",
            onOpenSettings = onOpenSettings,
        )

        PlanActions(
            onOpenHistory = viewModel::openHistory,
            onCreate = { showCreate = true },
        )

        Spacer(Modifier.height(AppSpacing.cardGap))

        lastWorkout?.let { entry ->
            LastWorkoutCard(
                entry = entry,
                onClick = { viewModel.openHistoryDetail(entry, fromList = false) },
            )
            Spacer(Modifier.height(AppSpacing.cardGap))
        }

        if (plans.isEmpty()) {
            EmptyPlansCard(onCreate = { showCreate = true })
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap)) {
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
        }

        Spacer(Modifier.height(AppSpacing.sectionLarge))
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
            shape = AppShapes.dialog,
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
            shape = AppShapes.dialog,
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
private fun PlanActions(
    onOpenHistory: () -> Unit,
    onCreate: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.2f
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
                HistoryButton(Modifier.fillMaxWidth(), onOpenHistory)
                NewPlanButton(Modifier.fillMaxWidth(), onCreate)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HistoryButton(Modifier, onOpenHistory)
                Spacer(Modifier.weight(1f))
                NewPlanButton(Modifier, onCreate)
            }
        }
    }
}

@Composable
private fun HistoryButton(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = AppSizes.minTouch),
        shape = AppShapes.pill,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        ActionButtonContent(
            icon = HistoryIcon,
            text = "训练记录",
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun NewPlanButton(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = AppSizes.minTouch),
        shape = AppShapes.pill,
    ) {
        ActionButtonContent(
            icon = Icons.Filled.Add,
            text = "新建计划",
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** 操作行两枚按钮共用图标尺寸、图文间距和垂直居中内容。 */
@Composable
private fun ActionButtonContent(
    icon: ImageVector,
    text: String,
    fontWeight: FontWeight,
) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(AppSpacing.compact))
    Text(text = text, fontWeight = fontWeight)
}

@Composable
private fun LastWorkoutCard(
    entry: WorkoutHistoryEntry,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.card,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "上次训练",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = entry.planName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.compact),
                ) {
                    Text(
                        text = "${HistoryFormat.formatMonthDay(entry.startedAt)} · " +
                            setsProgressText(entry.completedSets, entry.totalSets),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (entry.endStatus == WorkoutEndStatus.ENDED_EARLY) {
                        StatusPill("提前结束")
                    }
                }
            }
            Spacer(Modifier.width(AppSpacing.item))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyPlansCard(onCreate: () -> Unit) {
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
                text = "还没有训练计划",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "创建计划后即可开始训练。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onCreate,
                modifier = Modifier.heightIn(min = AppSizes.primaryButton),
                shape = AppShapes.pill,
            ) {
                Text("新建计划", fontWeight = FontWeight.SemiBold)
            }
        }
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
    val startHaptic = rememberHapticInteractionSource(HapticKind.KeyPress)

    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = AppShapes.card,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.item),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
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
                    CircleIconButton(
                        onClick = { menuExpanded = true },
                        contentDescription = "更多操作",
                        icon = Icons.Filled.MoreVert,
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                    )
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

            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 260.dp || LocalDensity.current.fontScale > 1.2f
                if (stacked) {
                    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.compact)) {
                        TextButton(
                            onClick = onOpen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppSizes.minTouch),
                        ) { Text("编辑动作") }
                        Button(
                            onClick = onStart,
                            enabled = itemCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = AppSizes.primaryButton),
                            shape = AppShapes.pill,
                            interactionSource = startHaptic,
                        ) {
                            Text("开始训练", fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(
                            onClick = onOpen,
                            modifier = Modifier.heightIn(min = AppSizes.minTouch),
                        ) { Text("编辑动作") }
                        Spacer(Modifier.weight(1f))
                        Button(
                            onClick = onStart,
                            enabled = itemCount > 0,
                            modifier = Modifier.heightIn(min = AppSizes.primaryButton),
                            shape = AppShapes.pill,
                            interactionSource = startHaptic,
                        ) {
                            Text("开始训练", fontWeight = FontWeight.SemiBold)
                        }
                    }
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
        shape = AppShapes.dialog,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(PlanValidation.MAX_PLAN_NAME) },
                label = { Text("计划名称") },
                singleLine = true,
                isError = name.isNotEmpty() && !valid,
                shape = AppShapes.input,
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
