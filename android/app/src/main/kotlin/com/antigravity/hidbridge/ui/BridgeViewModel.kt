package com.antigravity.hidbridge.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.antigravity.hidbridge.ble.AirMouseDeltaAccumulator
import com.antigravity.hidbridge.ble.BleControllerSnapshot
import com.antigravity.hidbridge.ble.BleHidClient
import com.antigravity.hidbridge.ble.BleLinkState
import com.antigravity.hidbridge.ble.GamepadMath
import com.antigravity.hidbridge.ble.HidKeyCodes
import com.antigravity.hidbridge.ble.HidProtocol
import com.antigravity.hidbridge.ble.TrackpadDeltaAccumulator
import com.antigravity.hidbridge.data.SettingsRepository
import com.antigravity.hidbridge.data.UserSettings
import com.antigravity.hidbridge.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.asin

@Immutable
data class TrackpadUiTelemetry(
    val lastDx: Int = 0,
    val lastDy: Int = 0,
    val lastWheel: Int = 0,
    val lastPan: Int = 0,
    val activeButtonsMask: Int = 0,
    val dragLockEnabled: Boolean = false,
    val airMouseEnabled: Boolean = false,
    val airMousePaused: Boolean = false,
    val airMouseSensorAvailable: Boolean = true,
)

@Immutable
data class GamepadUiState(
    val lx: Int = 0,
    val ly: Int = 0,
    val rx: Int = 0,
    val ry: Int = 0,
    val lt: Int = -128,
    val rt: Int = -128,
    val hat: Int = HidKeyCodes.HAT_CENTER,
    val buttonsMask: Int = 0,
    val gyroSteerX: Int = 0,
)

@Immutable
data class KeyboardUiState(
    val stickyModifiers: Int = 0,
    val heldModifiers: Int = 0,
    val activeKeysCount: Int = 0,
)

@Immutable
data class BridgeUiState(
    val ble: BleControllerSnapshot = BleControllerSnapshot(),
    val settings: UserSettings = UserSettings(),
    val trackpad: TrackpadUiTelemetry = TrackpadUiTelemetry(),
    val gamepad: GamepadUiState = GamepadUiState(),
    val keyboard: KeyboardUiState = KeyboardUiState(),
    val volumeShutterIntercept: Boolean = true,
    val profileSwitchPending: Boolean = false,
)

class BridgeViewModel(
    private val appContext: Context,
    private val bleClient: BleHidClient,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val trackpadAccumulator = TrackpadDeltaAccumulator()
    private val airMouseAccumulator = AirMouseDeltaAccumulator()
    private val trackpadState = MutableStateFlow(
        TrackpadUiTelemetry(
            airMouseSensorAvailable = appContext.getSystemService(SensorManager::class.java)
                ?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null,
        ),
    )
    private val gamepadState = MutableStateFlow(GamepadUiState())
    private val keyboardState = MutableStateFlow(KeyboardUiState())
    private val volumeShutterIntercept = MutableStateFlow(true)
    private val profileSwitchPending = MutableStateFlow(false)
    private var reconnectJob: Job? = null
    private var syncedProfileOnSession = false

    private sealed interface PhoneKbCommand {
        data class CursorEdit(val diff: HidProtocol.CursorTextDiff) : PhoneKbCommand
        data class ComboTap(val modifiers: Int, val hidKeyCode: Int, val holdMs: Int = 20) : PhoneKbCommand
        data class TextBurst(val text: String) : PhoneKbCommand
    }

    private var phoneTextSyncState = HidProtocol.PhoneTextBufferState()
    private val phoneKbChannel = Channel<PhoneKbCommand>(capacity = Channel.UNLIMITED)

    // Active physical/touch keys held on the Compose Landscape Keyboard
    private val activeKeyCodes = linkedSetOf<Int>()
    private var gyroListenerRegistered = false
    private var airMouseListenerRegistered = false
    private var lastAirMouseTsNs = 0L
    private var airMouseDisplayRotation = 0
    private var airGravityX = 0f
    private var airGravityY = 0f
    private var airGravityZ = 9.81f
    private val sensorManager: SensorManager? = appContext.getSystemService(SensorManager::class.java)
    private val rotationMatrix = FloatArray(9)
    private val orientationAngles = FloatArray(3)

    private val gyroListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!uiState.value.settings.gyroSteeringEnabled) return
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)
            // Roll in landscape maps cleanly to steering X
            val steerX = GamepadMath.mapGyroRollToAxis(orientationAngles[1])
            if (steerX != gamepadState.value.gyroSteerX) {
                gamepadState.update { it.copy(gyroSteerX = steerX) }
                dispatchGamepadReport()
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val airMouseListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            when (event.sensor.type) {
                Sensor.TYPE_GRAVITY -> {
                    airGravityX = event.values[0]
                    airGravityY = event.values[1]
                    airGravityZ = event.values[2]
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    airGravityX = 0.8f * airGravityX + 0.2f * event.values[0]
                    airGravityY = 0.8f * airGravityY + 0.2f * event.values[1]
                    airGravityZ = 0.8f * airGravityZ + 0.2f * event.values[2]
                }
                Sensor.TYPE_GYROSCOPE -> {
                    val tState = trackpadState.value
                    if (!tState.airMouseEnabled || tState.airMousePaused) {
                        lastAirMouseTsNs = 0L
                        airMouseAccumulator.reset()
                        return
                    }
                    val prevTs = lastAirMouseTsNs
                    lastAirMouseTsNs = event.timestamp
                    if (prevTs == 0L) return

                    val dtSec = (event.timestamp - prevTs) * 1e-9f
                    val delta = airMouseAccumulator.accumulateGyroDelta(
                        omegaX = event.values[0],
                        omegaY = event.values[1],
                        omegaZ = event.values[2],
                        gravX = airGravityX,
                        gravY = airGravityY,
                        gravZ = airGravityZ,
                        dtSec = dtSec,
                        sensitivity = uiState.value.settings.airMouseSensitivity,
                        displayRotation = airMouseDisplayRotation,
                    )
                    if (delta.x == 0 && delta.y == 0) return
                    val mask = effectiveMouseMask()
                    trackpadState.update { it.copy(lastDx = delta.x, lastDy = delta.y) }
                    bleClient.sendFast(
                        HidProtocol.encodeMouseMove(dx = delta.x, dy = delta.y, buttonsMask = mask),
                    )
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    val uiState: StateFlow<BridgeUiState> = combine(
        bleClient.snapshot,
        settingsRepository.settingsFlow,
        trackpadState,
        gamepadState,
        keyboardState,
        volumeShutterIntercept,
        profileSwitchPending,
    ) { values: Array<Any?> ->
        BridgeUiState(
            ble = values[0] as BleControllerSnapshot,
            settings = values[1] as UserSettings,
            trackpad = values[2] as TrackpadUiTelemetry,
            gamepad = values[3] as GamepadUiState,
            keyboard = values[4] as KeyboardUiState,
            volumeShutterIntercept = values[5] as Boolean,
            profileSwitchPending = values[6] as Boolean,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = BridgeUiState(),
    )

    init {
        viewModelScope.launch {
            val initial = settingsRepository.settingsFlow.first()
            if (initial.autoReconnect && initial.lastDeviceAddress.isNotBlank()) {
                delay(450L)
                val snap = bleClient.snapshot.value
                if (snap.bluetoothEnabled && snap.hasPermissions && snap.linkState is BleLinkState.Disconnected) {
                    bleClient.connect(initial.lastDeviceAddress, initial.lastDeviceName.ifBlank { "S3 HID Bridge" })
                }
            }
        }
        viewModelScope.launch {
            bleClient.snapshot
                .distinctUntilChanged { a, b ->
                    a.linkState == b.linkState && a.hostStatus == b.hostStatus
                }
                .collect { snap ->
                    val ready = snap.linkState as? BleLinkState.Ready
                    if (ready == null) {
                        syncedProfileOnSession = false
                        return@collect
                    }
                    settingsRepository.setLastDevice(ready.address, ready.deviceName)
                    val saved = settingsRepository.settingsFlow.first()
                    if (!syncedProfileOnSession) {
                        syncedProfileOnSession = true
                        bleClient.sendReliable(HidProtocol.encodeConfig(saved.dongleLedBrightness))
                    }
                    if (snap.hostStatus.receivedFromDongle) {
                        if (snap.hostStatus.usbProfile == saved.controllerProfile) {
                            profileSwitchPending.value = false
                        } else if (snap.hostStatus.supportsProfileSwitching && !profileSwitchPending.value) {
                            triggerProfileSwitchOnDongle(saved.controllerProfile, ready.deviceName, ready.address)
                        }
                    }
                }
        }
        viewModelScope.launch {
            var legacyTextBusyUntilMs = 0L
            for (cmd in phoneKbChannel) {
                if (bleClient.snapshot.value.linkState !is BleLinkState.Ready) continue
                val caps = bleClient.snapshot.value.hostStatus
                val typingDelayMs = uiState.value.settings.typingDelayMs

                suspend fun waitForLegacyTextDrain() {
                    if (!caps.supportsTapRepeat) {
                        val remaining = legacyTextBusyUntilMs - System.currentTimeMillis()
                        if (remaining > 0L) delay(remaining)
                    }
                }

                suspend fun sendKeyRepeats(modifiers: Int, hidKey: Int, holdMs: Int, count: Int) {
                    if (count <= 0) return
                    waitForLegacyTextDrain()
                    if (caps.supportsTapRepeat) {
                        var left = count
                        while (left > 0) {
                            val batch = minOf(left, 65535)
                            bleClient.sendReliable(
                                HidProtocol.encodeKeyTapRepeat(modifiers, hidKey, holdMs = holdMs, count = batch),
                            )
                            left -= batch
                        }
                    } else {
                        repeat(count) { idx ->
                            bleClient.sendReliable(HidProtocol.encodeKeyTap(modifiers, hidKey, holdMs = holdMs))
                            if ((idx and 0x07) == 0x07) {
                                delay(8L)
                            }
                        }
                    }
                }

                suspend fun dispatchBurst(text: String) {
                    if (text.isEmpty()) return
                    waitForLegacyTextDrain()
                    HidProtocol.encodeTextBurstChunks(typingDelayMs, text).forEach { chunk ->
                        bleClient.sendReliable(chunk)
                    }
                    if (!caps.supportsTapRepeat) {
                        val steps = HidProtocol.countHostCursorSteps(text).coerceAtLeast(1)
                        val now = System.currentTimeMillis()
                        val estMs = steps * (typingDelayMs.toLong() + 3L) + 18L
                        legacyTextBusyUntilMs = maxOf(now, legacyTextBusyUntilMs) + estMs
                    }
                }

                when (cmd) {
                    is PhoneKbCommand.CursorEdit -> {
                        val diff = cmd.diff
                        if (diff.cursorMoves < 0) {
                            sendKeyRepeats(0, HidKeyCodes.KEY_LEFT, holdMs = 5, count = -diff.cursorMoves)
                        } else if (diff.cursorMoves > 0) {
                            sendKeyRepeats(0, HidKeyCodes.KEY_RIGHT, holdMs = 5, count = diff.cursorMoves)
                        }
                        if (diff.backspaces > 0) {
                            sendKeyRepeats(0, HidKeyCodes.KEY_BACKSPACE, holdMs = 6, count = diff.backspaces)
                        }
                        if (diff.textToType.isNotEmpty()) {
                            dispatchBurst(diff.textToType)
                        }
                    }
                    is PhoneKbCommand.ComboTap -> {
                        waitForLegacyTextDrain()
                        bleClient.sendReliable(HidProtocol.encodeKeyTap(cmd.modifiers, cmd.hidKeyCode, cmd.holdMs))
                    }
                    is PhoneKbCommand.TextBurst -> {
                        dispatchBurst(cmd.text)
                    }
                }
            }
        }
    }

    fun refreshBluetoothState() = bleClient.refreshCapabilities()
    fun startScan() = bleClient.startScan()
    fun stopScan() = bleClient.stopScan()
    fun connectToDongle(address: String, name: String) = bleClient.connect(address, name)
    fun disconnectDongle() = bleClient.disconnect()
    fun forgetDongle(address: String) {
        bleClient.forgetBond(address)
        viewModelScope.launch { settingsRepository.clearLastDevice() }
    }

    fun sendPanicRelease() {
        while (phoneKbChannel.tryReceive().isSuccess) {
            // Drain buffered Phone KB commands when emergency unstick is triggered
        }
        trackpadAccumulator.reset()
        airMouseAccumulator.reset()
        lastAirMouseTsNs = 0L
        activeKeyCodes.clear()
        trackpadState.update { it.copy(activeButtonsMask = 0, dragLockEnabled = false, airMousePaused = false) }
        keyboardState.value = KeyboardUiState()
        gamepadState.value = GamepadUiState()
        bleClient.sendPanicRelease()
    }

    // ---- Trackpad Actions ----

    fun onTrackpadMove(dxPx: Float, dyPx: Float) {
        val s = uiState.value.settings
        val delta = trackpadAccumulator.accumulateMove(dxPx, dyPx, s.trackpadSensitivity, s.pointerAcceleration)
        if (delta.x == 0 && delta.y == 0) return
        val mask = effectiveMouseMask()
        trackpadState.update { it.copy(lastDx = delta.x, lastDy = delta.y) }
        bleClient.sendFast(HidProtocol.encodeMouseMove(dx = delta.x, dy = delta.y, buttonsMask = mask))
    }

    fun onTrackpadScroll(dxPx: Float, dyPx: Float) {
        val s = uiState.value.settings
        val ticks = trackpadAccumulator.accumulateScroll(dxPx, dyPx, s.scrollSpeed, s.naturalScroll)
        if (ticks.x == 0 && ticks.y == 0) return
        val mask = effectiveMouseMask()
        trackpadState.update { it.copy(lastWheel = ticks.y, lastPan = ticks.x) }
        bleClient.sendFast(
            HidProtocol.encodeMouseMove(
                dx = 0,
                dy = 0,
                wheel = ticks.y,
                pan = ticks.x,
                buttonsMask = mask,
            ),
        )
    }

    fun onEdgeScroll(dyPx: Float) {
        val s = uiState.value.settings
        val effectiveDy = if (s.invertEdgeScroll) -dyPx else dyPx
        onTrackpadScroll(0f, effectiveDy)
    }

    fun onEdgeStepScroll(up: Boolean) {
        val s = uiState.value.settings
        val rawWheel = if (up) 2 else -2
        val effectiveWheel = if (s.invertEdgeScroll) -rawWheel else rawWheel
        onMouseStepScroll(wheel = effectiveWheel, pan = 0)
    }

    fun onTrackpadPinchZoom(scaleDelta: Float) {
        val wheelStep = trackpadAccumulator.quantizeStep((scaleDelta - 1f) * 14f)
        if (wheelStep == 0) return
        bleClient.sendReliable(HidProtocol.encodeKeyboardRaw(HidKeyCodes.MOD_LCTRL, intArrayOf()))
        bleClient.sendFast(
            HidProtocol.encodeMouseMove(
                dx = 0,
                dy = 0,
                wheel = wheelStep,
                buttonsMask = effectiveMouseMask(),
            ),
        )
        bleClient.sendReliable(HidProtocol.encodeKeyboardRaw(0, intArrayOf()))
    }

    fun onMouseStepScroll(wheel: Int, pan: Int) {
        trackpadState.update { it.copy(lastWheel = wheel, lastPan = pan) }
        bleClient.sendFast(
            HidProtocol.encodeMouseMove(
                dx = 0,
                dy = 0,
                wheel = wheel,
                pan = pan,
                buttonsMask = effectiveMouseMask(),
            ),
        )
    }

    fun onMouseClick(buttonBit: Int) {
        viewModelScope.launch {
            val base = effectiveMouseMask()
            bleClient.sendFastDiscrete(HidProtocol.encodeMouseButtons(base or buttonBit))
            delay(22L)
            bleClient.sendFastDiscrete(HidProtocol.encodeMouseButtons(effectiveMouseMask()))
        }
    }

    fun setMouseButtonHeld(buttonBit: Int, held: Boolean) {
        trackpadState.update { current ->
            val next = if (held) current.activeButtonsMask or buttonBit else current.activeButtonsMask and buttonBit.inv()
            current.copy(activeButtonsMask = next)
        }
        bleClient.sendFastDiscrete(HidProtocol.encodeMouseButtons(effectiveMouseMask()))
    }

    fun toggleDragLock() {
        trackpadState.update { it.copy(dragLockEnabled = !it.dragLockEnabled) }
        bleClient.sendFastDiscrete(HidProtocol.encodeMouseButtons(effectiveMouseMask()))
    }

    fun resetTrackpadAccumulator() = trackpadAccumulator.reset()

    fun setAirMouseEnabled(enabled: Boolean) {
        airMouseAccumulator.reset()
        lastAirMouseTsNs = 0L
        trackpadState.update { it.copy(airMouseEnabled = enabled, airMousePaused = false) }
        if (!enabled) {
            setAirMouseLifecycle(false, airMouseDisplayRotation)
        }
    }

    fun setAirMousePaused(paused: Boolean) {
        if (paused) {
            airMouseAccumulator.reset()
            lastAirMouseTsNs = 0L
        }
        trackpadState.update { it.copy(airMousePaused = paused) }
    }

    fun setAirMouseLifecycle(active: Boolean, displayRotation: Int) {
        airMouseDisplayRotation = displayRotation
        val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val hasGyro = gyroSensor != null
        if (trackpadState.value.airMouseSensorAvailable != hasGyro) {
            trackpadState.update { it.copy(airMouseSensorAvailable = hasGyro) }
        }
        val wantListen = active && trackpadState.value.airMouseEnabled && gyroSensor != null
        if (wantListen && !airMouseListenerRegistered) {
            sensorManager.registerListener(airMouseListener, gyroSensor, SensorManager.SENSOR_DELAY_FASTEST)
            val gravSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (gravSensor != null) {
                sensorManager.registerListener(airMouseListener, gravSensor, SensorManager.SENSOR_DELAY_GAME)
            }
            lastAirMouseTsNs = 0L
            airMouseAccumulator.reset()
            airMouseListenerRegistered = true
        } else if (!wantListen && airMouseListenerRegistered) {
            sensorManager?.unregisterListener(airMouseListener)
            airMouseListenerRegistered = false
            lastAirMouseTsNs = 0L
            airMouseAccumulator.reset()
        }
    }

    fun setAirMouseSensitivity(v: Float) = viewModelScope.launch {
        settingsRepository.setAirMouseSensitivity(v.coerceIn(0.4f, 3.5f))
    }

    private fun effectiveMouseMask(): Int {
        val t = trackpadState.value
        return if (t.dragLockEnabled) t.activeButtonsMask or HidProtocol.MOUSE_LEFT else t.activeButtonsMask
    }

    // ---- Landscape Keyboard Actions ----

    fun onKeyboardKeyDown(hidKeyCode: Int) {
        if (activeKeyCodes.size < 6) {
            activeKeyCodes.add(hidKeyCode)
        }
        dispatchKeyboardReport()
    }

    fun onKeyboardKeyUp(hidKeyCode: Int) {
        activeKeyCodes.remove(hidKeyCode)
        // Consume sticky modifiers after a non-modifier key is released
        if (activeKeyCodes.isEmpty() && keyboardState.value.stickyModifiers != 0) {
            keyboardState.update { it.copy(stickyModifiers = 0) }
        }
        dispatchKeyboardReport()
    }

    fun toggleStickyModifier(modBit: Int) {
        keyboardState.update { state ->
            val next = state.stickyModifiers xor modBit
            state.copy(stickyModifiers = next)
        }
        dispatchKeyboardReport()
    }

    fun setHeldModifier(modBit: Int, held: Boolean) {
        keyboardState.update { state ->
            val next = if (held) state.heldModifiers or modBit else state.heldModifiers and modBit.inv()
            state.copy(heldModifiers = next)
        }
        dispatchKeyboardReport()
    }

    fun sendKeyComboTap(modifiers: Int, hidKeyCode: Int) {
        bleClient.sendReliable(HidProtocol.encodeKeyTap(modifiers, hidKeyCode, holdMs = 20))
    }

    fun sendTextBurst(text: String) {
        val delayMs = uiState.value.settings.typingDelayMs
        HidProtocol.encodeTextBurstChunks(delayMs, text).forEach { chunk ->
            bleClient.sendReliable(chunk)
        }
    }

    // ---- Portrait Phone Soft-Keyboard Live Forwarding ----

    fun syncPhoneKeyboardText(newText: String) {
        val diff = HidProtocol.computeCursorAwareDiff(phoneTextSyncState, newText)
        phoneTextSyncState = diff.nextState
        if (diff.cursorMoves != 0 || diff.backspaces > 0 || diff.textToType.isNotEmpty()) {
            phoneKbChannel.trySend(PhoneKbCommand.CursorEdit(diff))
        }
    }

    fun resetPhoneKeyboardSync(syncedText: String = "", pcCursor: Int = syncedText.length) {
        phoneTextSyncState = HidProtocol.PhoneTextBufferState(
            syncedText = syncedText,
            pcCursor = pcCursor.coerceIn(0, syncedText.length),
        )
    }

    fun sendPhoneComboTap(modifiers: Int, hidKeyCode: Int) {
        phoneKbChannel.trySend(PhoneKbCommand.ComboTap(modifiers, hidKeyCode))
    }

    fun sendPhoneTextBurst(text: String) {
        if (text.isNotEmpty()) {
            phoneKbChannel.trySend(PhoneKbCommand.TextBurst(text))
        }
    }

    private fun dispatchKeyboardReport() {
        val state = keyboardState.value
        val combinedMods = state.stickyModifiers or state.heldModifiers
        val keys = activeKeyCodes.take(6).toIntArray()
        keyboardState.update { it.copy(activeKeysCount = keys.size) }
        bleClient.sendFastDiscrete(HidProtocol.encodeKeyboardRaw(combinedMods, keys))
    }

    // ---- Gamepad Actions ----

    fun updateLeftStick(x: Int, y: Int) {
        gamepadState.update { it.copy(lx = x, ly = y) }
        dispatchGamepadReport()
    }

    fun updateRightStick(x: Int, y: Int) {
        gamepadState.update { it.copy(rx = x, ry = y) }
        dispatchGamepadReport()
    }

    fun updateHat(hat: Int) {
        gamepadState.update { it.copy(hat = hat) }
        dispatchGamepadReport()
    }

    fun setGamepadButton(buttonBit: Int, pressed: Boolean) {
        gamepadState.update { current ->
            val nextButtons = if (pressed) current.buttonsMask or buttonBit else current.buttonsMask and buttonBit.inv()
            val lt = if (buttonBit == HidKeyCodes.GP_L2) (if (pressed) 127 else -128) else current.lt
            val rt = if (buttonBit == HidKeyCodes.GP_R2) (if (pressed) 127 else -128) else current.rt
            current.copy(buttonsMask = nextButtons, lt = lt, rt = rt)
        }
        dispatchGamepadReport()
    }

    fun setGyroActive(active: Boolean) {
        val wantListen = active && uiState.value.settings.gyroSteeringEnabled
        if (wantListen && !gyroListenerRegistered) {
            val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            if (sensor != null) {
                sensorManager.registerListener(gyroListener, sensor, SensorManager.SENSOR_DELAY_GAME)
                gyroListenerRegistered = true
            }
        } else if (!wantListen && gyroListenerRegistered) {
            sensorManager?.unregisterListener(gyroListener)
            gyroListenerRegistered = false
            gamepadState.update { it.copy(gyroSteerX = 0) }
            dispatchGamepadReport()
        }
    }

    private fun dispatchGamepadReport() {
        val g = gamepadState.value
        val effectiveLx = if (uiState.value.settings.gyroSteeringEnabled && abs(g.gyroSteerX) > abs(g.lx)) {
            g.gyroSteerX
        } else {
            g.lx
        }
        bleClient.sendFast(
            HidProtocol.encodeGamepadState(
                lx = effectiveLx,
                ly = g.ly,
                rx = g.rx,
                ry = g.ry,
                lt = g.lt,
                rt = g.rt,
                hat = g.hat,
                buttons = g.buttonsMask,
            ),
        )
    }

    // ---- Remote & Camera Shutter ----

    fun sendConsumerTap(usageId: Int) {
        bleClient.sendFastDiscrete(HidProtocol.encodeConsumerControl(usageId, HidProtocol.CONSUMER_TAP))
    }

    fun setVolumeShutterIntercept(enabled: Boolean) {
        volumeShutterIntercept.value = enabled
    }

    // ---- Settings Persistence ----

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepository.setDynamicColor(enabled) }
    fun setAutoReconnect(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAutoReconnect(enabled) }
    fun setTrackpadSensitivity(v: Float) = viewModelScope.launch { settingsRepository.setTrackpadSensitivity(v) }
    fun setPointerAcceleration(v: Boolean) = viewModelScope.launch { settingsRepository.setPointerAcceleration(v) }
    fun setScrollSpeed(v: Float) = viewModelScope.launch { settingsRepository.setScrollSpeed(v) }
    fun setNaturalScroll(v: Boolean) = viewModelScope.launch { settingsRepository.setNaturalScroll(v) }
    fun setInvertEdgeScroll(v: Boolean) = viewModelScope.launch { settingsRepository.setInvertEdgeScroll(v) }
    fun setTapToClick(v: Boolean) = viewModelScope.launch { settingsRepository.setTapToClick(v) }
    fun setTypingDelayMs(v: Int) = viewModelScope.launch { settingsRepository.setTypingDelayMs(v) }
    fun setHapticsEnabled(v: Boolean) = viewModelScope.launch { settingsRepository.setHapticsEnabled(v) }
    fun setGyroSteeringEnabled(v: Boolean) = viewModelScope.launch {
        settingsRepository.setGyroSteeringEnabled(v)
        if (!v) setGyroActive(false)
    }

    fun setKeepScreenAwake(v: Boolean) = viewModelScope.launch { settingsRepository.setKeepScreenAwake(v) }
    fun setDongleLedBrightness(v: Int) = viewModelScope.launch {
        settingsRepository.setDongleLedBrightness(v)
        bleClient.sendReliable(HidProtocol.encodeConfig(v))
    }

    fun setControllerProfile(profile: HidProtocol.ControllerProfile) = viewModelScope.launch {
        settingsRepository.setControllerProfile(profile)
        val snap = bleClient.snapshot.value
        val ready = snap.linkState as? BleLinkState.Ready ?: return@launch
        if (snap.hostStatus.usbProfile != profile) {
            triggerProfileSwitchOnDongle(profile, ready.deviceName, ready.address)
        }
    }

    private fun triggerProfileSwitchOnDongle(
        profile: HidProtocol.ControllerProfile,
        deviceName: String,
        address: String,
    ) {
        reconnectJob?.cancel()
        profileSwitchPending.value = true
        bleClient.prepareForDongleReboot()
        bleClient.sendReliable(HidProtocol.encodeControllerProfile(profile))
        reconnectJob = viewModelScope.launch {
            withTimeoutOrNull(1800L) {
                bleClient.snapshot.first { it.linkState !is BleLinkState.Ready }
            }
            delay(1500L)
            val snap = bleClient.snapshot.value
            if (snap.linkState !is BleLinkState.Ready && snap.linkState !is BleLinkState.Connecting) {
                bleClient.connect(address, deviceName)
            }
            delay(4500L)
            profileSwitchPending.value = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        setGyroActive(false)
        setAirMouseLifecycle(false, airMouseDisplayRotation)
    }
}

class BridgeViewModelFactory(
    private val context: Context,
    private val bleClient: BleHidClient,
    private val settingsRepository: SettingsRepository,
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(BridgeViewModel::class.java)) {
            return BridgeViewModel(context.applicationContext, bleClient, settingsRepository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
