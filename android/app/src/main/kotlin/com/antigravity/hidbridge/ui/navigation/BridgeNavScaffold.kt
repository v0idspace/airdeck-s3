package com.antigravity.hidbridge.ui.navigation

import android.app.Activity
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.antigravity.hidbridge.ui.BridgeViewModel
import com.antigravity.hidbridge.ui.components.BridgeTopBar
import com.antigravity.hidbridge.ui.components.CompactLandscapeStatusChipRow
import com.antigravity.hidbridge.ui.components.ModeSwitcherBottomSheet
import com.antigravity.hidbridge.ui.connect.ConnectSettingsScreen
import com.antigravity.hidbridge.ui.gamepad.GamepadScreen
import com.antigravity.hidbridge.ui.keyboard.LandscapeKeyboardScreen
import com.antigravity.hidbridge.ui.keyboard.PhoneKeyboardScreen
import com.antigravity.hidbridge.ui.remote.MediaShutterScreen
import com.antigravity.hidbridge.ui.trackpad.TrackpadScreen

@Composable
fun BridgeNavScaffold(
    viewModel: BridgeViewModel,
    initialDestination: BridgeDestination,
    windowSizeClass: WindowSizeClass,
    onDestinationChanged: (BridgeDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val backStack = rememberNavBackStack(*BridgeBackStack.initialRoutes(initialDestination).toTypedArray())
    var showModeSheet by remember { mutableStateOf(false) }

    val activeRoute = backStack.lastOrNull() ?: initialDestination.route
    val currentDest = BridgeDestination.entries.firstOrNull { it.route == activeRoute }
        ?: BridgeDestination.TRACKPAD
    val hasActiveHeldInputs = uiState.trackpad.activeButtonsMask != 0 ||
        uiState.trackpad.dragLockEnabled ||
        uiState.keyboard.stickyModifiers != 0 ||
        uiState.keyboard.heldModifiers != 0 ||
        uiState.keyboard.activeKeysCount > 0 ||
        uiState.gamepad.buttonsMask != 0

    val context = LocalContext.current
    val activity = context as? Activity

    // Notify Activity (e.g. for hardware volume shutter forwarding on Remote screen)
    LaunchedEffect(currentDest) {
        onDestinationChanged(currentDest)
    }

    // Dedicated Landscape orientation lock for Landscape Keyboard & Gamepad modes
    LaunchedEffect(currentDest) {
        activity?.requestedOrientation = if (currentDest.prefersLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Keep screen awake while on active HID controller surfaces when enabled
    val keepAwakeActive = uiState.settings.keepScreenAwake && currentDest != BridgeDestination.CONNECT
    DisposableEffect(activity, keepAwakeActive) {
        if (keepAwakeActive) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun navigateTo(dest: BridgeDestination) {
        BridgeBackStack.navigate(backStack, dest)
    }

    val isLandscapeDeck = currentDest.prefersLandscape
    val useNavRail = !isLandscapeDeck && windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
    val useBottomBar = !isLandscapeDeck && windowSizeClass.widthSizeClass == WindowWidthSizeClass.Compact

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
        topBar = {
            if (!isLandscapeDeck) {
                BridgeTopBar(
                    currentDestination = currentDest,
                    bleSnapshot = uiState.ble,
                    hasActiveHeldInputs = hasActiveHeldInputs,
                    onOpenModeMenu = { showModeSheet = true },
                    onOpenConnect = { navigateTo(BridgeDestination.CONNECT) },
                    onPanicRelease = viewModel::sendPanicRelease,
                )
            }
        },
        bottomBar = {
            if (useBottomBar) {
                NavigationBar {
                    BridgeDestination.entries.filter { it.showInCompactBottomBar }.forEach { dest ->
                        val selected = dest == currentDest
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTo(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label,
                                )
                            },
                            label = { Text(dest.label) },
                            alwaysShowLabel = true,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            if (useNavRail) {
                NavigationRail(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                ) {
                    BridgeDestination.entries.forEach { dest ->
                        val selected = dest == currentDest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTo(dest) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label,
                                )
                            },
                            label = { Text(dest.label) },
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (isLandscapeDeck) {
                    CompactLandscapeStatusChipRow(
                        currentDestination = currentDest,
                        bleSnapshot = uiState.ble,
                        hasActiveHeldInputs = hasActiveHeldInputs,
                        onOpenModeMenu = { showModeSheet = true },
                        onOpenConnect = { navigateTo(BridgeDestination.CONNECT) },
                        onPanicRelease = viewModel::sendPanicRelease,
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavDisplay(
                        backStack = backStack,
                        onBack = { BridgeBackStack.popPrevious(backStack) },
                        entryProvider = entryProvider {
                            entry<TrackpadRoute> {
                                TrackpadScreen(
                                    uiState = uiState,
                                    onMove = viewModel::onTrackpadMove,
                                    onScroll = viewModel::onTrackpadScroll,
                                    onEdgeScroll = viewModel::onEdgeScroll,
                                    onEdgeStepScroll = viewModel::onEdgeStepScroll,
                                    onPinchZoom = viewModel::onTrackpadPinchZoom,
                                    onStepScroll = viewModel::onMouseStepScroll,
                                    onClickButton = viewModel::onMouseClick,
                                    onHoldButton = viewModel::setMouseButtonHeld,
                                    onToggleDragLock = viewModel::toggleDragLock,
                                    onResetAccumulator = viewModel::resetTrackpadAccumulator,
                                    onSetSensitivity = viewModel::setTrackpadSensitivity,
                                    onSetScrollSpeed = viewModel::setScrollSpeed,
                                    onSetInvertEdgeScroll = viewModel::setInvertEdgeScroll,
                                    onSetTapToClick = viewModel::setTapToClick,
                                    onSetAirMouseEnabled = viewModel::setAirMouseEnabled,
                                    onSetAirMousePaused = viewModel::setAirMousePaused,
                                    onAirMouseLifecycle = viewModel::setAirMouseLifecycle,
                                    onSetAirMouseSensitivity = viewModel::setAirMouseSensitivity,
                                )
                            }
                            entry<PhoneKbRoute> {
                                PhoneKeyboardScreen(
                                    uiState = uiState,
                                    onSyncText = viewModel::syncPhoneKeyboardText,
                                    onResetTextSync = viewModel::resetPhoneKeyboardSync,
                                    onSendComboTap = viewModel::sendPhoneComboTap,
                                    onSendTextBurst = viewModel::sendPhoneTextBurst,
                                    onOpenLandscapeKeyboard = { navigateTo(BridgeDestination.KEYBOARD) },
                                )
                            }
                            entry<KeyboardRoute> {
                                LandscapeKeyboardScreen(
                                    uiState = uiState,
                                    onKeyDown = viewModel::onKeyboardKeyDown,
                                    onKeyUp = viewModel::onKeyboardKeyUp,
                                    onToggleStickyModifier = viewModel::toggleStickyModifier,
                                    onSendComboTap = viewModel::sendKeyComboTap,
                                    onSendTextBurst = viewModel::sendTextBurst,
                                )
                            }
                            entry<GamepadRoute> {
                                GamepadScreen(
                                    uiState = uiState,
                                    onLeftStick = viewModel::updateLeftStick,
                                    onRightStick = viewModel::updateRightStick,
                                    onHatChanged = viewModel::updateHat,
                                    onButtonChanged = viewModel::setGamepadButton,
                                    onToggleGyroSteering = viewModel::setGyroSteeringEnabled,
                                    onGyroLifecycle = viewModel::setGyroActive,
                                    onSelectProfile = viewModel::setControllerProfile,
                                )
                            }
                            entry<RemoteRoute> {
                                MediaShutterScreen(
                                    uiState = uiState,
                                    onTapKey = { key -> viewModel.sendKeyComboTap(0, key) },
                                    onConsumerTap = viewModel::sendConsumerTap,
                                    onToggleVolumeShutterIntercept = viewModel::setVolumeShutterIntercept,
                                )
                            }
                            entry<ConnectRoute> {
                                ConnectSettingsScreen(
                                    uiState = uiState,
                                    onRefreshPermissions = viewModel::refreshBluetoothState,
                                    onStartScan = viewModel::startScan,
                                    onStopScan = viewModel::stopScan,
                                    onConnectDevice = viewModel::connectToDongle,
                                    onDisconnect = viewModel::disconnectDongle,
                                    onForgetBond = viewModel::forgetDongle,
                                    onSetThemeMode = viewModel::setThemeMode,
                                    onSetDynamicColor = viewModel::setDynamicColor,
                                    onSetAutoReconnect = viewModel::setAutoReconnect,
                                    onSetSensitivity = viewModel::setTrackpadSensitivity,
                                    onSetPointerAcceleration = viewModel::setPointerAcceleration,
                                    onSetScrollSpeed = viewModel::setScrollSpeed,
                                    onSetNaturalScroll = viewModel::setNaturalScroll,
                                    onSetInvertEdgeScroll = viewModel::setInvertEdgeScroll,
                                    onSetTypingDelayMs = viewModel::setTypingDelayMs,
                                    onSetHaptics = viewModel::setHapticsEnabled,
                                    onSetKeepAwake = viewModel::setKeepScreenAwake,
                                    onSetLedBrightness = viewModel::setDongleLedBrightness,
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showModeSheet) {
        ModeSwitcherBottomSheet(
            currentDestination = currentDest,
            onSelect = ::navigateTo,
            onDismiss = { showModeSheet = false },
        )
    }
}
