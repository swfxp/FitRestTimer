package com.fitrest.timer.ui.timer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fitrest.timer.data.db.entity.PresetEntity
import com.fitrest.timer.domain.TimerMath
import com.fitrest.timer.ui.theme.AppShapes

@Composable
fun PresetEditDialog(
    preset: PresetEntity,
    onDismiss: () -> Unit,
    onSave: (name: String, durationSeconds: Int) -> Unit,
) {
    var name by remember(preset.id) { mutableStateOf(preset.name) }
    var minutes by remember(preset.id) {
        mutableStateOf((preset.durationSeconds / 60).toString())
    }
    var seconds by remember(preset.id) {
        mutableStateOf((preset.durationSeconds % 60).toString())
    }
    var attempted by remember(preset.id) { mutableStateOf(false) }

    val minutesValue = minutes.toIntOrNull() ?: 0
    val secondsValue = seconds.toIntOrNull() ?: 0
    val totalSeconds = minutesValue * 60 + secondsValue

    val nameValid = TimerMath.isValidName(name)
    // 秒数不限制 0–59：例如 90 秒会归一化为 1:30。
    val durationValid = TimerMath.isValidDurationSeconds(totalSeconds)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = AppShapes.dialog,
        title = { Text("编辑预设") },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    label = { Text("名称") },
                    singleLine = true,
                    isError = attempted && !nameValid,
                    shape = AppShapes.input,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = { input ->
                            minutes = input.filter(Char::isDigit).take(2)
                        },
                        label = { Text("分钟") },
                        singleLine = true,
                        shape = AppShapes.input,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = seconds,
                        onValueChange = { input ->
                            seconds = input.filter(Char::isDigit).take(4)
                        },
                        label = { Text("秒") },
                        singleLine = true,
                        shape = AppShapes.input,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (totalSeconds > 0) {
                    Text(
                        text = "总时长：" +
                            TimerMath.formatSeconds(totalSeconds.toLong()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (attempted && (!nameValid || !durationValid)) {
                    Text(
                        text = if (!nameValid) {
                            "名称不能为空，最多 20 个字。"
                        } else {
                            "时长需在 5 秒到 99:59 之间。秒数可超过 59，会自动换算。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    attempted = true
                    if (nameValid && durationValid) {
                        onSave(name.trim(), totalSeconds)
                    }
                }
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}
