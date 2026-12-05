package com.antigravity.hidbridge

import android.app.Application
import com.antigravity.hidbridge.ble.BleHidClient
import com.antigravity.hidbridge.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HidBridgeApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var bleClient: BleHidClient
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        bleClient = BleHidClient(this)

        appScope.launch {
            val initial = settingsRepository.settingsFlow.first()
            if (initial.autoReconnect && initial.lastDeviceAddress.isNotBlank() && bleClient.checkBlePermissions()) {
                bleClient.connect(initial.lastDeviceAddress, initial.lastDeviceName.ifBlank { "S3 HID Bridge" })
            }
        }
    }
}
