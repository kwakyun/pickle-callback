package com.picklecallback.ui.message

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TopAppBarDefaults
import com.picklecallback.ui.theme.LocalPickleStatusColors
import com.picklecallback.ui.theme.NestedSurface
import com.picklecallback.ui.theme.PickleSectionCard
import com.picklecallback.ui.theme.PickleShapeTokens
import com.picklecallback.ui.theme.SectionHeader
import com.picklecallback.ui.theme.StatusPill
import com.picklecallback.ui.theme.tabular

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
    val statusColors = LocalPickleStatusColors.current
    PickleSectionCard {
        SectionHeader(
            title = "자동 발송 사과 문자",
            trailing = {
                StatusPill(
                    text = "${uiState.smsLength} / ${uiState.smsMaxSingleLength}자",
                    containerColor = if (uiState.isSmsOverLimit) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        statusColors.successContainer
                    },
                    contentColor = if (uiState.isSmsOverLimit) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        statusColors.onSuccessContainer
                    },
                    tabularText = true,
                )
            },
        )

        OutlinedTextField(
            value = uiState.smsDraft,
            onValueChange = onSmsChanged,
            modifier = Modifier.fillMaxWidth(),
            shape = PickleShapeTokens.Input,
            textStyle = MaterialTheme.typography.bodyLarge,
            minLines = 2,
            maxLines = 4,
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

        EditorActionsRow(
            resetLabel = "기본 문구 복원",
            onReset = onResetSms,
            onSave = onSaveSms,
            saveEnabled = uiState.hasUnsavedSmsChanges && uiState.smsDraft.isNotBlank(),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PicklePromptEditorCard(
    uiState: MessageUiState,
    onPromptChanged: (String) -> Unit,
    onResetPrompt: () -> Unit,
    onSavePrompt: () -> Unit,
) {
    var isPreviewExpanded by remember { mutableStateOf(true) }

    PickleSectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(title = "피클 에이전트 콜백 프롬프트")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "치환 변수",
                    modifier = Modifier.align(Alignment.CenterVertically),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PlaceholderChip(token = DefaultTemplates.PLACEHOLDER_PHONE, meaning = "전화번호")
                PlaceholderChip(token = DefaultTemplates.PLACEHOLDER_MISSED_TIME, meaning = "부재중 시각")
            }
        }

        OutlinedTextField(
            value = uiState.promptDraft,
            onValueChange = onPromptChanged,
            modifier = Modifier.fillMaxWidth(),
            shape = PickleShapeTokens.Input,
            textStyle = MaterialTheme.typography.bodyMedium,
            minLines = 4,
            maxLines = 7,
            label = { Text(text = "프롬프트 템플릿") },
        )

        NestedSurface {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isPreviewExpanded = !isPreviewExpanded }
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "샘플 치환 미리보기 (${DefaultTemplates.SAMPLE_TEST_PHONE})",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = if (isPreviewExpanded) "접기" else "펼치기",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isPreviewExpanded) {
                    Text(
                        text = uiState.promptPreview,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        EditorActionsRow(
            resetLabel = "기본 프롬프트 복원",
            onReset = onResetPrompt,
            onSave = onSavePrompt,
            saveEnabled = uiState.hasUnsavedPromptChanges && uiState.promptDraft.isNotBlank(),
        )
    }
}

@Composable
private fun PlaceholderChip(token: String, meaning: String) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text = "$token $meaning",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun EditorActionsRow(
    resetLabel: String,
    onReset: () -> Unit,
    onSave: () -> Unit,
    saveEnabled: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onReset) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = resetLabel)
        }

        Button(
            onClick = onSave,
            enabled = saveEnabled,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Text(text = "저장")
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
    val hasSelectedApp = uiState.selectedPicklePackage.isNotBlank()

    PickleSectionCard {
        SectionHeader(title = "피클 앱 연결 및 테스트")

        NestedSurface {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = PickleShapeTokens.IconBadge,
                    color = if (hasSelectedApp) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (hasSelectedApp) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (hasSelectedApp) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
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
                            "알림 탭 시 실행할 앱을 선택해 주세요."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (hasSelectedApp) {
                        IconButton(onClick = onClearApp) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "연결 해제",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPicker,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(text = if (hasSelectedApp) "변경" else "앱 선택")
                    }
                }
            }
        }

        FilledTonalButton(
            onClick = onSendTestNotification,
            enabled = !uiState.isSendingTest,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        ) {
            if (uiState.isSendingTest) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "테스트 알림 보내기")
        }

        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(14.dp),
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
                    shape = PickleShapeTokens.Input,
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
