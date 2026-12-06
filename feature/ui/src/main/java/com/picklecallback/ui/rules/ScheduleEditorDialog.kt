package com.picklecallback.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.picklecallback.model.ActiveSchedule
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScheduleEditorDialog(
    initialSchedule: ActiveSchedule?,
    onDismiss: () -> Unit,
    onSave: (ActiveSchedule) -> Unit,
) {
    var label by remember(initialSchedule) {
        mutableStateOf(initialSchedule?.label ?: "")
    }
    var daysMask by remember(initialSchedule) {
        mutableIntStateOf(initialSchedule?.daysOfWeekMask ?: ActiveSchedule.WEEKDAYS_MASK)
    }
    var startHour by remember(initialSchedule) {
        mutableIntStateOf((initialSchedule?.startMinute ?: 540) / 60)
    }
    var startMinute by remember(initialSchedule) {
        mutableIntStateOf((initialSchedule?.startMinute ?: 540) % 60)
    }
    var endHour by remember(initialSchedule) {
        mutableIntStateOf((initialSchedule?.endMinute ?: 720) / 60)
    }
    var endMinute by remember(initialSchedule) {
        mutableIntStateOf((initialSchedule?.endMinute ?: 720) % 60)
    }
    var showDaysError by remember { mutableStateOf(false) }
    var showSameTimeError by remember { mutableStateOf(false) }

    val startTotalMinutes = startHour * 60 + startMinute
    val endTotalMinutes = endHour * 60 + endMinute
    val crossesMidnight = endTotalMinutes < startTotalMinutes

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = if (initialSchedule == null) "동작 시간대 추가" else "동작 시간대 수정")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(text = "시간대 이름") },
                    placeholder = { Text(text = "예: 수업 시간, 회의, 집중 시간") },
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "요일 선택",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = {
                                    daysMask = ActiveSchedule.WEEKDAYS_MASK
                                    showDaysError = false
                                },
                            ) {
                                Text(text = "평일", style = MaterialTheme.typography.labelMedium)
                            }
                            TextButton(
                                onClick = {
                                    daysMask = ActiveSchedule.ALL_DAYS_MASK
                                    showDaysError = false
                                },
                            ) {
                                Text(text = "매일", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ScheduleFormatting.allDays.forEach { day ->
                            val selected = (daysMask and day.bit) != 0
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    daysMask = if (selected) {
                                        daysMask and day.bit.inv()
                                    } else {
                                        daysMask or day.bit
                                    }
                                    if (daysMask != 0) {
                                        showDaysError = false
                                    }
                                },
                                label = { Text(text = day.shortLabel) },
                            )
                        }
                    }

                    if (showDaysError) {
                        Text(
                            text = "요일을 하나 이상 선택해 주세요.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                TimeStepperRow(
                    title = "시작 시각",
                    hour = startHour,
                    minute = startMinute,
                    onHourChange = {
                        startHour = it
                        showSameTimeError = false
                    },
                    onMinuteChange = {
                        startMinute = it
                        showSameTimeError = false
                    },
                )

                TimeStepperRow(
                    title = "종료 시각",
                    hour = endHour,
                    minute = endMinute,
                    onHourChange = {
                        endHour = it
                        showSameTimeError = false
                    },
                    onMinuteChange = {
                        endMinute = it
                        showSameTimeError = false
                    },
                )

                if (showSameTimeError) {
                    Text(
                        text = "시작 시각과 종료 시각은 서로 다르게 설정해 주세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (crossesMidnight) {
                    Text(
                        text = "종료 시각이 시작 시각보다 빠르므로 다음 날까지 이어지는 야간 시간대로 적용됩니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (daysMask == 0) {
                        showDaysError = true
                        return@Button
                    }
                    if (startTotalMinutes == endTotalMinutes) {
                        showSameTimeError = true
                        return@Button
                    }
                    onSave(
                        ActiveSchedule(
                            id = initialSchedule?.id ?: 0L,
                            label = label.trim().ifEmpty { "지정 시간대" },
                            daysOfWeekMask = daysMask,
                            startMinute = startTotalMinutes,
                            endMinute = endTotalMinutes,
                            enabled = initialSchedule?.enabled ?: true,
                        ),
                    )
                },
            ) {
                Text(text = "저장")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "취소")
            }
        },
    )
}

@Composable
private fun TimeStepperRow(
    title: String,
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = String.format(Locale.US, "%02d:%02d", hour, minute),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StepperControl(
                    modifier = Modifier.weight(1f),
                    label = "시",
                    onDecrement = { onHourChange((hour + 23) % 24) },
                    onIncrement = { onHourChange((hour + 1) % 24) },
                )
                StepperControl(
                    modifier = Modifier.weight(1f),
                    label = "분 (±5)",
                    onDecrement = {
                        val next = ((minute / 5) * 5 - 5 + 60) % 60
                        onMinuteChange(next)
                    },
                    onIncrement = {
                        val next = ((minute / 5) * 5 + 5) % 60
                        onMinuteChange(next)
                    },
                )
            }
        }
    }
}

@Composable
private fun StepperControl(
    label: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedButton(
            onClick = onDecrement,
            modifier = Modifier.weight(1f),
        ) {
            Text(text = "-")
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onIncrement,
            modifier = Modifier.weight(1f),
        ) {
            Text(text = "+")
        }
    }
}
