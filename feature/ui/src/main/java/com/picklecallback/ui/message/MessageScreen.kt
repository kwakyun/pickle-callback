package com.picklecallback.ui.message

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picklecallback.model.DefaultTemplates
import com.picklecallback.model.InstalledAppInfo

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageScreen(
    modifier: Modifier = Modifier,
    viewModel: MessageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAppPickerDialog by remember { mutableStateOf(false) }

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
                        text = "문자·피클 설정",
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
            item(key = "sms_editor_card") {
                SmsTemplateEditorCard(
                    uiState = uiState,
                    onSmsChanged = viewModel::onSmsDraftChanged,
                    onResetSms = viewModel::resetSmsTemplate,
                    onSaveSms = viewModel::saveSmsTemplate,
                )
            }

            item(key = "prompt_editor_card") {
                PicklePromptEditorCard(
                    uiState = uiState,
                    onPromptChanged = viewModel::onPromptDraftChanged,
                    onResetPrompt = viewModel::resetPromptTemplate,
                    onSavePrompt = viewModel::savePromptTemplate,
                )
            }

            item(key = "pickle_app_card") {
                PickleAppConnectionCard(
                    uiState = uiState,
                    onOpenPicker = {
                        viewModel.refreshInstalledApps()
                        showAppPickerDialog = true
                    },
                    onClearApp = viewModel::clearPickleApp,
                    onSendTestNotification = viewModel::sendTestNotification,
                )
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showAppPickerDialog) {
        InstalledAppPickerDialog(
            apps = uiState.installedApps,
            selectedPackage = uiState.selectedPicklePackage,
            isLoading = uiState.isLoadingApps,
            onDismiss = { showAppPickerDialog = false },
            onSelectApp = { app ->
                viewModel.selectPickleApp(app)
                showAppPickerDialog = false
            },
        )
    }
}

@Composable
private fun SmsTemplateEditorCard(
    uiState: MessageUiState,
    onSmsChanged: (String) -> Unit,
    onResetSms: () -> Unit,
    onSaveSms: () -> Unit,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "자동 발송 사과 문자",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${uiState.smsLength} / ${uiState.smsMaxSingleLength}자",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (uiState.isSmsOverLimit) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
            }

            OutlinedTextField(
                value = uiState.smsDraft,
                onValueChange = onSmsChanged,
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                isError = uiState.isSmsOverLimit,
                label = { Text(text = "상대방에게 보낼 안내 문구") },
                supportingText = {
                    if (uiState.isSmsOverLimit) {
                        Text(
                            text = "70자를 초과해 분할 발송 또는 장문(LMS, 예상 ${uiState.smsSegmentCount}건)으로 전송될 수 있습니다.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        Text(text = "한글 기준 70자 이내로 작성하면 단문(SMS) 1건으로 깔끔하게 발송됩니다.")
                    }
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onResetSms) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "기본 문구 복원")
                }

                Button(
                    onClick = onSaveSms,
                    enabled = uiState.hasUnsavedSmsChanges && uiState.smsDraft.isNotBlank(),
                ) {
                    Text(text = "저장")
                }
            }
        }
    }
}

@Composable
private fun PicklePromptEditorCard(
    uiState: MessageUiState,
    onPromptChanged: (String) -> Unit,
    onResetPrompt: () -> Unit,
    onSavePrompt: () -> Unit,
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
                text = "피클 에이전트 콜백 프롬프트",
                style = MaterialTheme.typography.titleMedium,
            )

            Text(
                text = "치환 변수 ${DefaultTemplates.PLACEHOLDER_PHONE}(전화번호), ${DefaultTemplates.PLACEHOLDER_MISSED_TIME}(부재중 시각)를 사용할 수 있습니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = uiState.promptDraft,
                onValueChange = onPromptChanged,
                modifier = Modifier.fillMaxWidth(),
                minLines = 6,
                maxLines = 12,
                label = { Text(text = "프롬프트 템플릿") },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onResetPrompt) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "기본 프롬프트 복원")
                }

                Button(
                    onClick = onSavePrompt,
                    enabled = uiState.hasUnsavedPromptChanges && uiState.promptDraft.isNotBlank(),
                ) {
                    Text(text = "저장")
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "샘플 치환 미리보기 (${DefaultTemplates.SAMPLE_TEST_PHONE})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = uiState.promptPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun PickleAppConnectionCard(
    uiState: MessageUiState,
    onOpenPicker: () -> Unit,
    onClearApp: () -> Unit,
    onSendTestNotification: () -> Unit,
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
                text = "피클 앱 연결 및 테스트",
                style = MaterialTheme.typography.titleMedium,
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val hasSelectedApp = uiState.selectedPicklePackage.isNotBlank()
                        Text(
                            text = when {
                                !hasSelectedApp -> "연결된 피클 앱 없음"
                                !uiState.selectedPickleAppLabel.isNullOrBlank() -> uiState.selectedPickleAppLabel
                                else -> "선택된 앱 (패키지)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (hasSelectedApp) {
                                uiState.selectedPicklePackage
                            } else {
                                "알림 탭 시 실행할 피클 앱을 선택해 주세요."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (uiState.selectedPicklePackage.isNotBlank()) {
                            IconButton(onClick = onClearApp) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "연결 해제",
                                )
                            }
                        }
                        OutlinedButton(onClick = onOpenPicker) {
                            Text(text = if (uiState.selectedPicklePackage.isBlank()) "앱 선택" else "변경")
                        }
                    }
                }
            }

            HorizontalDivider()

            FilledTonalButton(
                onClick = onSendTestNotification,
                enabled = !uiState.isSendingTest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Notifications,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "테스트 알림 보내기")
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "실제 문자는 발송되지 않으며, 샘플 번호(${DefaultTemplates.SAMPLE_TEST_PHONE})로 알림 → 프롬프트 복사 → 피클 앱 실행 흐름만 테스트합니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun InstalledAppPickerDialog(
    apps: List<InstalledAppInfo>,
    selectedPackage: String,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filteredApps = remember(apps, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            apps
        } else {
            apps.filter { app ->
                app.label.contains(trimmed, ignoreCase = true) ||
                    app.packageName.contains(trimmed, ignoreCase = true)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = "피클 앱 선택") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text(text = "앱 이름 또는 패키지명 검색") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "검색어 지우기",
                                )
                            }
                        }
                    },
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 340.dp),
                ) {
                    when {
                        isLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        filteredApps.isEmpty() -> {
                            Text(
                                text = if (apps.isEmpty()) {
                                    "실행 가능한 설치 앱을 찾지 못했습니다."
                                } else {
                                    "검색 결과가 없습니다."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        else -> {
                            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                                items(
                                    items = filteredApps,
                                    key = { it.packageName },
                                ) { app ->
                                    val isSelected = app.packageName == selectedPackage
                                    ListItem(
                                        headlineContent = {
                                            Text(
                                                text = app.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        supportingContent = {
                                            Text(
                                                text = app.packageName,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        },
                                        trailingContent = {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "선택됨",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        },
                                        modifier = Modifier.clickable { onSelectApp(app) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "닫기")
            }
        },
    )
}
