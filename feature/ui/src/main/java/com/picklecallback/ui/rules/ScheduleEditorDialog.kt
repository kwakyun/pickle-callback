package com.picklecallback.ui.rules

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.ui.theme.PickleShapeTokens
import com.picklecallback.ui.theme.tabular

private enum class TimeField { START, END }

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
    var startTotalMinutes by remember(initialSchedule) {
        mutableIntStateOf(initialSchedule?.startMinute ?: 540)
    }
    var endTotalMinutes by remember(initialSchedule) {
        mutableIntStateOf(initialSchedule?.endMinute ?: 720)
    }
    var editingTimeField by remember { mutableStateOf<TimeField?>(null) }
    var showDaysError by remember { mutableStateOf(false) }
    var showSameTimeError by remember { mutableStateOf(false) }

    val crossesMidnight = endTotalMinutes < startTotalMinutes

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = if (initialSchedule == null) "동작 시간대 추가" else "동작 시간대 수정",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = PickleShapeTokens.Input,
                    singleLine = true,
                    label = { Text(text = "시간대 이름") },
                    placeholder = { Text(text = "예: 수업 시간, 회의") },
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldLabel(text = "반복 요일")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        ScheduleFormatting.allDays.forEach { day ->
                            val selected = (daysMask and day.bit) != 0
                            WeekdayToggle(
                                label = day.shortLabel,
                                selected = selected,
                                onToggle = {
                                    daysMask = if (selected) {
                                        daysMask and day.bit.inv()
                                    } else {
                                        daysMask or day.bit
                                    }
                                    if (daysMask != 0) showDaysError = false
                                },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PresetChip(text = "평일") {
                            daysMask = ActiveSchedule.WEEKDAYS_MASK
                            showDaysError = false
                        }
                        PresetChip(text = "주말") {
                            daysMask = ActiveSchedule.WEEKEND_MASK
                            showDaysError = false
                        }
                        PresetChip(text = "매일") {
                            daysMask = ActiveSchedule.ALL_DAYS_MASK
                            showDaysError = false
                        }
                    }
                    if (showDaysError) {
                        ErrorText(text = "요일을 하나 이상 선택해 주세요.")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FieldLabel(text = "동작 시간")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TimePill(
                            caption = "시작",
                            minuteOfDay = startTotalMinutes,
                            onClick = { editingTimeField = TimeField.START },
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TimePill(
                            caption = if (crossesMidnight) "종료 (익일)" else "종료",
                            minuteOfDay = endTotalMinutes,
                            onClick = { editingTimeField = TimeField.END },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (showSameTimeError) {
                        ErrorText(text = "시작 시각과 종료 시각은 서로 다르게 설정해 주세요.")
                    }

                    if (crossesMidnight) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NightsStay,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(14.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "종료 시각이 시작보다 빨라 다음 날까지 이어지는 야간 시간대로 적용됩니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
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

    editingTimeField?.let { field ->
        val initialMinutes = if (field == TimeField.START) startTotalMinutes else endTotalMinutes
        TimePickerDialog(
            title = if (field == TimeField.START) "시작 시각" else "종료 시각",
            initialMinuteOfDay = initialMinutes,
            onDismiss = { editingTimeField = null },
            onConfirm = { minuteOfDay ->
                if (field == TimeField.START) {
                    startTotalMinutes = minuteOfDay
                } else {
                    endTotalMinutes = minuteOfDay
                }
                showSameTimeError = false
                editingTimeField = null
            },
        )
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun WeekdayToggle(
    label: String,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val container by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = tween(120),
        label = "weekdayContainer",
    )
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = container,
        contentColor = content,
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        },
        modifier = Modifier
            .size(36.dp)
            .toggleable(
                value = selected,
                role = Role.Checkbox,
                onValueChange = { onToggle() },
            )
            .semantics { contentDescription = "${label}요일" },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun PresetChip(text: String, onClick: () -> Unit) {
    SuggestionChip(
        onClick = onClick,
        label = { Text(text = text, style = MaterialTheme.typography.labelMedium) },
        shape = MaterialTheme.shapes.small,
    )
}

@Composable
private fun TimePill(
    caption: String,
    minuteOfDay: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = ScheduleFormatting.formatMinuteOfDay(minuteOfDay),
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(
    title: String,
    initialMinuteOfDay: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialMinuteOfDay / 60,
        initialMinute = initialMinuteOfDay % 60,
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(text = title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        timeSelectorSelectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour * 60 + state.minute) }) {
                Text(text = "확인")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "취소")
            }
        },
    )
}
