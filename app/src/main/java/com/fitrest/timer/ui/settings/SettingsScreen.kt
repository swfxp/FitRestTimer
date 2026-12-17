package com.fitrest.timer.ui.settings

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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitrest.timer.ui.components.AppSubHeader
import com.fitrest.timer.ui.components.SectionLabel
import com.fitrest.timer.ui.theme.AppShapes
import com.fitrest.timer.ui.theme.AppSpacing

@Composable
fun SettingsScreen(
    autoNextSet: Boolean,
    followSystemDarkMode: Boolean,
    soundEnabled: Boolean,
    keyHapticsEnabled: Boolean,
    onAutoNextSetChange: (Boolean) -> Unit,
    onFollowSystemDarkModeChange: (Boolean) -> Unit,
    onSoundEnabledChange: (Boolean) -> Unit,
    onKeyHapticsEnabledChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = AppSpacing.pageHorizontal,
                vertical = AppSpacing.pageVertical,
            ),
    ) {
        AppSubHeader(title = "设置", onBack = onBack)

        Spacer(Modifier.height(AppSpacing.cardGap))

        SettingsSection(title = "训练") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                shape = AppShapes.card,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = AppSpacing.cardPadding,
                                vertical = AppSpacing.cardGap,
                            ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "休息到点后",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "仅影响计划内同一动作两组之间的休息；修改从下一次休息开始生效。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider()

                    RestModeOption(
                        title = "自动进入下一组",
                        description = "到点提醒后，直接显示下一组，练完再点「完成本组」。",
                        selected = autoNextSet,
                        onClick = { onAutoNextSetChange(true) },
                    )

                    HorizontalDivider()

                    RestModeOption(
                        title = "手动开始下一组",
                        description = "到点提醒后，显示已超时多久，点「开始下一组」再开练。",
                        selected = !autoNextSet,
                        onClick = { onAutoNextSetChange(false) },
                    )
                }
            }
        }

        Spacer(Modifier.height(AppSpacing.section))

        SettingsSection(title = "提醒") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                shape = AppShapes.card,
            ) {
                SettingSwitchRow(
                    title = "到点提示音",
                    description = "关闭后到点只震动，仍会显示通知。",
                    checked = soundEnabled,
                    onCheckedChange = onSoundEnabledChange,
                )
            }
        }

        Spacer(Modifier.height(AppSpacing.section))

        SettingsSection(title = "反馈") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                shape = AppShapes.card,
            ) {
                SettingSwitchRow(
                    title = "按键触感",
                    description = "按下计时按钮时轻震，跟随系统触感设置；关闭不影响休息到点提醒。",
                    checked = keyHapticsEnabled,
                    onCheckedChange = onKeyHapticsEnabledChange,
                )
            }
        }

        Spacer(Modifier.height(AppSpacing.section))

        SettingsSection(title = "外观") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ),
                shape = AppShapes.card,
            ) {
                SettingSwitchRow(
                    title = "跟随系统深色模式",
                    description = "开启后跟随系统；关闭后固定浅色。选择会保留。",
                    checked = followSystemDarkMode,
                    onCheckedChange = onFollowSystemDarkModeChange,
                )
            }
        }

        Spacer(Modifier.height(AppSpacing.sectionLarge))
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.item)) {
        SectionLabel(title)
        content()
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                onValueChange = onCheckedChange,
                role = Role.Switch,
            )
            .padding(
                horizontal = AppSpacing.cardPadding,
                vertical = AppSpacing.cardGap,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(AppSpacing.item))
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun RestModeOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton,
            )
            .padding(
                horizontal = AppSpacing.cardPadding,
                vertical = AppSpacing.cardGap,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(AppSpacing.item))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
