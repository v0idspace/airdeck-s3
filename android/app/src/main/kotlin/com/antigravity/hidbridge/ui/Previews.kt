package com.antigravity.hidbridge.ui

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.antigravity.hidbridge.ble.BleControllerSnapshot
import com.antigravity.hidbridge.ble.BleLinkState
import com.antigravity.hidbridge.ble.HidProtocol
import com.antigravity.hidbridge.ui.BridgeUiState
import com.antigravity.hidbridge.ui.TrackpadUiTelemetry
import com.antigravity.hidbridge.ui.connect.ConnectSettingsScreen
import com.antigravity.hidbridge.ui.gamepad.GamepadScreen
import com.antigravity.hidbridge.ui.keyboard.LandscapeKeyboardScreen
import com.antigravity.hidbridge.ui.keyboard.PhoneKeyboardScreen
import com.antigravity.hidbridge.ui.remote.MediaShutterScreen
import com.antigravity.hidbridge.ui.theme.S3HIDBridgeTheme
import com.antigravity.hidbridge.ui.theme.ThemeMode
import com.antigravity.hidbridge.ui.trackpad.TrackpadScreen

private val sampleState = BridgeUiState(
    ble = BleControllerSnapshot(
        bluetoothEnabled = true,
        hasPermissions = true,
        linkState = BleLinkState.Ready("S3 HID Bridge", "A0:F2:62:F1:5B:EC"),
        hostStatus = HidProtocol.HostStatus(
            usbMounted = true,
            capsLock = true,
            linkEncrypted = true,
        ),
        packetsSent = 1240L,
    ),
)

@Preview(name = "Trackpad AMOLED Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Trackpad Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun TrackpadPreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.AMOLED, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            TrackpadScreen(
                uiState = sampleState,
                onMove = { _, _ -> },
                onScroll = { _, _ -> },
                onEdgeScroll = {},
                onEdgeStepScroll = {},
                onPinchZoom = {},
                onStepScroll = { _, _ -> },
                onClickButton = {},
                onHoldButton = { _, _ -> },
                onToggleDragLock = {},
                onResetAccumulator = {},
                onSetSensitivity = {},
                onSetScrollSpeed = {},
                onSetNaturalScroll = {},
                onSetInvertEdgeScroll = {},
                onSetTapToClick = {},
                onSetAirMouseEnabled = {},
                onSetAirMousePaused = {},
                onAirMouseLifecycle = { _, _ -> },
                onSetAirMouseSensitivity = {},
            )
        }
    }
}

@Preview(name = "Air Mouse Active", showBackground = true)
@Composable
private fun AirMousePreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            TrackpadScreen(
                uiState = sampleState.copy(
                    trackpad = TrackpadUiTelemetry(airMouseEnabled = true),
                ),
                onMove = { _, _ -> },
                onScroll = { _, _ -> },
                onEdgeScroll = {},
                onEdgeStepScroll = {},
                onPinchZoom = {},
                onStepScroll = { _, _ -> },
                onClickButton = {},
                onHoldButton = { _, _ -> },
                onToggleDragLock = {},
                onResetAccumulator = {},
                onSetSensitivity = {},
                onSetScrollSpeed = {},
                onSetNaturalScroll = {},
                onSetInvertEdgeScroll = {},
                onSetTapToClick = {},
                onSetAirMouseEnabled = {},
                onSetAirMousePaused = {},
                onAirMouseLifecycle = { _, _ -> },
                onSetAirMouseSensitivity = {},
            )
        }
    }
}

@Preview(name = "Landscape Keyboard", showBackground = true, widthDp = 840, heightDp = 390)
@Composable
private fun LandscapeKeyboardPreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            LandscapeKeyboardScreen(
                uiState = sampleState,
                onKeyDown = {},
                onKeyUp = {},
                onToggleStickyModifier = {},
                onSendComboTap = { _, _ -> },
                onSendTextBurst = {},
            )
        }
    }
}

@Preview(name = "Phone Keyboard Portrait", showBackground = true)
@Composable
private fun PhoneKeyboardPreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            PhoneKeyboardScreen(
                uiState = sampleState,
                onIncrementalDiff = { _, _ -> },
                onSendComboTap = { _, _ -> },
                onSendTextBurst = {},
                onOpenLandscapeKeyboard = {},
            )
        }
    }
}

@Preview(name = "Gamepad Landscape", showBackground = true, widthDp = 840, heightDp = 390)
@Composable
private fun GamepadPreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            GamepadScreen(
                uiState = sampleState,
                onLeftStick = { _, _ -> },
                onRightStick = { _, _ -> },
                onHatChanged = {},
                onButtonChanged = { _, _ -> },
                onToggleGyroSteering = {},
                onGyroLifecycle = {},
                onSelectProfile = {},
            )
        }
    }
}

@Preview(name = "Remote & Shutter", showBackground = true)
@Composable
private fun RemotePreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            MediaShutterScreen(
                uiState = sampleState,
                onTapKey = {},
                onConsumerTap = {},
                onToggleVolumeShutterIntercept = {},
            )
        }
    }
}

@Preview(name = "Connect & Settings", showBackground = true)
@Composable
private fun ConnectPreview() {
    S3HIDBridgeTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ConnectSettingsScreen(
                uiState = sampleState,
                onRefreshPermissions = {},
                onStartScan = {},
                onStopScan = {},
                onConnectDevice = { _, _ -> },
                onDisconnect = {},
                onForgetBond = {},
                onSetThemeMode = {},
                onSetDynamicColor = {},
                onSetAutoReconnect = {},
                onSetSensitivity = {},
                onSetPointerAcceleration = {},
                onSetScrollSpeed = {},
                onSetNaturalScroll = {},
                onSetInvertEdgeScroll = {},
                onSetTypingDelayMs = {},
                onSetHaptics = {},
                onSetKeepAwake = {},
                onSetLedBrightness = {},
            )
        }
    }
}
