package com.picklecallback.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.picklecallback.ui.theme.NestedSurface
import com.picklecallback.ui.theme.PickleSectionCard
import com.picklecallback.ui.theme.PickleShapeTokens
import com.picklecallback.ui.theme.SectionHeader
import com.picklecallback.ui.theme.SoftDivider
import com.picklecallback.ui.theme.SwitchSettingRow
import com.picklecallback.ui.theme.tabular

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
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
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
    PickleSectionCard {
        SwitchSettingRow(
            title = "지정 시간대만 동작",
            subtitle = if (scheduleModeEnabled) {
                "아래에서 켜져 있는 요일·시간대에만 자동 문자를 보냅니다."
            } else {
                "꺼져 있으면 시간대와 관계없이 항상 동작합니다."
            },
            checked = scheduleModeEnabled,
            onCheckedChange = onToggleScheduleMode,
            titleStyle = MaterialTheme.typography.titleMedium,
        )

        SoftDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "등록된 동작 시간대 (${schedules.size})",
                style = MaterialTheme.typography.titleSmall,
            )
            FilledTonalButton(
                onClick = onAddSchedule,
                contentPadding = PaddingValues(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "시간대 추가", style = MaterialTheme.typography.labelLarge)
            }
        }

        if (schedules.isEmpty()) {
            NestedSurface {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "등록된 시간대가 없습니다. 수업이나 회의 시간을 추가해 보세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            // Slots only take effect while schedule mode is on; dim them otherwise.
            Column(
                modifier = Modifier.alpha(if (scheduleModeEnabled) 1f else 0.6f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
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

@Composable
private fun ScheduleItemRow(
    schedule: ActiveSchedule,
    onEdit: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    NestedSurface {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                    style = MaterialTheme.typography.labelLarge.tabular(),
                    color = if (schedule.enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "${schedule.label} 수정",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = "${schedule.label} 삭제",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
    PickleSectionCard {
        SectionHeader(title = "자동 발송 필터")

        SwitchSettingRow(
            title = "연락처 저장 번호 제외",
            subtitle = "연락처에 등록된 번호에는 자동 문자를 보내지 않습니다.",
            checked = excludeSavedContacts,
            onCheckedChange = onToggleExcludeContacts,
        )

        SoftDivider()

        SwitchSettingRow(
            title = "직접 수신 거절 전화 포함",
            subtitle = "기본값은 꺼짐입니다. 켜면 직접 거절한 전화에도 자동 문자를 보냅니다.",
            checked = includeRejectedCalls,
            onCheckedChange = onToggleIncludeRejected,
        )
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

    val submit = {
        if (onAddExcludedNumber(phoneInput, memoInput)) {
            phoneInput = ""
            memoInput = ""
        }
    }

    PickleSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SectionHeader(title = "지정 제외 번호 (${excludedNumbers.size})")
            Text(
                text = "등록된 번호에서 부재중 전화가 와도 자동 문자를 보내지 않습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = phoneInput,
            onValueChange = {
                phoneInput = it
                if (inputError != null) {
                    onInputChanged()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = PickleShapeTokens.Input,
            singleLine = true,
            isError = inputError != null,
            textStyle = MaterialTheme.typography.bodyLarge.tabular(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Phone,
                imeAction = ImeAction.Next,
            ),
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
                shape = PickleShapeTokens.Input,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                label = { Text(text = "메모 (선택)") },
                placeholder = { Text(text = "예: 가족, 택배") },
            )

            Button(
                onClick = submit,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .heightIn(min = 48.dp),
                enabled = phoneInput.isNotBlank(),
            ) {
                Text(text = "추가")
            }
        }

        if (excludedNumbers.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                excludedNumbers.forEach { entry ->
                    ExcludedNumberRow(
                        entry = entry,
                        onDelete = { onDeleteExcludedNumber(entry.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExcludedNumberRow(
    entry: ExcludedNumberUiItem,
    onDelete: () -> Unit,
) {
    NestedSurface {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = entry.formattedNumber,
                    style = MaterialTheme.typography.titleSmall.tabular(),
                )
                if (entry.memo.isNotBlank()) {
                    Text(
                        text = " · ${entry.memo}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "${entry.formattedNumber} 삭제",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PrivacyPolicyNoticeCard() {
    PickleSectionCard(
        containerColor = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        verticalSpacing = 6,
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
            style = MaterialTheme.typography.labelMedium,
        )
        Text(
            text = "같은 번호에는 10분 이내 중복 발송을 막고, 모든 처리는 기기 안에서만 이루어집니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
        )
    }
}
