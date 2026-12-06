package com.antigravity.hidbridge.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object TrackpadRoute : NavKey
@Serializable data object PhoneKbRoute : NavKey
@Serializable data object KeyboardRoute : NavKey
@Serializable data object GamepadRoute : NavKey
@Serializable data object RemoteRoute : NavKey
@Serializable data object ConnectRoute : NavKey

enum class BridgeDestination(
    val route: NavKey,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val prefersLandscape: Boolean = false,
    val showInCompactBottomBar: Boolean = true,
) {
    TRACKPAD(
        route = TrackpadRoute,
        label = "Trackpad",
        selectedIcon = Icons.Filled.TouchApp,
        unselectedIcon = Icons.Outlined.TouchApp,
    ),
    PHONE_KB(
        route = PhoneKbRoute,
        label = "Phone KB",
        selectedIcon = Icons.Filled.PhoneAndroid,
        unselectedIcon = Icons.Outlined.PhoneAndroid,
    ),
    KEYBOARD(
        route = KeyboardRoute,
        label = "Keyboard",
        selectedIcon = Icons.Filled.Keyboard,
        unselectedIcon = Icons.Outlined.Keyboard,
        prefersLandscape = true,
        showInCompactBottomBar = false, // Accessible from Mode Switcher & Phone KB ("Landscape KB")
    ),
    GAMEPAD(
        route = GamepadRoute,
        label = "Gamepad",
        selectedIcon = Icons.Filled.SportsEsports,
        unselectedIcon = Icons.Outlined.SportsEsports,
        prefersLandscape = true,
    ),
    REMOTE(
        route = RemoteRoute,
        label = "Remote",
        selectedIcon = Icons.Filled.SettingsRemote,
        unselectedIcon = Icons.Outlined.SettingsRemote,
    ),
    CONNECT(
        route = ConnectRoute,
        label = "Connect",
        selectedIcon = Icons.Filled.BluetoothConnected,
        unselectedIcon = Icons.Outlined.Bluetooth,
    );

    companion object {
        fun fromShortcutExtra(mode: String?): BridgeDestination = when (mode?.lowercase()) {
            "phone_kb", "phonekb" -> PHONE_KB
            "keyboard" -> KEYBOARD
            "gamepad" -> GAMEPAD
            "remote" -> REMOTE
            "connect" -> CONNECT
            else -> TRACKPAD
        }
    }
}

/** Single-top back stack manager keeping [TrackpadRoute] anchored at index 0 for predictable Android Back behavior. */
object BridgeBackStack {
    fun initialRoutes(initialDestination: BridgeDestination): List<NavKey> =
        if (initialDestination == BridgeDestination.TRACKPAD) {
            listOf(TrackpadRoute)
        } else {
            listOf(TrackpadRoute, initialDestination.route)
        }

    fun navigate(backStack: MutableList<NavKey>, destination: BridgeDestination) {
        val target = destination.route
        if (backStack.lastOrNull() == target) return
        if (backStack.isEmpty()) {
            backStack.add(TrackpadRoute)
        }
        if (target == TrackpadRoute) {
            while (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
            if (backStack[0] != TrackpadRoute) {
                backStack[0] = TrackpadRoute
            }
            return
        }
        for (i in backStack.lastIndex downTo 1) {
            if (backStack[i] == target) {
                backStack.removeAt(i)
            }
        }
        backStack.add(target)
    }

    fun popPrevious(backStack: MutableList<NavKey>): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeAt(backStack.lastIndex)
        return true
    }
}
