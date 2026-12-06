package com.picklecallback.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picklecallback.model.CallbackStatus
import com.picklecallback.ui.permission.PermissionStatusBanner
import com.picklecallback.ui.theme.CountBadge
import com.picklecallback.ui.theme.LocalPickleStatusColors
import com.picklecallback.ui.theme.PickleShapeTokens
import com.picklecallback.ui.theme.StatusPill
import com.picklecallback.ui.theme.tabular

private const val STATE_CHANGE_MILLIS = 220

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "부재중 피클 콜백",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "master_toggle_card") {
                MasterToggleCard(
                    uiState = uiState,
                    onToggleAutoReply = viewModel::toggleAutoReply,
                )
            }

            item(key = "permission_banner") {
                PermissionStatusBanner()
            }

            item(key = "recent_logs_header") {
                RecentLogsHeader(count = uiState.recentLogs.size)
            }

            if (uiState.recentLogs.isEmpty()) {
                item(key = "empty_logs_state") {
                    EmptyLogsCard()
                }
            } else {
                items(
                    items = uiState.recentLogs,
                    key = { it.id },
                ) { item ->
                    CallbackLogCard(item = item)
                }
                item(key = "retention_note") {
                    RetentionNote()
                }
            }
        }
    }
}

@Composable
private fun MasterToggleCard(
    uiState: HomeUiState,
    onToggleAutoReply: (Boolean) -> Unit,
) {
    val isActiveNow = uiState.activeStatusType == ActiveStatusType.ALWAYS_ACTIVE ||
        uiState.activeStatusType == ActiveStatusType.SCHEDULE_ACTIVE

    val cardContainerColor by animateColorAsState(
        targetValue = if (isActiveNow) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = tween(STATE_CHANGE_MILLIS),
        label = "heroContainer",
    )
    val cardContentColor = if (isActiveNow) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = cardContainerColor,
            contentColor = cardContentColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ActiveStatusBadge(
                        statusType = uiState.activeStatusType,
                        scheduleLabel = uiState.activeScheduleLabel,
                    )
                    Text(
                        text = "부재중 자동 대응",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = uiState.autoReplyEnabled,
                    onCheckedChange = onToggleAutoReply,
                    modifier = Modifier.semantics {
                        contentDescription = "부재중 자동 대응 켜기 또는 끄기"
                    },
                )
            }

            Text(
                text = heroDescription(uiState.activeStatusType),
                style = MaterialTheme.typography.bodyMedium,
                color = cardContentColor.copy(alpha = 0.85f),
            )
        }
    }
}

private fun heroDescription(statusType: ActiveStatusType): String = when (statusType) {
    ActiveStatusType.ALWAYS_ACTIVE ->
        "010 부재중 전화 발생 시 안내 문자를 자동 발송하고 피클 콜백 알림을 띄웁니다."
    ActiveStatusType.SCHEDULE_ACTIVE ->
        "현재 지정된 동작 시간대에 해당해 부재중 자동 대응이 동작 중입니다."
    ActiveStatusType.WAITING_OUTSIDE_SCHEDULE ->
        "자동 대응이 켜져 있지만 지금은 동작 시간대 밖이라 대기 중입니다."
    ActiveStatusType.OFF ->
        "자동 대응이 꺼져 있습니다. 스위치를 켜면 즉시 동작합니다."
}

@Composable
private fun ActiveStatusBadge(
    statusType: ActiveStatusType,
    scheduleLabel: String?,
) {
    val statusColors = LocalPickleStatusColors.current
    when (statusType) {
        ActiveStatusType.ALWAYS_ACTIVE, ActiveStatusType.SCHEDULE_ACTIVE -> {
            val label = when {
                statusType == ActiveStatusType.ALWAYS_ACTIVE -> "항상 동작 중"
                scheduleLabel.isNullOrBlank() -> "지정 스케줄 활성 중"
                else -> "$scheduleLabel 활성 중"
            }
            // On the mint hero card a surface-coloured pill reads crisper than mint-on-mint.
            StatusPill(
                text = label,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = statusColors.onSuccessContainer,
                icon = Icons.Rounded.CheckCircle,
            )
        }
        ActiveStatusType.WAITING_OUTSIDE_SCHEDULE -> StatusPill(
            text = "대기 중 (시간대 외)",
            containerColor = statusColors.warningContainer,
            contentColor = statusColors.onWarningContainer,
        )
        ActiveStatusType.OFF -> StatusPill(
            text = "꺼짐",
            containerColor = statusColors.neutralContainer,
            contentColor = statusColors.onNeutralContainer,
        )
    }
}

@Composable
private fun RecentLogsHeader(count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "최근 24시간 부재중 대응 기록",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false),
        )
        CountBadge(text = "${count}건")
    }
}

@Composable
private fun CallbackLogCard(
    item: CallbackLogUiItem,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = PickleShapeTokens.IconBadge,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.CallMissed,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.maskedNumber,
                        style = MaterialTheme.typography.titleSmall.tabular(),
                    )
                    val meta = if (item.reasonText.isNullOrBlank()) {
                        item.timeText
                    } else {
                        "${item.timeText} · ${item.reasonText}"
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            LogStatusChip(status = item.status)
        }
    }
}

@Composable
private fun LogStatusChip(
    status: CallbackStatus,
) {
    val statusColors = LocalPickleStatusColors.current
    val (label, bgColor, fgColor) = when (status) {
        CallbackStatus.SENT -> Triple(
            "발송됨",
            statusColors.successContainer,
            statusColors.onSuccessContainer,
        )
        CallbackStatus.SENDING -> Triple(
            "발송 중",
            statusColors.infoContainer,
            statusColors.onInfoContainer,
        )
        CallbackStatus.FAILED -> Triple(
            "실패",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        CallbackStatus.SKIPPED -> Triple(
            "제외됨",
            statusColors.neutralContainer,
            statusColors.onNeutralContainer,
        )
    }

    StatusPill(
        text = label,
        containerColor = bgColor,
        contentColor = fgColor,
    )
}

@Composable
private fun RetentionNote() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Lock,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "번호는 마스킹되어 저장되며 24시간 후 자동 삭제됩니다.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyLogsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(
                shape = PickleShapeTokens.IconBadge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "최근 24시간 부재중 대응 기록이 없습니다",
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "부재중 전화가 감지되면 마스킹된 번호와 처리 결과가\n이곳에 표시되며 24시간 후 자동 삭제됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
