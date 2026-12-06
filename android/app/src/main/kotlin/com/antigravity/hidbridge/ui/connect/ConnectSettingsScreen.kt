package com.antigravity.hidbridge.ui.connect

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Refresh
import java.util.Locale
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antigravity.hidbridge.ble.BleLinkState
import com.antigravity.hidbridge.ble.ScannedDongle
import com.antigravity.hidbridge.ui.BridgeUiState
import com.antigravity.hidbridge.ui.theme.BridgeTheme
import com.antigravity.hidbridge.ui.theme.TabularTelemetryStyle
import com.antigravity.hidbridge.ui.theme.ThemeMode
import kotlin.math.roundToInt

@Composable
fun ConnectSettingsScreen(
    uiState: BridgeUiState,
    onRefreshPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectDevice: (address: String, name: String) -> Unit,
    onDisconnect: () -> Unit,
    onForgetBond: (address: String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    onSetAutoReconnect: (Boolean) -> Unit,
    onSetSensitivity: (Float) -> Unit,
    onSetPointerAcceleration: (Boolean) -> Unit,
    onSetScrollSpeed: (Float) -> Unit,
    onSetNaturalScroll: (Boolean) -> Unit,
    onSetInvertEdgeScroll: (Boolean) -> Unit,
    onSetTypingDelayMs: (Int) -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetKeepAwake: (Boolean) -> Unit,
    onSetLedBrightness: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ble = uiState.ble
    val settings = uiState.settings

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        onRefreshPermissions()
        onStartScan()
    }

    val btEnableLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) {
        onRefreshPermissions()
    }

    fun requestBlePermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(perms)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "top_spacer") { Spacer(Modifier.height(4.dp)) }

        // Contextual Permission & Radio Rationale Card (Material Guidelines R9.1-R9.3)
        if (!ble.hasPermissions || !ble.bluetoothEnabled) {
            item(key = "ble_setup_card") {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = if (!ble.hasPermissions) "Bluetooth Permission Needed" else "Turn On Bluetooth",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            text = if (!ble.hasPermissions) {
                                "S3 HID Bridge uses Bluetooth Low Energy only to pair and send trackpad, keyboard, and gamepad input directly to your ESP32-S3 dongle. No location data is collected."
                            } else {
                                "Enable Bluetooth on your phone to discover and control your ESP32-S3 HID dongle."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!ble.hasPermissions) {
                                Button(onClick = ::requestBlePermissions) {
                                    Text("Grant Bluetooth Access")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                        context.startActivity(intent)
                                    },
                                ) {
                                    Text("App Settings")
                                }
                            } else {
                                Button(
                                    onClick = {
                                        btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                                    },
                                ) {
                                    Text("Enable Bluetooth")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Dongle Telemetry Card
        item(key = "dongle_status_card") {
            val isReady = ble.linkState is BleLinkState.Ready
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ESP32-S3 HID Dongle", style = MaterialTheme.typography.titleMedium)
                            val subtitle = when (val link = ble.linkState) {
                                is BleLinkState.Ready -> "${link.deviceName} (${link.address})"
                                is BleLinkState.Connecting -> "Connecting to ${link.deviceName}…"
                                is BleLinkState.Securing -> "JustWorks pairing with ${link.deviceName}…"
                                is BleLinkState.Error -> link.message
                                BleLinkState.Disconnected -> "No active connection"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isReady) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Connected",
                                tint = BridgeTheme.extendedColors.linkReady,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryChip(
                            label = if (ble.hostStatus.usbMounted) "USB Mounted" else "USB Idle",
                            highlighted = ble.hostStatus.usbMounted,
                        )
                        TelemetryChip(
                            label = if (ble.hostStatus.linkEncrypted) "BLE Encrypted" else "Unpaired",
                            highlighted = ble.hostStatus.linkEncrypted,
                        )
                        TelemetryChip(
                            label = settings.controllerProfile.shortLabel,
                            highlighted = ble.hostStatus.usbMounted &&
                                ble.hostStatus.usbProfile == settings.controllerProfile,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Text(
                                text = "${ble.packetsSent} pkts",
                                style = TabularTelemetryStyle,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = {
                                if (!ble.hasPermissions) requestBlePermissions()
                                else if (ble.isScanning) onStopScan()
                                else onStartScan()
                            },
                            enabled = ble.bluetoothEnabled || !ble.hasPermissions,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (ble.isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Stop Scan")
                            } else {
                                Icon(Icons.AutoMirrored.Filled.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Scan for S3 Bridge")
                            }
                        }

                        if (isReady || ble.linkState is BleLinkState.Connecting) {
                            FilledTonalButton(onClick = onDisconnect) {
                                Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Disconnect")
                            }
                        } else if (settings.lastDeviceAddress.isNotBlank()) {
                            FilledTonalButton(
                                onClick = {
                                    onConnectDevice(settings.lastDeviceAddress, settings.lastDeviceName.ifBlank { "S3 HID Bridge" })
                                },
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Reconnect")
                            }
                        }
                    }
                }
            }
        }

        // Discovered Devices List
        if (ble.devices.isNotEmpty()) {
            item(key = "devices_header") {
                Text(
                    text = "Nearby & Bonded Dongles",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items(
                items = ble.devices,
                key = { it.address },
            ) { dev ->
                DongleRow(
                    dongle = dev,
                    isConnected = (ble.linkState as? BleLinkState.Ready)?.address == dev.address,
                    onConnect = { onConnectDevice(dev.address, dev.name) },
                    onForget = { onForgetBond(dev.address) },
                )
            }
        }

        // Appearance & Material You Settings (Material Guidelines R1.1, R1.9)
        item(key = "appearance_card") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Appearance (Material You)", style = MaterialTheme.typography.titleMedium)

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = ThemeMode.entries.size),
                                label = {
                                    Text(
                                        text = when (mode) {
                                            ThemeMode.SYSTEM -> "System"
                                            ThemeMode.LIGHT -> "Light"
                                            ThemeMode.DARK -> "Dark"
                                            ThemeMode.AMOLED -> "AMOLED"
                                        },
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                    }

                    if (settings.themeMode == ThemeMode.AMOLED) {
                        Text(
                            text = "AMOLED Dark active: pure #000000 black background surfaces.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsSwitchRow(
                            title = "Dynamic Wallpaper Color",
                            subtitle = "Adapt palette from Android wallpaper",
                            checked = settings.dynamicColor,
                            onCheckedChange = onSetDynamicColor,
                        )
                    }
                }
            }
        }

        // Input & Hardware Tuning Card
        item(key = "input_settings_card") {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Input & Dongle Behavior", style = MaterialTheme.typography.titleMedium)

                    SettingsSwitchRow(
                        title = "Auto-Reconnect on Launch",
                        subtitle = "Reconnect automatically to last paired S3 dongle",
                        checked = settings.autoReconnect,
                        onCheckedChange = onSetAutoReconnect,
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Pointer Acceleration",
                        subtitle = "Faster cursor sweep on quick flicks",
                        checked = settings.pointerAcceleration,
                        onCheckedChange = onSetPointerAcceleration,
                    )
                    Text("Trackpad Sensitivity: ${String.format(Locale.US, "%.2fx", settings.trackpadSensitivity)}")
                    Slider(
                        value = settings.trackpadSensitivity,
                        onValueChange = onSetSensitivity,
                        valueRange = 0.5f..3.0f,
                    )
                    Text("Scroll Speed: ${String.format(Locale.US, "%.2fx", settings.scrollSpeed)}")
                    Slider(
                        value = settings.scrollSpeed,
                        onValueChange = onSetScrollSpeed,
                        valueRange = 0.4f..2.5f,
                    )
                    SettingsSwitchRow(
                        title = "Natural Scroll",
                        subtitle = "Content moves in the same direction as your fingers",
                        checked = settings.naturalScroll,
                        onCheckedChange = onSetNaturalScroll,
                    )
                    SettingsSwitchRow(
                        title = "Reverse Edge Scrollbar Direction",
                        subtitle = "Flip only the right-edge scroll bar relative to 2-finger scroll",
                        checked = settings.invertEdgeScroll,
                        onCheckedChange = onSetInvertEdgeScroll,
                    )
                    Text("Clipboard Typing Pace: ${settings.typingDelayMs} ms / key")
                    Slider(
                        value = settings.typingDelayMs.toFloat(),
                        onValueChange = { onSetTypingDelayMs(it.roundToInt()) },
                        valueRange = 2f..30f,
                    )
                    Text("Dongle RGB LED Brightness: ${settings.dongleLedBrightness}")
                    Slider(
                        value = settings.dongleLedBrightness.toFloat(),
                        onValueChange = { onSetLedBrightness(it.roundToInt()) },
                        valueRange = 0f..160f,
                    )
                    HorizontalDivider()
                    SettingsSwitchRow(
                        title = "Haptic Touch Feedback",
                        subtitle = "Vibrate subtly on clicks, keys and gamepad buttons",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onSetHaptics,
                    )
                    SettingsSwitchRow(
                        title = "Keep Screen Awake",
                        subtitle = "Prevent sleep while using Trackpad, Keyboard, or Gamepad",
                        checked = settings.keepScreenAwake,
                        onCheckedChange = onSetKeepAwake,
                    )
                }
            }
        }

        item(key = "bottom_spacer") { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun DongleRow(
    dongle: ScannedDongle,
    isConnected: Boolean,
    onConnect: () -> Unit,
    onForget: () -> Unit,
) {
    Surface(
        onClick = onConnect,
        shape = MaterialTheme.shapes.large,
        color = if (isConnected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        ListItem(
            headlineContent = { Text(dongle.name) },
            supportingContent = {
                Text("${dongle.address} • ${dongle.rssi} dBm • ${if (dongle.isBonded) "Paired" else "New"}")
            },
            leadingContent = {
                Icon(Icons.Filled.Bluetooth, contentDescription = null)
            },
            trailingContent = {
                if (dongle.isBonded) {
                    IconButton(onClick = onForget) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = "Unpair ${dongle.name}")
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        )
    }
}

@Composable
private fun TelemetryChip(label: String, highlighted: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (highlighted) {
            BridgeTheme.extendedColors.linkReadyContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) {
                BridgeTheme.extendedColors.linkReady
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
