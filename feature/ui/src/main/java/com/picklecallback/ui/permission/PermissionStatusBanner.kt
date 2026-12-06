package com.picklecallback.ui.permission

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.picklecallback.ui.theme.LocalPickleStatusColors

/**
 * Compact warning banner shown on Home only while a runtime permission is missing
 * or battery optimization is still on. Both conditions share one warning surface.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermissionStatusBanner(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var missingPermissions by remember(context) {
        mutableStateOf(PermissionHelper.missingRuntimePermissions(context))
    }
    var isIgnoringBatteryOptimizations by remember(context) {
        mutableStateOf(PermissionHelper.isIgnoringBatteryOptimizations(context))
    }
    var hasRequestedOnce by remember { mutableStateOf(false) }

    fun refreshPermissionState() {
        missingPermissions = PermissionHelper.missingRuntimePermissions(context)
        isIgnoringBatteryOptimizations = PermissionHelper.isIgnoringBatteryOptimizations(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        hasRequestedOnce = true
        refreshPermissionState()
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val needsPermissions = missingPermissions.isNotEmpty()
    val needsBattery = !isIgnoringBatteryOptimizations
    if (!needsPermissions && !needsBattery) {
        return
    }

    val statusColors = LocalPickleStatusColors.current
    val fg = statusColors.onWarningContainer

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = statusColors.warningContainer,
            contentColor = fg,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (needsPermissions) {
                val labels = missingPermissions.joinToString(" · ") {
                    PermissionHelper.permissionDisplayName(it)
                }
                BannerMessage(
                    icon = Icons.Rounded.Shield,
                    title = "필수 권한이 필요합니다",
                    body = "부재중 감지와 자동 문자 발송에 필요해요. 누락: $labels",
                )
            }
            if (needsBattery) {
                BannerMessage(
                    icon = Icons.Rounded.BatteryAlert,
                    title = if (needsPermissions) null else "배터리 최적화 해제 권장",
                    body = "배터리 최적화를 해제하면 백그라운드에서도 안정적으로 동작합니다.",
                )
            }

            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (needsPermissions) {
                    BannerButton(
                        text = "권한 허용",
                        filled = true,
                        contentColor = fg,
                        onClick = { permissionLauncher.launch(missingPermissions.toTypedArray()) },
                    )
                    if (hasRequestedOnce) {
                        BannerButton(
                            text = "앱 설정",
                            filled = false,
                            contentColor = fg,
                            onClick = { PermissionHelper.openAppDetailsSettings(context) },
                        )
                    }
                }
                if (needsBattery) {
                    BannerButton(
                        text = "배터리 설정",
                        filled = !needsPermissions,
                        contentColor = fg,
                        onClick = { PermissionHelper.openBatteryOptimizationSettings(context) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BannerMessage(
    icon: ImageVector,
    title: String?,
    body: String,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (title != null) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
            }
            Text(text = body, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BannerButton(
    text: String,
    filled: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
) {
    val padding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
    val sizeModifier = Modifier.heightIn(min = 36.dp)
    if (filled) {
        Button(
            onClick = onClick,
            modifier = sizeModifier,
            contentPadding = padding,
            colors = ButtonDefaults.buttonColors(
                containerColor = contentColor,
                contentColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = sizeModifier,
            contentPadding = padding,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor),
            border = BorderStroke(1.dp, contentColor.copy(alpha = 0.5f)),
        ) {
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}
