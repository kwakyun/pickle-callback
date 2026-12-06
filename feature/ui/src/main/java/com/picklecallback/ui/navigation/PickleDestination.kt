package com.picklecallback.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class PickleDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    HOME(
        route = "home",
        label = "홈",
        icon = Icons.Rounded.Home,
    ),
    MESSAGE(
        route = "message",
        label = "문자·피클",
        icon = Icons.Rounded.Email,
    ),
    RULES(
        route = "rules",
        label = "규칙",
        icon = Icons.Rounded.Settings,
    ),
}
