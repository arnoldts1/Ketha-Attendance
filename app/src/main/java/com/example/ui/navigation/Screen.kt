package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.ContactPage
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    object Attendance : Screen(
        route = "attendance",
        title = "Tap Card",
        selectedIcon = Icons.Filled.Nfc,
        unselectedIcon = Icons.Outlined.Nfc
    )

    object Register : Screen(
        route = "register",
        title = "Register",
        selectedIcon = Icons.Filled.ContactPage,
        unselectedIcon = Icons.Outlined.ContactPage
    )

    object Logs : Screen(
        route = "logs",
        title = "Daily Logs",
        selectedIcon = Icons.Filled.Assignment,
        unselectedIcon = Icons.Outlined.Assignment
    )

    object Holidays : Screen(
        route = "holidays",
        title = "Holidays",
        selectedIcon = Icons.Filled.EventBusy,
        unselectedIcon = Icons.Outlined.EventBusy
    )

    object Settings : Screen(
        route = "settings",
        title = "Settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings
    )

    companion object {
        val bottomNavItems = listOf(
            Attendance,
            Register,
            Logs,
            Holidays,
            Settings
        )
    }
}
