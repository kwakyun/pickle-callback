package com.picklecallback.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picklecallback.model.ActiveSchedule

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(
    modifier: Modifier = Modifier,
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showScheduleDialog by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<ActiveSchedule?>(null) }

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeUserMessage()
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "동작 규칙",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "schedule_section") {
                ScheduleRulesCard(
                    scheduleModeEnabled = uiState.scheduleModeEnabled,
                    schedules = uiState.schedules,
                    onToggleScheduleMode = viewModel::setScheduleModeEnabled,
                    onAddSchedule = {
                        editingSchedule = null
                        showScheduleDialog = true
                    },
                    onEditSchedule = { schedule ->
                        editingSchedule = schedule
                        showScheduleDialog = true
                    },
                    onToggleSchedule = viewModel::toggleScheduleEnabled,
                    onDeleteSchedule = viewModel::deleteSchedule,
                )
            }

            item(key = "call_filter_section") {
                CallFilterOptionsCard(
                    excludeSavedContacts = uiState.excludeSavedContacts,
                    includeRejectedCalls = uiState.includeRejectedCalls,
                    onToggleExcludeContacts = viewModel::setExcludeSavedContacts,
                    onToggleIncludeRejected = viewModel::setIncludeRejectedCalls,
                )
            }

            item(key = "excluded_numbers_section") {
                ExcludedNumbersCard(
                    excludedNumbers = uiState.excludedNumbers,
                    inputError = uiState.exclusionInputError,
                    onInputChanged = viewModel::clearExclusionInputError,
                    onAddExcludedNumber = viewModel::addExcludedNumber,
                    onDeleteExcludedNumber = viewModel::deleteExcludedNumber,
                )
            }

            item(key = "privacy_policy_card") {
                PrivacyPolicyNoticeCard()
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showScheduleDialog) {
        ScheduleEditorDialog(
            initialSchedule = editingSchedule,
            onDismiss = { showScheduleDialog = false },
            onSave = { schedule ->
                if (viewModel.upsertSchedule(schedule)) {
                    showScheduleDialog = false
                }
            },
        )
    }
}

@Composable
private fun ScheduleRulesCard(
    scheduleModeEnabled: Boolean,
    schedules: List<ActiveSchedule>,
    onToggleScheduleMode: (Boolean) -> Unit,
    onAddSchedule: () -> Unit,
    onEditSchedule: (ActiveSchedule) -> Unit,
    onToggleSchedule: (Long, Boolean) -> Unit,
    onDeleteSchedule: (Long) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SwitchSettingRow(
                title = "지정 시간대만 동작",
                subtitle = if (scheduleModeEnabled) {
                    "아래에서 켜져 있는 요일·시간대에만 자동 문자를 보냅니다."
                } else {
                    "현재는 자동 대응이 켜져 있으면 시간대와 무관하게 항상 동작합니다."
                },
                checked = scheduleModeEnabled,
                onCheckedChange = onToggleScheduleMode,
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "등록된 동작 시간대 (${schedules.size})",
                    style = MaterialTheme.typography.titleSmall,
                )
                FilledTonalButton(onClick = onAddSchedule) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "시간대 추가")
                }
            }

            if (schedules.isEmpty()) {
                Text(
                    text = "등록된 시간대가 없습니다. 수업 시간이나 회의 시간 등을 추가해 보세요.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    schedules.forEach { schedule ->
                        ScheduleItemRow(
                            schedule = schedule,
                            onEdit = { onEditSchedule(schedule) },
                            onToggle = { enabled -> onToggleSchedule(schedule.id, enabled) },
                            onDelete = { onDeleteSchedule(schedule.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleItemRow(
    schedule: ActiveSchedule,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = schedule.label,
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = ScheduleFormatting.formatDaysMask(schedule.daysOfWeekMask),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = ScheduleFormatting.formatTimeRange(
                        startMinute = schedule.startMinute,
                        endMinute = schedule.endMinute,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "시간대 수정",
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "시간대 삭제",
                    )
                }
                Switch(
                    checked = schedule.enabled,
                    onCheckedChange = onToggle,
                )
            }
        }
    }
}

@Composable
private fun CallFilterOptionsCard(
    excludeSavedContacts: Boolean,
    includeRejectedCalls: Boolean,
    onToggleExcludeContacts: (Boolean) -> Unit,
    onToggleIncludeRejected: (Boolean) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "자동 발송 필터",
                style = MaterialTheme.typography.titleMedium,
            )

            SwitchSettingRow(
                title = "연락처 저장 번호 제외",
                subtitle = "기기에 저장된 연락처에서 온 부재중 전화에는 자동 문자를 발송하지 않습니다.",
                checked = excludeSavedContacts,
                onCheckedChange = onToggleExcludeContacts,
            )

            HorizontalDivider()

            SwitchSettingRow(
                title = "직접 수신 거절 전화 포함",
                subtitle = "기본값은 꺼짐(OFF)입니다. 켜면 통화를 직접 거절한 경우에도 부재중과 동일하게 자동 문자를 발송합니다.",
                checked = includeRejectedCalls,
                onCheckedChange = onToggleIncludeRejected,
            )
        }
    }
}

@Composable
private fun ExcludedNumbersCard(
    excludedNumbers: List<ExcludedNumberUiItem>,
    inputError: String?,
    onInputChanged: () -> Unit,
    onAddExcludedNumber: (String, String) -> Boolean,
    onDeleteExcludedNumber: (Long) -> Unit,
) {
    var phoneInput by remember { mutableStateOf("") }
    var memoInput by remember { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "지정 제외 번호 (${excludedNumbers.size})",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "등록된 번호에서 부재중 전화가 와도 자동 문자를 보내지 않습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = phoneInput,
                onValueChange = {
                    phoneInput = it
                    if (inputError != null) {
                        onInputChanged()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = inputError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                label = { Text(text = "전화번호") },
                placeholder = { Text(text = "010-1234-5678") },
                supportingText = if (inputError != null) {
                    { Text(text = inputError) }
                } else {
                    null
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = memoInput,
                    onValueChange = { memoInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(text = "메모 (선택)") },
                    placeholder = { Text(text = "예: 가족, 택배") },
                )

                Button(
                    onClick = {
                        if (onAddExcludedNumber(phoneInput, memoInput)) {
                            phoneInput = ""
                            memoInput = ""
                        }
                    },
                ) {
                    Text(text = "추가")
                }
            }

            if (excludedNumbers.isEmpty()) {
                Text(
                    text = "지정된 제외 번호가 없습니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    excludedNumbers.forEach { entry ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = entry.formattedNumber,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    if (entry.memo.isNotBlank()) {
                                        Text(
                                            text = entry.memo,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteExcludedNumber(entry.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "제외 번호 삭제",
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun PrivacyPolicyNoticeCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "개인정보 보호 및 발송 정책",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Text(
                text = "010 번호만 자동 발송 · 기록은 마스킹 후 24시간 자동 삭제 · 외부 전송 없음",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = "동일 번호에는 10분 이내 중복 발송을 차단하며, 전화번호 감지와 프롬프트 생성은 모두 기기 내부에서만 처리됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
            )
        }
    }
}
