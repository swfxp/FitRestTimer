package com.fitrest.timer.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitrest.timer.domain.HistoryFormat
import com.fitrest.timer.domain.model.WorkoutEndStatus
import com.fitrest.timer.domain.model.WorkoutHistoryDetail
import com.fitrest.timer.domain.model.WorkoutHistoryEntry
import com.fitrest.timer.domain.model.WorkoutHistoryItem
import com.fitrest.timer.ui.components.AppSubHeader
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSpacing

@Composable
fun WorkoutHistoryListScreen(
    entries: List<WorkoutHistoryEntry>?,
    onBack: () -> Unit,
    onOpen: (WorkoutHistoryEntry) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = AppSpacing.pageHorizontal,
            vertical = AppSpacing.pageVertical,
        ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
    ) {
        item {
            AppSubHeader(
                title = "训练记录",
                subtitle = "只显示已经结束的训练",
                onBack = onBack,
            )
        }

        when {
            // null 表示仍在读取，保持空白，不闪“没有记录”。
            entries == null -> Unit
            entries.isEmpty() -> item { EmptyHistoryCard() }
            else -> {
                items(entries, key = { it.sessionId }) { entry ->
                    HistoryEntryCard(
                        entry = entry,
                        onClick = { onOpen(entry) },
                    )
                }
                item {
                    Text(
                        text = "记录保存训练开始时的计划快照；之后修改或删除计划不会改变历史。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun WorkoutHistoryDetailScreen(
    entry: WorkoutHistoryEntry,
    detail: WorkoutHistoryDetail?,
    onBack: () -> Unit,
) {
    val planName = detail?.planName ?: entry.planName
    val endStatus = detail?.endStatus ?: entry.endStatus
    val startedAt = detail?.startedAt ?: entry.startedAt
    val endedAt = detail?.endedAt ?: entry.endedAt
    val totalMillis = detail?.totalMillis ?: entry.totalMillis
    val pausedMillis = detail?.pausedMillis ?: entry.pausedMillis
    val completedSets = detail?.completedSets ?: entry.completedSets
    val totalSets = detail?.totalSets ?: entry.totalSets

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = AppSpacing.pageHorizontal,
                vertical = AppSpacing.pageVertical,
            ),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap),
    ) {
        AppSubHeader(title = "训练记录", onBack = onBack)

        Text(
            text = planName,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = endStatusText(endStatus),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = endStatusColor(endStatus),
        )
        if (endStatus == WorkoutEndStatus.UNKNOWN) {
            Text(
                text = "旧记录没有保存完成/提前结束状态，完成组数按实际记录显示。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HistoryInfoCard {
            HistoryInfoRow("开始时间", HistoryFormat.formatFullDateTime(startedAt))
            HistoryInfoRow(
                "结束时间",
                endedAt?.let { HistoryFormat.formatFullDateTime(it) } ?: "未记录",
            )
            HistoryInfoRow("总时长", HistoryFormat.formatDuration(totalMillis))
            HistoryInfoRow("暂离时长", HistoryFormat.formatDuration(pausedMillis))
            HorizontalDivider()
            HistoryInfoRow(
                "完成组数",
                if (totalSets > 0) "$completedSets / $totalSets" else "$completedSets 组",
            )
        }

        when {
            detail == null -> Text(
                text = "正在加载动作明细…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            detail.items.isEmpty() -> Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                ),
                shape = AppShapes.card,
            ) {
                Text(
                    text = "动作明细未记录（旧版本训练）。",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(AppSpacing.cardPadding),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            else -> {
                Text(
                    text = "动作完成情况",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val skipped = detail.items.count { it.skipped }
                val unfinished = detail.items.count {
                    !it.skipped && it.completedSets < it.targetSets
                }
                if (skipped > 0 || unfinished > 0) {
                    Text(
                        text = buildString {
                            if (skipped > 0) append("跳过 $skipped 个动作")
                            if (skipped > 0 && unfinished > 0) append(" · ")
                            if (unfinished > 0) append("未完成 $unfinished 个动作")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                detail.items.forEach { item -> HistoryItemCard(item) }
            }
        }

        Text(
            text = "完成组数来自训练时实际确认的完成记录；目标重量/次数为训练开始时的计划值，" +
                "不代表实际完成数据。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyHistoryCard() {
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
            verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
        ) {
            Text(
                text = "还没有训练记录",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "完成一次训练后，记录会显示在这里。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HistoryEntryCard(
    entry: WorkoutHistoryEntry,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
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
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = entry.planName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = HistoryFormat.formatDateTime(entry.startedAt),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = endStatusText(entry.endStatus),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = endStatusColor(entry.endStatus),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = setsProgressText(entry.completedSets, entry.totalSets),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "总时长 ${HistoryFormat.formatDuration(entry.totalMillis)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryItemCard(item: WorkoutHistoryItem) {
    val complete = item.targetSets > 0 && item.completedSets >= item.targetSets
    val statusText = when {
        item.skipped -> "已跳过"
        complete -> "已完成"
        else -> "未完成"
    }
    val statusColor = when {
        item.skipped -> MaterialTheme.colorScheme.secondary
        complete -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val targets = buildList {
        item.targetReps?.let { add("目标次数 $it") }
        item.targetWeightKg?.let { add("目标重量 ${formatWeightKg(it)} kg") }
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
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
                    text = item.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor,
                )
            }
            Text(
                text = setsProgressText(item.completedSets, item.targetSets),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (targets.isNotEmpty()) {
                Text(
                    text = targets.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HistoryInfoCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        shape = AppShapes.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(AppSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.compact),
            content = content,
        )
    }
}

@Composable
private fun HistoryInfoRow(label: String, value: String) {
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
private fun endStatusColor(status: WorkoutEndStatus): Color = when (status) {
    WorkoutEndStatus.COMPLETED -> MaterialTheme.colorScheme.primary
    WorkoutEndStatus.ENDED_EARLY -> MaterialTheme.colorScheme.secondary
    WorkoutEndStatus.UNKNOWN -> MaterialTheme.colorScheme.onSurfaceVariant
}
