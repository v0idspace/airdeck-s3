package com.antigravity.hidbridge.ui.gamepad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antigravity.hidbridge.ble.GamepadMath
import com.antigravity.hidbridge.ble.HidKeyCodes
import com.antigravity.hidbridge.ble.HidProtocol
import com.antigravity.hidbridge.ui.BridgeUiState
import com.antigravity.hidbridge.ui.theme.TabularTelemetryStyle
import kotlin.math.hypot

@Composable
fun GamepadScreen(
    uiState: BridgeUiState,
    onLeftStick: (Int, Int) -> Unit,
    onRightStick: (Int, Int) -> Unit,
    onHatChanged: (Int) -> Unit,
    onButtonChanged: (Int, Boolean) -> Unit,
    onToggleGyroSteering: (Boolean) -> Unit,
    onGyroLifecycle: (Boolean) -> Unit,
    onSelectProfile: (HidProtocol.ControllerProfile) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val selectedProfile = uiState.settings.controllerProfile
    var profileMenuExpanded by remember { mutableStateOf(false) }

    DisposableEffect(uiState.settings.gyroSteeringEnabled) {
        onGyroLifecycle(true)
        onDispose { onGyroLifecycle(false) }
    }

    fun bumpHaptic() {
        if (uiState.settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Shoulder Triggers + Gyro + Stick Telemetry Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ShoulderButton(
                label = "L2",
                pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_L2) != 0,
                onPressChanged = {
                    if (it) bumpHaptic()
                    onButtonChanged(HidKeyCodes.GP_L2, it)
                },
                modifier = Modifier.weight(1f),
            )
            ShoulderButton(
                label = "L1",
                pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_L1) != 0,
                onPressChanged = {
                    if (it) bumpHaptic()
                    onButtonChanged(HidKeyCodes.GP_L1, it)
                },
                modifier = Modifier.weight(1f),
            )

            Box {
                FilterChip(
                    selected = selectedProfile != HidProtocol.ControllerProfile.GENERIC,
                    onClick = { profileMenuExpanded = true },
                    label = {
                        Text(
                            if (uiState.profileSwitchPending) {
                                "Switching..."
                            } else {
                                selectedProfile.shortLabel
                            },
                        )
                    },
                    leadingIcon = if (uiState.profileSwitchPending) {
                        { CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp) }
                    } else {
                        null
                    },
                    trailingIcon = {
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Select controller type", modifier = Modifier.size(18.dp))
                    },
                )
                DropdownMenu(
                    expanded = profileMenuExpanded,
                    onDismissRequest = { profileMenuExpanded = false },
                ) {
                    HidProtocol.ControllerProfile.entries.forEach { profile ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(profile.displayLabel, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        profile.usbSummary,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            trailingIcon = {
                                if (profile == selectedProfile) {
                                    Icon(Icons.Filled.Check, contentDescription = "Selected")
                                }
                            },
                            onClick = {
                                profileMenuExpanded = false
                                onSelectProfile(profile)
                            },
                        )
                    }
                }
            }

            FilterChip(
                selected = uiState.settings.gyroSteeringEnabled,
                onClick = { onToggleGyroSteering(!uiState.settings.gyroSteeringEnabled) },
                label = { Text("Gyro") },
                leadingIcon = {
                    Icon(Icons.Filled.ScreenRotation, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )

            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = "LS(${uiState.gamepad.lx},${uiState.gamepad.ly}) RS(${uiState.gamepad.rx},${uiState.gamepad.ry})",
                    style = TabularTelemetryStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }

            ShoulderButton(
                label = "R1",
                pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_R1) != 0,
                onPressChanged = {
                    if (it) bumpHaptic()
                    onButtonChanged(HidKeyCodes.GP_R1, it)
                },
                modifier = Modifier.weight(1f),
            )
            ShoulderButton(
                label = "R2",
                pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_R2) != 0,
                onPressChanged = {
                    if (it) bumpHaptic()
                    onButtonChanged(HidKeyCodes.GP_R2, it)
                },
                modifier = Modifier.weight(1f),
            )
        }

        // Main Dual-Thumb Ergonomic Deck
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left Cluster: D-Pad + Left Analog Stick
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                VirtualAnalogStick(
                    label = "LS",
                    onAxesChanged = onLeftStick,
                    modifier = Modifier.size(144.dp),
                )
                EightWayDpad(
                    activeHat = uiState.gamepad.hat,
                    onHatChanged = { hat ->
                        if (hat != HidKeyCodes.HAT_CENTER) bumpHaptic()
                        onHatChanged(hat)
                    },
                )
            }

            // Center Cluster: Select / Home / Start / L3 / R3
            Column(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallPadButton(
                        label = when (selectedProfile) {
                            HidProtocol.ControllerProfile.DUALSHOCK_4 -> "SHARE"
                            HidProtocol.ControllerProfile.XBOX_360 -> "BACK"
                            HidProtocol.ControllerProfile.GENERIC -> "SEL"
                        },
                        pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_SELECT) != 0,
                        onPressChanged = { onButtonChanged(HidKeyCodes.GP_SELECT, it) },
                    )
                    SmallPadButton(
                        label = when (selectedProfile) {
                            HidProtocol.ControllerProfile.DUALSHOCK_4 -> "PS"
                            HidProtocol.ControllerProfile.XBOX_360 -> "XBOX"
                            HidProtocol.ControllerProfile.GENERIC -> "HOME"
                        },
                        pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_MODE) != 0,
                        onPressChanged = { onButtonChanged(HidKeyCodes.GP_MODE, it) },
                    )
                    SmallPadButton(
                        label = when (selectedProfile) {
                            HidProtocol.ControllerProfile.DUALSHOCK_4 -> "OPT"
                            HidProtocol.ControllerProfile.XBOX_360, HidProtocol.ControllerProfile.GENERIC -> "START"
                        },
                        pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_START) != 0,
                        onPressChanged = { onButtonChanged(HidKeyCodes.GP_START, it) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SmallPadButton(
                        label = "L3",
                        pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_L3) != 0,
                        onPressChanged = { onButtonChanged(HidKeyCodes.GP_L3, it) },
                    )
                    SmallPadButton(
                        label = "R3",
                        pressed = (uiState.gamepad.buttonsMask and HidKeyCodes.GP_R3) != 0,
                        onPressChanged = { onButtonChanged(HidKeyCodes.GP_R3, it) },
                    )
                }
            }

            // Right Cluster: Right Analog Stick + Face Buttons Diamond
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AbxyDiamond(
                    profile = selectedProfile,
                    buttonsMask = uiState.gamepad.buttonsMask,
                    onButtonChanged = { bit, down ->
                        if (down) bumpHaptic()
                        onButtonChanged(bit, down)
                    },
                )
                VirtualAnalogStick(
                    label = "RS",
                    onAxesChanged = onRightStick,
                    modifier = Modifier.size(144.dp),
                )
            }
        }
    }
}

@Composable
private fun VirtualAnalogStick(
    label: String,
    onAxesChanged: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ringColor = MaterialTheme.colorScheme.outline
    val baseColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val knobColor = MaterialTheme.colorScheme.primaryContainer
    val knobBorderColor = MaterialTheme.colorScheme.primary

    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var radiusPx by remember { mutableFloatStateOf(100f) }

    Box(
        modifier = modifier
            .onSizeChanged { size ->
                radiusPx = (minOf(size.width, size.height) * 0.42f).coerceAtLeast(24f)
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)

                    fun updateFromPos(pos: Offset) {
                        val raw = pos - center
                        val dist = hypot(raw.x, raw.y)
                        val clamped = if (dist > radiusPx) {
                            Offset(raw.x * (radiusPx / dist), raw.y * (radiusPx / dist))
                        } else {
                            raw
                        }
                        knobOffset = clamped
                        val mapped = GamepadMath.mapStick(clamped.x / radiusPx, clamped.y / radiusPx)
                        onAxesChanged(mapped.x, mapped.y)
                    }

                    updateFromPos(down.position)
                    do {
                        val ev = awaitPointerEvent()
                        val change = ev.changes.firstOrNull { it.id == down.id }
                        if (change != null && change.pressed) {
                            if (change.positionChanged()) {
                                updateFromPos(change.position)
                                change.consume()
                            }
                        } else {
                            break
                        }
                    } while (ev.changes.any { it.pressed })

                    knobOffset = Offset.Zero
                    onAxesChanged(0, 0)
                }
            }
            .semantics { contentDescription = "$label analog joystick" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerR = size.minDimension * 0.46f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = baseColor, radius = outerR, center = center)
            drawCircle(color = ringColor, radius = outerR, center = center, style = Stroke(2.dp.toPx()))
            val knobCenter = center + knobOffset
            drawCircle(color = knobColor, radius = outerR * 0.42f, center = knobCenter)
            drawCircle(color = knobBorderColor, radius = outerR * 0.42f, center = knobCenter, style = Stroke(2.dp.toPx()))
        }
        if (knobOffset == Offset.Zero) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun EightWayDpad(
    activeHat: Int,
    onHatChanged: (Int) -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FaceCircleButton(
            label = "▲",
            pressed = activeHat == HidKeyCodes.HAT_UP,
            size = 48.dp,
            onPressChanged = { onHatChanged(if (it) HidKeyCodes.HAT_UP else HidKeyCodes.HAT_CENTER) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            FaceCircleButton(
                label = "◀",
                pressed = activeHat == HidKeyCodes.HAT_LEFT,
                size = 48.dp,
                onPressChanged = { onHatChanged(if (it) HidKeyCodes.HAT_LEFT else HidKeyCodes.HAT_CENTER) },
            )
            FaceCircleButton(
                label = "▶",
                pressed = activeHat == HidKeyCodes.HAT_RIGHT,
                size = 48.dp,
                onPressChanged = { onHatChanged(if (it) HidKeyCodes.HAT_RIGHT else HidKeyCodes.HAT_CENTER) },
            )
        }
        FaceCircleButton(
            label = "▼",
            pressed = activeHat == HidKeyCodes.HAT_DOWN,
            size = 48.dp,
            onPressChanged = { onHatChanged(if (it) HidKeyCodes.HAT_DOWN else HidKeyCodes.HAT_CENTER) },
        )
    }
}

@Composable
private fun AbxyDiamond(
    profile: HidProtocol.ControllerProfile,
    buttonsMask: Int,
    onButtonChanged: (Int, Boolean) -> Unit,
) {
    // Note: Standard Xbox/Generic diamond places Y at Top, X at Left, B at Right, A at Bottom;
    // PlayStation places Triangle Top, Square Left, Circle Right, Cross Bottom!
    val isPs = profile == HidProtocol.ControllerProfile.DUALSHOCK_4
    val topLabel = if (isPs) "△" else "Y"
    val leftLabel = if (isPs) "□" else "X"
    val rightLabel = if (isPs) "○" else "B"
    val bottomLabel = if (isPs) "✕" else "A"

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FaceCircleButton(
            label = topLabel,
            pressed = (buttonsMask and HidKeyCodes.GP_Y) != 0,
            size = 48.dp,
            onPressChanged = { onButtonChanged(HidKeyCodes.GP_Y, it) },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            FaceCircleButton(
                label = leftLabel,
                pressed = (buttonsMask and HidKeyCodes.GP_X) != 0,
                size = 48.dp,
                onPressChanged = { onButtonChanged(HidKeyCodes.GP_X, it) },
            )
            FaceCircleButton(
                label = rightLabel,
                pressed = (buttonsMask and HidKeyCodes.GP_B) != 0,
                size = 48.dp,
                onPressChanged = { onButtonChanged(HidKeyCodes.GP_B, it) },
            )
        }
        FaceCircleButton(
            label = bottomLabel,
            pressed = (buttonsMask and HidKeyCodes.GP_A) != 0,
            size = 48.dp,
            onPressChanged = { onButtonChanged(HidKeyCodes.GP_A, it) },
        )
    }
}

@Composable
private fun FaceCircleButton(
    label: String,
    pressed: Boolean,
    size: Dp,
    onPressChanged: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .size(size)
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    do {
                        val ev = awaitPointerEvent()
                    } while (ev.changes.any { !it.changedToUpIgnoreConsumed() && it.pressed })
                    onPressChanged(false)
                }
            }
            .semantics { contentDescription = "Gamepad button $label" },
        shape = CircleShape,
        color = if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (pressed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ShoulderButton(
    label: String,
    pressed: Boolean,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    do {
                        val ev = awaitPointerEvent()
                    } while (ev.changes.any { !it.changedToUpIgnoreConsumed() && it.pressed })
                    onPressChanged(false)
                }
            }
            .semantics { contentDescription = "Trigger $label" },
        shape = MaterialTheme.shapes.medium,
        color = if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (pressed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SmallPadButton(
    label: String,
    pressed: Boolean,
    onPressChanged: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .height(48.dp)
            .width(64.dp)
            .pointerInput(label) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    do {
                        val ev = awaitPointerEvent()
                    } while (ev.changes.any { !it.changedToUpIgnoreConsumed() && it.pressed })
                    onPressChanged(false)
                }
            }
            .semantics { contentDescription = "Gamepad $label" },
        shape = MaterialTheme.shapes.small,
        color = if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (pressed) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
