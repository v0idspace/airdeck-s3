package com.antigravity.hidbridge.ui.trackpad

import android.view.Surface as AndroidSurface
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antigravity.hidbridge.ble.HidProtocol
import com.antigravity.hidbridge.ui.BridgeUiState
import com.antigravity.hidbridge.ui.theme.TabularTelemetryStyle
import kotlin.math.abs
import kotlin.math.hypot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackpadScreen(
    uiState: BridgeUiState,
    onMove: (Float, Float) -> Unit,
    onScroll: (Float, Float) -> Unit,
    onEdgeScroll: (Float) -> Unit,
    onEdgeStepScroll: (up: Boolean) -> Unit,
    onPinchZoom: (Float) -> Unit,
    onStepScroll: (wheel: Int, pan: Int) -> Unit,
    onClickButton: (Int) -> Unit,
    onHoldButton: (Int, Boolean) -> Unit,
    onToggleDragLock: () -> Unit,
    onResetAccumulator: () -> Unit,
    onSetSensitivity: (Float) -> Unit,
    onSetScrollSpeed: (Float) -> Unit,
    onSetNaturalScroll: (Boolean) -> Unit,
    onSetInvertEdgeScroll: (Boolean) -> Unit,
    onSetTapToClick: (Boolean) -> Unit,
    onSetAirMouseEnabled: (Boolean) -> Unit,
    onSetAirMousePaused: (Boolean) -> Unit,
    onAirMouseLifecycle: (active: Boolean, displayRotation: Int) -> Unit,
    onSetAirMouseSensitivity: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val view = LocalView.current
    val displayRotation = view.display?.rotation ?: AndroidSurface.ROTATION_0
    var showTuningSheet by remember { mutableStateOf(false) }

    DisposableEffect(uiState.trackpad.airMouseEnabled, displayRotation) {
        onAirMouseLifecycle(uiState.trackpad.airMouseEnabled, displayRotation)
        onDispose {
            onAirMouseLifecycle(false, displayRotation)
        }
    }

    fun triggerClickHaptic() {
        if (uiState.settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Quick Controls & Live Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = uiState.trackpad.airMouseEnabled,
                    onClick = {
                        triggerClickHaptic()
                        onSetAirMouseEnabled(!uiState.trackpad.airMouseEnabled)
                    },
                    label = { Text("Air Mouse", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.ScreenRotation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                FilterChip(
                    selected = uiState.trackpad.dragLockEnabled,
                    onClick = {
                        triggerClickHaptic()
                        onToggleDragLock()
                    },
                    label = { Text("Drag Lock", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (uiState.trackpad.dragLockEnabled) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                FilterChip(
                    selected = uiState.settings.naturalScroll,
                    onClick = { onSetNaturalScroll(!uiState.settings.naturalScroll) },
                    label = { Text("Natural Scroll", maxLines = 1) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.SwapVert,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                ) {
                    Text(
                        text = "Δ(${uiState.trackpad.lastDx},${uiState.trackpad.lastDy}) S(${uiState.trackpad.lastPan},${uiState.trackpad.lastWheel})",
                        style = TabularTelemetryStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
            FilledTonalIconButton(
                onClick = { showTuningSheet = true },
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Filled.Tune, contentDescription = "Trackpad tuning")
            }
        }

        // Full-Width Trackpad / Air Mouse Deck with Slim M3 Pop-Out Edge Scrollbar + Side-Scroll Bar
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val deckModifier = Modifier
                    .fillMaxSize()
                    .padding(end = 22.dp)

                if (uiState.trackpad.airMouseEnabled) {
                    AirMouseDeck(
                        sensitivity = uiState.settings.airMouseSensitivity,
                        paused = uiState.trackpad.airMousePaused,
                        sensorAvailable = uiState.trackpad.airMouseSensorAvailable,
                        leftHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_LEFT) != 0 ||
                            uiState.trackpad.dragLockEnabled,
                        rightHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_RIGHT) != 0,
                        onSensitivityChange = onSetAirMouseSensitivity,
                        onLeftHoldChanged = { held ->
                            if (held) triggerClickHaptic()
                            onHoldButton(HidProtocol.MOUSE_LEFT, held)
                        },
                        onRightHoldChanged = { held ->
                            if (held) triggerClickHaptic()
                            onHoldButton(HidProtocol.MOUSE_RIGHT, held)
                        },
                        onPauseHoldChanged = { paused ->
                            triggerClickHaptic()
                            onSetAirMousePaused(paused)
                        },
                        modifier = deckModifier,
                    )
                } else {
                    TouchpadSurface(
                        tapToClick = uiState.settings.tapToClick,
                        dragLockEnabled = uiState.trackpad.dragLockEnabled,
                        onMove = onMove,
                        onScroll = onScroll,
                        onPinchZoom = onPinchZoom,
                        onSingleTap = {
                            triggerClickHaptic()
                            onClickButton(HidProtocol.MOUSE_LEFT)
                        },
                        onTwoFingerTap = {
                            triggerClickHaptic()
                            onClickButton(HidProtocol.MOUSE_RIGHT)
                        },
                        onThreeFingerTap = {
                            triggerClickHaptic()
                            onClickButton(HidProtocol.MOUSE_MIDDLE)
                        },
                        onDoubleTapHoldChanged = { held ->
                            onHoldButton(HidProtocol.MOUSE_LEFT, held)
                        },
                        onResetAccumulator = onResetAccumulator,
                        modifier = deckModifier,
                    )
                }

                EmptyEdgeScrollBar(
                    onWheelDrag = onEdgeScroll,
                    onStepUp = {
                        triggerClickHaptic()
                        onEdgeStepScroll(true)
                    },
                    onStepDown = {
                        triggerClickHaptic()
                        onEdgeStepScroll(false)
                    },
                    onDragStarted = { triggerClickHaptic() },
                    onReset = onResetAccumulator,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight(),
                )
            }

            // Dedicated Horizontal Side-Scroll Strip (AC Pan) + accessibility step buttons
            HorizontalSideScrollBar(
                onPanDrag = { dx -> onScroll(dx, 0f) },
                onStepLeft = {
                    triggerClickHaptic()
                    onStepScroll(0, -2)
                },
                onStepRight = {
                    triggerClickHaptic()
                    onStepScroll(0, 2)
                },
                onReset = onResetAccumulator,
            )
        }

        // Bottom Mouse Buttons Bar (Left, Middle, Right, Back, Forward)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HoldableMouseButton(
                label = "Left",
                isHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_LEFT) != 0 || uiState.trackpad.dragLockEnabled,
                onPressChanged = { held ->
                    if (held) triggerClickHaptic()
                    onHoldButton(HidProtocol.MOUSE_LEFT, held)
                },
                modifier = Modifier.weight(1.35f),
            )
            HoldableMouseButton(
                label = "Mid",
                isHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_MIDDLE) != 0,
                onPressChanged = { held ->
                    if (held) triggerClickHaptic()
                    onHoldButton(HidProtocol.MOUSE_MIDDLE, held)
                },
                modifier = Modifier.weight(0.75f),
            )
            HoldableMouseButton(
                label = "Right",
                isHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_RIGHT) != 0,
                onPressChanged = { held ->
                    if (held) triggerClickHaptic()
                    onHoldButton(HidProtocol.MOUSE_RIGHT, held)
                },
                modifier = Modifier.weight(1.15f),
            )
            HoldableMouseIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Mouse Back button (Side Button 4)",
                isHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_BACKWARD) != 0,
                onPressChanged = { held ->
                    if (held) triggerClickHaptic()
                    onHoldButton(HidProtocol.MOUSE_BACKWARD, held)
                },
            )
            HoldableMouseIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Mouse Forward button (Side Button 5)",
                isHeld = (uiState.trackpad.activeButtonsMask and HidProtocol.MOUSE_FORWARD) != 0,
                onPressChanged = { held ->
                    if (held) triggerClickHaptic()
                    onHoldButton(HidProtocol.MOUSE_FORWARD, held)
                },
            )
        }
    }

    if (showTuningSheet) {
        ModalBottomSheet(onDismissRequest = { showTuningSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Trackpad Tuning", style = MaterialTheme.typography.titleLarge)

                Text(
                    text = "Pointer Sensitivity: ${String.format(Locale.US, "%.2fx", uiState.settings.trackpadSensitivity)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = uiState.settings.trackpadSensitivity,
                    onValueChange = onSetSensitivity,
                    valueRange = 0.5f..3.0f,
                )

                Text(
                    text = "Air Mouse Sensitivity: ${String.format(Locale.US, "%.2fx", uiState.settings.airMouseSensitivity)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = uiState.settings.airMouseSensitivity,
                    onValueChange = onSetAirMouseSensitivity,
                    valueRange = 0.4f..3.5f,
                )

                Text(
                    text = "Scroll Speed: ${String.format(Locale.US, "%.2fx", uiState.settings.scrollSpeed)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Slider(
                    value = uiState.settings.scrollSpeed,
                    onValueChange = onSetScrollSpeed,
                    valueRange = 0.4f..2.5f,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Tap surface to Left Click", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = uiState.settings.tapToClick,
                        onCheckedChange = onSetTapToClick,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Reverse edge scrollbar", style = MaterialTheme.typography.bodyLarge)
                    Switch(
                        checked = uiState.settings.invertEdgeScroll,
                        onCheckedChange = onSetInvertEdgeScroll,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TouchpadSurface(
    tapToClick: Boolean,
    dragLockEnabled: Boolean,
    onMove: (Float, Float) -> Unit,
    onScroll: (Float, Float) -> Unit,
    onPinchZoom: (Float) -> Unit,
    onSingleTap: () -> Unit,
    onTwoFingerTap: () -> Unit,
    onThreeFingerTap: () -> Unit,
    onDoubleTapHoldChanged: (Boolean) -> Unit,
    onResetAccumulator: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gridDotColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val borderColor = if (dragLockEnabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var activeFingerCount by remember { mutableIntStateOf(0) }

    Surface(
        modifier = modifier.semantics {
            contentDescription = "Trackpad touch area. Swipe with one finger to move cursor, two fingers to scroll vertically or horizontally."
        },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = if (dragLockEnabled) 2.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(tapToClick) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downTime = System.currentTimeMillis()
                        val doubleTapDrag = (downTime - lastTapTimeMs) < 260L
                        var dragHoldActive = false
                        if (doubleTapDrag && tapToClick) {
                            dragHoldActive = true
                            onDoubleTapHoldChanged(true)
                        }

                        var maxPointers = 1
                        var totalTravel = 0f
                        var prevZoom = 1f

                        do {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val pressed = event.changes.filter { it.pressed }
                            activeFingerCount = pressed.size
                            if (pressed.size > maxPointers) {
                                maxPointers = pressed.size
                            }

                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)

                            if (pressed.size == 1) {
                                val c = pressed.first()
                                if (c.positionChanged()) {
                                    val delta = c.position - c.previousPosition
                                    totalTravel += hypot(delta.x, delta.y)
                                    onMove(delta.x, delta.y)
                                    c.consume()
                                }
                            } else if (pressed.size == 2) {
                                if (centroidSize > 10f && abs(zoom - 1f) > 0.045f) {
                                    onPinchZoom(zoom / prevZoom)
                                    prevZoom = zoom
                                    totalTravel += 20f
                                } else if (pan != Offset.Zero) {
                                    totalTravel += hypot(pan.x, pan.y)
                                    onScroll(pan.x, pan.y)
                                }
                                pressed.forEach { it.consume() }
                            } else if (pressed.size >= 3) {
                                totalTravel += hypot(pan.x, pan.y)
                            }
                        } while (event.changes.any { it.pressed })

                        activeFingerCount = 0
                        onResetAccumulator()

                        if (dragHoldActive) {
                            onDoubleTapHoldChanged(false)
                        }

                        val elapsed = System.currentTimeMillis() - downTime
                        val isTap = totalTravel < 18f && elapsed < 300L
                        if (isTap && tapToClick && !dragHoldActive) {
                            when (maxPointers) {
                                1 -> {
                                    lastTapTimeMs = System.currentTimeMillis()
                                    onSingleTap()
                                }
                                2 -> onTwoFingerTap()
                                else -> onThreeFingerTap()
                            }
                        } else if (!isTap) {
                            lastTapTimeMs = 0L
                        }
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val spacing = 28.dp.toPx()
                var x = spacing
                while (x < size.width - spacing / 2f) {
                    var y = spacing
                    while (y < size.height - spacing / 2f) {
                        drawCircle(
                            color = gridDotColor,
                            radius = 1.4.dp.toPx(),
                            center = Offset(x, y),
                        )
                        y += spacing
                    }
                    x += spacing
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.TouchApp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.size(32.dp),
                )
                Text(
                    text = if (activeFingerCount >= 2) {
                        "2-Finger Scroll / Side-Pan"
                    } else if (dragLockEnabled) {
                        "Drag Lock Active — Swipe to Select"
                    } else {
                        "1-Finger Move • 2-Finger Scroll • 2-Tap Right Click"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun EmptyEdgeScrollBar(
    onWheelDrag: (Float) -> Unit,
    onStepUp: () -> Unit,
    onStepDown: () -> Unit,
    onDragStarted: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isTouching by remember { mutableStateOf(false) }
    var trackHeightPx by remember { mutableIntStateOf(0) }

    val railWidth by animateDpAsState(
        targetValue = if (isTouching) 40.dp else 14.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "emptyEdgeRailWidth",
    )
    val railColor by animateColorAsState(
        targetValue = if (isTouching) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        },
        label = "emptyEdgeRailColor",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isTouching) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
        },
        label = "emptyEdgeRailBorder",
    )
    val chevronColor by animateColorAsState(
        targetValue = if (isTouching) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        },
        label = "emptyEdgeChevronColor",
    )
    val elevation by animateDpAsState(
        targetValue = if (isTouching) 4.dp else 0.dp,
        label = "emptyEdgeElevation",
    )

    // 48.dp touch target box preserves M3 ergonomics while the empty groove rests at 14.dp and widens on touch.
    Box(
        modifier = modifier
            .width(48.dp)
            .padding(vertical = 8.dp)
            .onSizeChanged { trackHeightPx = it.height }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isTouching = true
                    onDragStarted()
                    var totalDragY = 0f
                    do {
                        val ev = awaitPointerEvent()
                        ev.changes.firstOrNull { it.id == down.id }?.let { c ->
                            if (c.pressed && c.positionChanged()) {
                                val dy = c.position.y - c.previousPosition.y
                                totalDragY += abs(dy)
                                onWheelDrag(dy)
                                c.consume()
                            }
                        }
                    } while (ev.changes.any { it.pressed })

                    // Quick tap near top or bottom steps one scroll notch cleanly.
                    if (totalDragY < 10f && trackHeightPx > 0) {
                        val relY = down.position.y / trackHeightPx
                        if (relY < 0.42f) {
                            onStepUp()
                        } else if (relY > 0.58f) {
                            onStepDown()
                        }
                    }
                    isTouching = false
                    onReset()
                }
            }
            .semantics {
                contentDescription = "Vertical relative scroll bar. Slide anywhere up or down to scroll, or tap top or bottom to step."
            },
        contentAlignment = Alignment.CenterEnd,
    ) {
        Surface(
            modifier = Modifier
                .width(railWidth)
                .fillMaxHeight(),
            shape = CircleShape,
            color = railColor,
            tonalElevation = elevation,
            shadowElevation = elevation,
            border = BorderStroke(if (isTouching) 1.5.dp else 1.dp, borderColor),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Subtle empty-channel tactile jog ticks (no movable thumb handle)
                val ribAlpha = if (isTouching) 0.34f else 0.16f
                val ribTint = chevronColor
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val step = 18.dp.toPx()
                    val halfSpan = size.width * 0.24f
                    val cx = size.width / 2f
                    val topPad = 32.dp.toPx()
                    val bottomPad = size.height - 32.dp.toPx()
                    var y = topPad
                    while (y <= bottomPad) {
                        drawLine(
                            color = ribTint.copy(alpha = ribAlpha),
                            start = Offset(cx - halfSpan, y),
                            end = Offset(cx + halfSpan, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                        y += step
                    }
                }

                Icon(
                    imageVector = Icons.Filled.KeyboardArrowUp,
                    contentDescription = null,
                    tint = chevronColor,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .size(if (isTouching) 18.dp else 12.dp),
                )
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = chevronColor,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .size(if (isTouching) 18.dp else 12.dp),
                )
            }
        }
    }
}

@Composable
private fun HorizontalSideScrollBar(
    onPanDrag: (Float) -> Unit,
    onStepLeft: () -> Unit,
    onStepRight: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(onClick = onStepLeft, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Side scroll left")
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val ev = awaitPointerEvent()
                                ev.changes.firstOrNull()?.let { c ->
                                    if (c.pressed && c.positionChanged()) {
                                        onPanDrag(c.position.x - c.previousPosition.x)
                                        c.consume()
                                    }
                                }
                            } while (ev.changes.any { it.pressed })
                            onReset()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "◄  Side Scroll Wheel  ►",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(onClick = onStepRight, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Side scroll right")
            }
        }
    }
}

@Composable
private fun HoldableMouseButton(
    label: String,
    isHeld: Boolean,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    HoldableMouseSurface(
        isHeld = isHeld,
        description = "$label mouse button",
        onPressChanged = onPressChanged,
        modifier = modifier
            .height(54.dp),
    ) { contentColor ->
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
        )
    }
}

@Composable
private fun HoldableMouseIconButton(
    icon: ImageVector,
    contentDescription: String,
    isHeld: Boolean,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    HoldableMouseSurface(
        isHeld = isHeld,
        description = contentDescription,
        onPressChanged = onPressChanged,
        modifier = modifier.size(48.dp),
    ) { contentColor ->
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun HoldableMouseSurface(
    isHeld: Boolean,
    description: String,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Color) -> Unit,
) {
    val containerColor = if (isHeld) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isHeld) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        modifier = modifier
            .pointerInput(description) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    onPressChanged(true)
                    do {
                        val ev = awaitPointerEvent()
                    } while (ev.changes.any { !it.changedToUpIgnoreConsumed() && it.pressed })
                    onPressChanged(false)
                }
            }
            .semantics { contentDescription = description },
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(
            1.dp,
            if (isHeld) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            content(contentColor)
        }
    }
}

@Composable
private fun AirMouseDeck(
    sensitivity: Float,
    paused: Boolean,
    sensorAvailable: Boolean,
    leftHeld: Boolean,
    rightHeld: Boolean,
    onSensitivityChange: (Float) -> Unit,
    onLeftHoldChanged: (Boolean) -> Unit,
    onRightHoldChanged: (Boolean) -> Unit,
    onPauseHoldChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (paused) MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.primary,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (paused) Icons.Filled.Pause else Icons.Filled.Mouse,
                        contentDescription = null,
                        tint = if (!sensorAvailable) {
                            MaterialTheme.colorScheme.error
                        } else if (paused) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = when {
                            !sensorAvailable -> "No Gyro Sensor"
                            paused -> "Paused (Recenter)"
                            else -> "Air Mouse Active"
                        },
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.2fx", sensitivity),
                    style = TabularTelemetryStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Gyro Sensitivity",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.4f..3.5f,
                )
            }

            // Large raised physical-click pads for comfortable one-handed air-mouse use
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AirMouseTriggerPad(
                    label = "LEFT CLICK\n(Hold to Drag)",
                    pressed = leftHeld,
                    onPressChanged = onLeftHoldChanged,
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight(),
                )
                AirMouseTriggerPad(
                    label = "RIGHT CLICK",
                    pressed = rightHeld,
                    onPressChanged = onRightHoldChanged,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Clutch button: hold while repositioning your wrist without moving cursor
            HoldableMouseButton(
                label = if (paused) "Paused — Release to Resume Aim" else "Hold to Pause & Recenter Wrist",
                isHeld = paused,
                onPressChanged = onPauseHoldChanged,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AirMouseTriggerPad(
    label: String,
    pressed: Boolean,
    onPressChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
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
            .semantics { contentDescription = label },
        shape = MaterialTheme.shapes.large,
        color = if (pressed) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.5.dp,
            color = if (pressed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = if (pressed) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }
    }
}
