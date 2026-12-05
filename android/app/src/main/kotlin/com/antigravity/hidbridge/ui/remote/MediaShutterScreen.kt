package com.antigravity.hidbridge.ui.remote

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.antigravity.hidbridge.ble.HidKeyCodes
import com.antigravity.hidbridge.ui.BridgeUiState

@Composable
fun MediaShutterScreen(
    uiState: BridgeUiState,
    onTapKey: (Int) -> Unit,
    onConsumerTap: (Int) -> Unit,
    onToggleVolumeShutterIntercept: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current

    fun feedback() {
        if (uiState.settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Camera Shutter Hero Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 2.dp,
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
                        Text(
                            text = "Camera Shutter",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Triggers HID Volume Up (standard camera shutter on Android, iOS & laptops)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Button(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_VOLUME_UP)
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.size(68.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = "Snap Camera Shutter",
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Use phone Volume buttons as Shutter",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Switch(
                        checked = uiState.volumeShutterIntercept,
                        onCheckedChange = onToggleVolumeShutterIntercept,
                    )
                }
            }
        }

        // Android TV & Navigation D-Pad Deck
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Android TV & Navigation Deck",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.align(Alignment.Start),
                )

                // Circular-style D-Pad
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onTapKey(HidKeyCodes.KEY_UP)
                        },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "D-Pad Up")
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                feedback()
                                onTapKey(HidKeyCodes.KEY_LEFT)
                            },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "D-Pad Left")
                        }

                        Button(
                            onClick = {
                                feedback()
                                onTapKey(HidKeyCodes.KEY_ENTER)
                            },
                            shape = CircleShape,
                            modifier = Modifier.size(72.dp),
                        ) {
                            Text("OK", style = MaterialTheme.typography.titleMedium)
                        }

                        FilledTonalIconButton(
                            onClick = {
                                feedback()
                                onTapKey(HidKeyCodes.KEY_RIGHT)
                            },
                            modifier = Modifier.size(56.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "D-Pad Right")
                        }
                    }

                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onTapKey(HidKeyCodes.KEY_DOWN)
                        },
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "D-Pad Down")
                    }
                }

                // System Navigation Row: Back / Home / Search / Menu
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_BACK)
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "TV Back")
                    }
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_HOME)
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Filled.Home, contentDescription = "TV Home")
                    }
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_SEARCH)
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = "TV Search")
                    }
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onTapKey(HidKeyCodes.KEY_MENU)
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Filled.Menu, contentDescription = "Menu")
                    }
                }
            }
        }

        // Media Playback & Volume Strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Media & Volume", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_PREV)
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Filled.FastRewind, contentDescription = "Previous track")
                    }
                    Button(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_PLAY_PAUSE)
                        },
                        modifier = Modifier.height(52.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Play / Pause")
                    }
                    FilledTonalIconButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_NEXT)
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Filled.FastForward, contentDescription = "Next track")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilledTonalButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_VOLUME_DOWN)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Volume down")
                        Spacer(Modifier.width(4.dp))
                        Text("Vol -", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_MUTE)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = "Mute")
                        Spacer(Modifier.width(4.dp))
                        Text("Mute", maxLines = 1)
                    }
                    FilledTonalButton(
                        onClick = {
                            feedback()
                            onConsumerTap(HidKeyCodes.CONSUMER_VOLUME_UP)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume up")
                        Spacer(Modifier.width(4.dp))
                        Text("Vol +", maxLines = 1)
                    }
                }

                FilledTonalButton(
                    onClick = {
                        feedback()
                        onConsumerTap(HidKeyCodes.CONSUMER_POWER)
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Host Power / Sleep Key")
                }
            }
        }
    }
}
