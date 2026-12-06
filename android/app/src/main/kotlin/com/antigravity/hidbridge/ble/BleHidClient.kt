package com.antigravity.hidbridge.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Immutable
data class ScannedDongle(
    val name: String,
    val address: String,
    val rssi: Int,
    val isBonded: Boolean,
)

@Immutable
sealed interface BleLinkState {
    data object Disconnected : BleLinkState
    data class Connecting(val deviceName: String, val address: String) : BleLinkState
    data class Securing(val deviceName: String, val address: String) : BleLinkState
    data class Ready(val deviceName: String, val address: String) : BleLinkState
    data class Error(val message: String) : BleLinkState
}

@Immutable
data class BleControllerSnapshot(
    val bluetoothSupported: Boolean = true,
    val bluetoothEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val isScanning: Boolean = false,
    val linkState: BleLinkState = BleLinkState.Disconnected,
    val hostStatus: HidProtocol.HostStatus = HidProtocol.HostStatus(),
    val devices: ImmutableList<ScannedDongle> = persistentListOf(),
    val packetsSent: Long = 0L,
)

@SuppressLint("MissingPermission")
class BleHidClient(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    private val _snapshot = MutableStateFlow(
        BleControllerSnapshot(
            bluetoothSupported = adapter != null,
            bluetoothEnabled = adapter?.isEnabled == true,
            hasPermissions = checkBlePermissions(),
        ),
    )
    val snapshot: StateFlow<BleControllerSnapshot> = _snapshot.asStateFlow()

    private val discoveredMap = linkedMapOf<String, ScannedDongle>()
    private var scanJob: Job? = null
    private var activeScanner: BluetoothLeScanner? = null

    private var gatt: BluetoothGatt? = null
    private var fastInputChar: BluetoothGattCharacteristic? = null
    private var reliableCmdChar: BluetoothGattCharacteristic? = null
    private var hostStatusChar: BluetoothGattCharacteristic? = null

    private var targetName: String = "S3 HID Bridge"
    private var targetAddress: String = ""
    private var manualDisconnect = false
    @Volatile
    private var expectingReboot = false

    // Latest-wins slot (with additive mouse delta coalescing) + FIFO queues for clicks & reliable commands.
    private val writeMutex = Mutex()
    private val reliableQueue = Channel<ByteArray>(capacity = 512)
    private val discreteFastQueue = Channel<ByteArray>(capacity = 32)
    private var pendingFastPayload: ByteArray? = null
    private var writeInFlight = false
    private val wakeupSignal = Channel<Unit>(capacity = Channel.CONFLATED)
    private var pendingBondAddress: String? = null

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                    val enabled = state == BluetoothAdapter.STATE_ON
                    _snapshot.update { it.copy(bluetoothEnabled = enabled) }
                    if (!enabled) {
                        cleanupGatt()
                        _snapshot.update { it.copy(isScanning = false, linkState = BleLinkState.Disconnected) }
                    }
                }
                BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                    val dev = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val bondState = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                    if (dev != null && dev.address == pendingBondAddress) {
                        if (bondState == BluetoothDevice.BOND_BONDED) {
                            pendingBondAddress = null
                            finishLinkSetup()
                        } else if (bondState == BluetoothDevice.BOND_NONE) {
                            pendingBondAddress = null
                            _snapshot.update { it.copy(linkState = BleLinkState.Error("Bluetooth pairing was cancelled")) }
                        }
                    }
                    refreshScanBondStates()
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(context, btStateReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        startWriterLoop()
    }

    fun refreshCapabilities() {
        _snapshot.update {
            it.copy(
                bluetoothSupported = adapter != null,
                bluetoothEnabled = adapter?.isEnabled == true,
                hasPermissions = checkBlePermissions(),
            )
        }
    }

    fun checkBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            hasPermission(android.Manifest.permission.BLUETOOTH_SCAN) &&
                hasPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            hasPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun hasPermission(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    fun startScan(durationMs: Long = 10_000L) {
        refreshCapabilities()
        val snap = _snapshot.value
        if (!snap.bluetoothSupported || !snap.bluetoothEnabled || !snap.hasPermissions) return
        val scanner = adapter?.bluetoothLeScanner ?: return

        stopScan()
        discoveredMap.clear()

        // Include already-bonded S3 HID Bridge devices immediately for instant reconnect.
        adapter.bondedDevices?.forEach { dev ->
            if (dev.name?.contains("HID Bridge", ignoreCase = true) == true) {
                discoveredMap[dev.address] = ScannedDongle(
                    name = dev.name ?: "S3 HID Bridge",
                    address = dev.address,
                    rssi = -50,
                    isBonded = true,
                )
            }
        }
        _snapshot.update { it.copy(isScanning = true, devices = discoveredMap.values.toImmutableList()) }

        activeScanner = scanner
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(HidProtocol.SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(listOf(filter), settings, scanCallback)

        scanJob = scope.launch {
            delay(durationMs)
            stopScan()
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        runCatching { activeScanner?.stopScan(scanCallback) }
        activeScanner = null
        _snapshot.update { it.copy(isScanning = false) }
    }

    fun connect(address: String, displayName: String = "S3 HID Bridge") {
        refreshCapabilities()
        val snap = _snapshot.value
        if (!snap.bluetoothSupported || !snap.bluetoothEnabled || !snap.hasPermissions) {
            _snapshot.update { it.copy(linkState = BleLinkState.Error("Enable Bluetooth and grant permissions first")) }
            return
        }
        if (address.isBlank()) return
        val device = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: run {
            _snapshot.update { it.copy(linkState = BleLinkState.Error("Invalid Bluetooth address")) }
            return
        }

        stopScan()
        manualDisconnect = false
        expectingReboot = false
        cleanupGatt()

        targetAddress = address
        targetName = device.name ?: displayName
        _snapshot.update { it.copy(linkState = BleLinkState.Connecting(targetName, targetAddress)) }

        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    fun disconnect() {
        manualDisconnect = true
        sendPanicRelease()
        cleanupGatt()
        _snapshot.update {
            it.copy(
                linkState = BleLinkState.Disconnected,
                hostStatus = HidProtocol.HostStatus(),
            )
        }
    }

    fun forgetBond(address: String) {
        if (address == targetAddress) {
            disconnect()
        }
        val dev = runCatching { adapter?.getRemoteDevice(address) }.getOrNull() ?: return
        runCatching {
            val removeBond = dev.javaClass.getMethod("removeBond")
            removeBond.invoke(dev)
        }
        discoveredMap.remove(address)
        _snapshot.update { it.copy(devices = discoveredMap.values.toImmutableList()) }
    }

    fun prepareForDongleReboot() {
        expectingReboot = true
    }

    fun sendFast(payload: ByteArray) {
        if (_snapshot.value.linkState !is BleLinkState.Ready) return
        scope.launch {
            writeMutex.withLock {
                pendingFastPayload = HidProtocol.coalesceFastMousePacket(pendingFastPayload, payload)
            }
            wakeupSignal.trySend(Unit)
        }
    }

    /** Queues discrete low-latency HID state edges (clicks, raw keys, media) without overwriting moves. */
    fun sendFastDiscrete(payload: ByteArray) {
        if (_snapshot.value.linkState !is BleLinkState.Ready) return
        discreteFastQueue.trySend(payload)
        wakeupSignal.trySend(Unit)
    }

    fun sendReliable(payload: ByteArray) {
        if (_snapshot.value.linkState !is BleLinkState.Ready) return
        reliableQueue.trySend(payload)
        wakeupSignal.trySend(Unit)
    }

    fun sendPanicRelease() {
        if (gatt == null || reliableCmdChar == null) return
        while (discreteFastQueue.tryReceive().isSuccess) {
            // Drain pending discrete clicks before emergency release
        }
        scope.launch {
            writeMutex.withLock { pendingFastPayload = null }
        }
        reliableQueue.trySend(HidProtocol.encodePanicRelease())
        wakeupSignal.trySend(Unit)
    }

    private fun startWriterLoop() {
        scope.launch {
            while (true) {
                wakeupSignal.receive()
                while (true) {
                    val activeGatt = gatt ?: break
                    val canWrite = writeMutex.withLock { !writeInFlight }
                    if (!canWrite) break

                    val reliableNext = reliableQueue.tryReceive().getOrNull()
                    if (reliableNext != null) {
                        val char = reliableCmdChar ?: continue
                        val started = dispatchWrite(
                            activeGatt,
                            char,
                            reliableNext,
                            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                        )
                        if (!started) break
                        continue
                    }

                    val discreteNext = discreteFastQueue.tryReceive().getOrNull()
                    if (discreteNext != null) {
                        val char = fastInputChar ?: continue
                        val started = dispatchWrite(
                            activeGatt,
                            char,
                            discreteNext,
                            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                        )
                        if (!started) break
                        continue
                    }

                    val fastNext = writeMutex.withLock {
                        val copy = pendingFastPayload
                        pendingFastPayload = null
                        copy
                    }
                    if (fastNext != null) {
                        val char = fastInputChar ?: continue
                        val started = dispatchWrite(
                            activeGatt,
                            char,
                            fastNext,
                            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                        )
                        if (!started) break
                        continue
                    }
                    break
                }
            }
        }
    }

    private suspend fun dispatchWrite(
        activeGatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        payload: ByteArray,
        writeType: Int,
    ): Boolean {
        writeMutex.withLock { writeInFlight = true }
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeGatt.writeCharacteristic(characteristic, payload, writeType) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            characteristic.writeType = writeType
            @Suppress("DEPRECATION")
            characteristic.value = payload
            @Suppress("DEPRECATION")
            activeGatt.writeCharacteristic(characteristic)
        }
        if (!ok) {
            writeMutex.withLock { writeInFlight = false }
            return false
        }
        _snapshot.update { it.copy(packetsSent = it.packetsSent + 1L) }
        return true
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val dev = result.device ?: return
            val name = result.scanRecord?.deviceName ?: dev.name ?: "S3 HID Bridge"
            discoveredMap[dev.address] = ScannedDongle(
                name = name,
                address = dev.address,
                rssi = result.rssi,
                isBonded = dev.bondState == BluetoothDevice.BOND_BONDED,
            )
            _snapshot.update { it.copy(devices = discoveredMap.values.toImmutableList()) }
        }

        override fun onScanFailed(errorCode: Int) {
            _snapshot.update {
                it.copy(
                    isScanning = false,
                    linkState = BleLinkState.Error("BLE scan failed (code $errorCode)"),
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                val plannedReboot = expectingReboot
                expectingReboot = false
                cleanupGatt()
                val msg = if (manualDisconnect || plannedReboot) null else "Disconnected (GATT $status)"
                _snapshot.update {
                    it.copy(
                        linkState = if (msg != null) BleLinkState.Error(msg) else BleLinkState.Disconnected,
                        hostStatus = HidProtocol.HostStatus(),
                    )
                }
                return
            }

            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                gatt.requestMtu(247)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                expectingReboot = false
                cleanupGatt()
                _snapshot.update {
                    it.copy(
                        linkState = BleLinkState.Disconnected,
                        hostStatus = HidProtocol.HostStatus(),
                    )
                }
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            gatt.discoverServices()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _snapshot.update { it.copy(linkState = BleLinkState.Error("Service discovery failed ($status)")) }
                return
            }
            val svc = gatt.getService(HidProtocol.SERVICE_UUID)
            if (svc == null) {
                _snapshot.update { it.copy(linkState = BleLinkState.Error("Not a compatible S3 HID Bridge")) }
                cleanupGatt()
                return
            }
            fastInputChar = svc.getCharacteristic(HidProtocol.CHAR_FAST_INPUT_UUID)
            reliableCmdChar = svc.getCharacteristic(HidProtocol.CHAR_RELIABLE_CMD_UUID)
            hostStatusChar = svc.getCharacteristic(HidProtocol.CHAR_HOST_STATUS_UUID)

            if (fastInputChar == null || reliableCmdChar == null || hostStatusChar == null) {
                _snapshot.update { it.copy(linkState = BleLinkState.Error("HID Bridge characteristics missing")) }
                cleanupGatt()
                return
            }

            val dev = gatt.device
            if (dev.bondState != BluetoothDevice.BOND_BONDED) {
                _snapshot.update { it.copy(linkState = BleLinkState.Securing(targetName, targetAddress)) }
                pendingBondAddress = dev.address
                dev.createBond()
            } else {
                finishLinkSetup()
            }
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == HidProtocol.CHAR_HOST_STATUS_UUID) {
                @Suppress("DEPRECATION")
                val value = characteristic.value ?: return
                HidProtocol.decodeHostStatus(value)?.let { parsed ->
                    _snapshot.update { it.copy(hostStatus = parsed) }
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == HidProtocol.CHAR_HOST_STATUS_UUID) {
                HidProtocol.decodeHostStatus(value)?.let { parsed ->
                    _snapshot.update { it.copy(hostStatus = parsed) }
                }
            }
        }

        @Suppress("OVERRIDE_DEPRECATION")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid == HidProtocol.CHAR_HOST_STATUS_UUID) {
                @Suppress("DEPRECATION")
                val value = characteristic.value ?: return
                HidProtocol.decodeHostStatus(value)?.let { parsed ->
                    _snapshot.update { it.copy(hostStatus = parsed) }
                }
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == HidProtocol.CHAR_HOST_STATUS_UUID) {
                HidProtocol.decodeHostStatus(value)?.let { parsed ->
                    _snapshot.update { it.copy(hostStatus = parsed) }
                }
            }
        }

        override fun onDescriptorWrite(
            gatt: BluetoothGatt,
            descriptor: BluetoothGattDescriptor,
            status: Int,
        ) {
            hostStatusChar?.let { gatt.readCharacteristic(it) }
            _snapshot.update { it.copy(linkState = BleLinkState.Ready(targetName, targetAddress)) }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            scope.launch {
                writeMutex.withLock { writeInFlight = false }
                wakeupSignal.trySend(Unit)
            }
        }
    }

    private fun finishLinkSetup() {
        val activeGatt = gatt ?: return
        val statusChar = hostStatusChar ?: return
        activeGatt.setCharacteristicNotification(statusChar, true)
        val cccd = statusChar.getDescriptor(HidProtocol.CCCD_UUID)
        if (cccd != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                activeGatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                activeGatt.writeDescriptor(cccd)
            }
        } else {
            activeGatt.readCharacteristic(statusChar)
            _snapshot.update { it.copy(linkState = BleLinkState.Ready(targetName, targetAddress)) }
        }
    }

    private fun refreshScanBondStates() {
        if (discoveredMap.isEmpty()) return
        discoveredMap.entries.forEach { entry ->
            val dev = runCatching { adapter?.getRemoteDevice(entry.key) }.getOrNull()
            if (dev != null) {
                entry.setValue(entry.value.copy(isBonded = dev.bondState == BluetoothDevice.BOND_BONDED))
            }
        }
        _snapshot.update { it.copy(devices = discoveredMap.values.toImmutableList()) }
    }

    private fun cleanupGatt() {
        pendingBondAddress = null
        fastInputChar = null
        reliableCmdChar = null
        hostStatusChar = null
        scope.launch {
            writeMutex.withLock {
                writeInFlight = false
                pendingFastPayload = null
            }
        }
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
    }
}
