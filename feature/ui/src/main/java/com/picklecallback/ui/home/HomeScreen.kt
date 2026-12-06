package com.picklecallback.ui.home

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Phone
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.picklecallback.model.CallbackStatus
import com.picklecallback.ui.permission.PermissionStatusBanner
import com.picklecallback.ui.theme.LocalPickleStatusColors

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
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "최근 24시간 부재중 대응 기록",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "${uiState.recentLogs.size}건",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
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

    val cardContainerColor = if (isActiveNow) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "부재중 자동 대응",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    ActiveStatusBadge(
                        statusType = uiState.activeStatusType,
                        scheduleLabel = uiState.activeScheduleLabel,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = uiState.autoReplyEnabled,
                    onCheckedChange = onToggleAutoReply,
                )
            }

            val description = when (uiState.activeStatusType) {
                ActiveStatusType.ALWAYS_ACTIVE ->
                    "010 부재중 전화 발생 시 안내 문자를 자동 발송하고 피클 콜백 알림을 띄웁니다."
                ActiveStatusType.SCHEDULE_ACTIVE ->
                    "현재 지정된 동작 시간대에 해당해 부재중 자동 대응이 동작 중입니다."
                ActiveStatusType.WAITING_OUTSIDE_SCHEDULE ->
                    "자동 대응이 켜져 있지만 현재는 설정된 동작 시간대 외이므로 대기 중입니다."
                ActiveStatusType.OFF ->
                    "자동 대응이 꺼져 있습니다. 스위치를 켜면 부재중 시 안내 문자를 보냅니다."
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = cardContentColor.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun ActiveStatusBadge(
    statusType: ActiveStatusType,
    scheduleLabel: String?,
) {
    val statusColors = LocalPickleStatusColors.current
    val (label, containerColor, contentColor) = when (statusType) {
        ActiveStatusType.ALWAYS_ACTIVE -> Triple(
            "항상 동작 중",
            statusColors.successContainer,
            statusColors.onSuccessContainer,
        )
        ActiveStatusType.SCHEDULE_ACTIVE -> {
            val scheduleText = if (scheduleLabel.isNullOrBlank()) {
                "지정 스케줄 활성 중"
            } else {
                "$scheduleLabel 활성 중"
            }
            Triple(
                scheduleText,
                statusColors.successContainer,
                statusColors.onSuccessContainer,
            )
        }
        ActiveStatusType.WAITING_OUTSIDE_SCHEDULE -> Triple(
            "대기 중 (시간대 외)",
            statusColors.warningContainer,
            statusColors.onWarningContainer,
        )
        ActiveStatusType.OFF -> Triple(
            "꺼짐",
            statusColors.neutralContainer,
            statusColors.onNeutralContainer,
        )
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (statusType == ActiveStatusType.ALWAYS_ACTIVE || statusType == ActiveStatusType.SCHEDULE_ACTIVE) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun CallbackLogCard(
    item: CallbackLogUiItem,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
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
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Phone,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.maskedNumber,
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = item.timeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!item.reasonText.isNullOrBlank()) {
                        Text(
                            text = item.reasonText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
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
private fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        contentColor = contentColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun EmptyLogsCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
            Text(
                text = "최근 24시간 부재중 대응 기록이 없습니다",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = "부재중 전화가 감지되면 마스킹된 번호와 처리 결과가 이곳에 표시되며 24시간 후 자동 삭제됩니다.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
