package com.antigravity.hidbridge.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material.icons.filled.UsbOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antigravity.hidbridge.ble.BleControllerSnapshot
import com.antigravity.hidbridge.ble.BleLinkState
import com.antigravity.hidbridge.ui.navigation.BridgeDestination
import com.antigravity.hidbridge.ui.theme.BridgeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BridgeTopBar(
    currentDestination: BridgeDestination,
    bleSnapshot: BleControllerSnapshot,
    hasActiveHeldInputs: Boolean,
    onOpenModeMenu: () -> Unit,
    onOpenConnect: () -> Unit,
    onPanicRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
        title = {
            Column {
                Text(
                    text = currentDestination.label,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinkStatusLine(bleSnapshot = bleSnapshot, onClick = onOpenConnect)
            }
        },
        actions = {
            FilledTonalIconButton(
                onClick = onOpenModeMenu,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.Apps,
                    contentDescription = "Switch input mode",
                )
            }
            Spacer(Modifier.width(4.dp))
            FilledTonalIconButton(
                onClick = onPanicRelease,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (hasActiveHeldInputs) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = if (hasActiveHeldInputs) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                ),
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = "Release stuck inputs",
                )
            }
        },
    )
}

@Composable
fun CompactLandscapeStatusChipRow(
    currentDestination: BridgeDestination,
    bleSnapshot: BleControllerSnapshot,
    hasActiveHeldInputs: Boolean,
    onOpenModeMenu: () -> Unit,
    onOpenConnect: () -> Unit,
    onPanicRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            onClick = onOpenModeMenu,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = currentDestination.selectedIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = currentDestination.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Icon(
                    imageVector = Icons.Filled.Apps,
                    contentDescription = "Open mode switcher",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Surface(
            onClick = onOpenConnect,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                LinkStatusLine(bleSnapshot = bleSnapshot, onClick = null)
            }
        }

        Spacer(Modifier.weight(1f))

        Surface(
            onClick = onPanicRelease,
            shape = MaterialTheme.shapes.small,
            color = if (hasActiveHeldInputs) {
                MaterialTheme.colorScheme.tertiaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.RestartAlt,
                    contentDescription = "Release stuck inputs",
                    tint = if (hasActiveHeldInputs) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Unstick",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (hasActiveHeldInputs) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
fun LinkStatusLine(
    bleSnapshot: BleControllerSnapshot,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isReady = bleSnapshot.linkState is BleLinkState.Ready
    val dotColor by animateColorAsState(
        targetValue = when (bleSnapshot.linkState) {
            is BleLinkState.Ready -> BridgeTheme.extendedColors.linkReady
            is BleLinkState.Connecting, is BleLinkState.Securing -> BridgeTheme.extendedColors.warningAmber
            is BleLinkState.Error -> MaterialTheme.colorScheme.error
            BleLinkState.Disconnected -> MaterialTheme.colorScheme.outline
        },
        label = "linkDotColor",
    )

    val statusText = when (val link = bleSnapshot.linkState) {
        is BleLinkState.Ready -> if (bleSnapshot.hostStatus.usbMounted) {
            "${link.deviceName} • USB Ready"
        } else {
            "${link.deviceName} • Waiting USB"
        }
        is BleLinkState.Connecting -> "Connecting…"
        is BleLinkState.Securing -> "Pairing…"
        is BleLinkState.Error -> link.message
        BleLinkState.Disconnected -> "Not connected"
    }

    val content: @Composable () -> Unit = {
        Row(
            modifier = modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isReady) {
                Icon(
                    imageVector = if (bleSnapshot.hostStatus.usbMounted) Icons.Filled.Usb else Icons.Filled.UsbOff,
                    contentDescription = if (bleSnapshot.hostStatus.usbMounted) "USB host active" else "USB not mounted",
                    tint = if (bleSnapshot.hostStatus.usbMounted) {
                        BridgeTheme.extendedColors.linkReady
                    } else {
                        BridgeTheme.extendedColors.warningAmber
                    },
                    modifier = Modifier.size(14.dp),
                )
                Icon(
                    imageVector = if (bleSnapshot.hostStatus.linkEncrypted) Icons.Filled.Lock else Icons.Filled.LockOpen,
                    contentDescription = if (bleSnapshot.hostStatus.linkEncrypted) "BLE encrypted" else "BLE unencrypted",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            content()
        }
    } else {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModeSwitcherBottomSheet(
    currentDestination: BridgeDestination,
    onSelect: (BridgeDestination) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = "Input Modes",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            Text(
                text = "Dedicated screens for each USB HID accessory profile",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(12.dp))
            HorizontalDivider()
            BridgeDestination.entries.forEach { dest ->
                val selected = dest == currentDestination
                val subtitle = when (dest) {
                    BridgeDestination.TRACKPAD -> "Multi-touch cursor, vertical & horizontal side scroll"
                    BridgeDestination.PHONE_KB -> "Portrait typing with your phone's default keyboard & clipboard"
                    BridgeDestination.KEYBOARD -> "Landscape physical keyboard, modifiers & function keys"
                    BridgeDestination.GAMEPAD -> "Landscape dual sticks, triggers & Xbox / PS4 / Generic mode"
                    BridgeDestination.REMOTE -> "Android TV D-pad, media controls & camera shutter"
                    BridgeDestination.CONNECT -> "BLE pairing, sensitivity, scroll & LED settings"
                }
                Surface(
                    onClick = {
                        onSelect(dest)
                        onDismiss()
                    },
                    shape = MaterialTheme.shapes.medium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                ) {
                    ListItem(
                        headlineContent = { Text(dest.label) },
                        supportingContent = { Text(subtitle) },
                        leadingContent = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = null,
                            )
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = androidx.compose.ui.graphics.Color.Transparent,
                        ),
                        modifier = Modifier.semantics(mergeDescendants = true) {},
                        trailingContent = {
                            if (dest.prefersLandscape) {
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Text(
                                        text = "Landscape",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
