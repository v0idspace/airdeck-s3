package com.antigravity.hidbridge.ui.keyboard

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.KeyboardTab
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.content.ClipboardManager
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antigravity.hidbridge.ble.HidKeyCodes
import com.antigravity.hidbridge.ui.BridgeUiState
import com.antigravity.hidbridge.ui.theme.BridgeTheme

private data class KeySpec(
    val primary: String,
    val shiftLabel: String = "",
    val code: Int,
    val weight: Float = 1f,
    val isModifierBit: Int = 0,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LandscapeKeyboardScreen(
    uiState: BridgeUiState,
    onKeyDown: (Int) -> Unit,
    onKeyUp: (Int) -> Unit,
    onToggleStickyModifier: (Int) -> Unit,
    onSendComboTap: (modifiers: Int, keyCode: Int) -> Unit,
    onSendTextBurst: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    var showImeSheet by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }

    val shiftActive = ((uiState.keyboard.stickyModifiers or uiState.keyboard.heldModifiers) and
        (HidKeyCodes.MOD_LSHIFT or HidKeyCodes.MOD_RSHIFT)) != 0

    fun keyHaptic() {
        if (uiState.settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    val fnRow = remember {
        listOf(
            KeySpec("Esc", code = HidKeyCodes.KEY_ESC, weight = 1.1f),
            KeySpec("F1", code = HidKeyCodes.KEY_F1),
            KeySpec("F2", code = HidKeyCodes.KEY_F2),
            KeySpec("F3", code = HidKeyCodes.KEY_F3),
            KeySpec("F4", code = HidKeyCodes.KEY_F4),
            KeySpec("F5", code = HidKeyCodes.KEY_F5),
            KeySpec("F6", code = HidKeyCodes.KEY_F6),
            KeySpec("F7", code = HidKeyCodes.KEY_F7),
            KeySpec("F8", code = HidKeyCodes.KEY_F8),
            KeySpec("F9", code = HidKeyCodes.KEY_F9),
            KeySpec("F10", code = HidKeyCodes.KEY_F10),
            KeySpec("F11", code = HidKeyCodes.KEY_F11),
            KeySpec("F12", code = HidKeyCodes.KEY_F12),
            KeySpec("Del", code = HidKeyCodes.KEY_DELETE, weight = 1.1f),
        )
    }

    val rowNum = remember {
        listOf(
            KeySpec("`", "~", HidKeyCodes.KEY_GRAVE, 0.9f),
            KeySpec("1", "!", HidKeyCodes.KEY_1),
            KeySpec("2", "@", HidKeyCodes.KEY_2),
            KeySpec("3", "#", HidKeyCodes.KEY_3),
            KeySpec("4", "$", HidKeyCodes.KEY_4),
            KeySpec("5", "%", HidKeyCodes.KEY_5),
            KeySpec("6", "^", HidKeyCodes.KEY_6),
            KeySpec("7", "&", HidKeyCodes.KEY_7),
            KeySpec("8", "*", HidKeyCodes.KEY_8),
            KeySpec("9", "(", HidKeyCodes.KEY_9),
            KeySpec("0", ")", HidKeyCodes.KEY_0),
            KeySpec("-", "_", HidKeyCodes.KEY_MINUS),
            KeySpec("=", "+", HidKeyCodes.KEY_EQUAL),
            KeySpec("Bksp", code = HidKeyCodes.KEY_BACKSPACE, weight = 1.7f),
        )
    }

    val rowTop = remember {
        listOf(
            KeySpec("Tab", code = HidKeyCodes.KEY_TAB, weight = 1.4f),
            KeySpec("q", "Q", HidKeyCodes.KEY_Q),
            KeySpec("w", "W", HidKeyCodes.KEY_W),
            KeySpec("e", "E", HidKeyCodes.KEY_E),
            KeySpec("r", "R", HidKeyCodes.KEY_R),
            KeySpec("t", "T", HidKeyCodes.KEY_T),
            KeySpec("y", "Y", HidKeyCodes.KEY_Y),
            KeySpec("u", "U", HidKeyCodes.KEY_U),
            KeySpec("i", "I", HidKeyCodes.KEY_I),
            KeySpec("o", "O", HidKeyCodes.KEY_O),
            KeySpec("p", "P", HidKeyCodes.KEY_P),
            KeySpec("[", "{", HidKeyCodes.KEY_LEFT_BRACKET),
            KeySpec("]", "}", HidKeyCodes.KEY_RIGHT_BRACKET),
            KeySpec("\\", "|", HidKeyCodes.KEY_BACKSLASH, 1.2f),
        )
    }

    val rowHome = remember {
        listOf(
            KeySpec("Caps", code = HidKeyCodes.KEY_CAPS_LOCK, weight = 1.6f),
            KeySpec("a", "A", HidKeyCodes.KEY_A),
            KeySpec("s", "S", HidKeyCodes.KEY_S),
            KeySpec("d", "D", HidKeyCodes.KEY_D),
            KeySpec("f", "F", HidKeyCodes.KEY_F),
            KeySpec("g", "G", HidKeyCodes.KEY_G),
            KeySpec("h", "H", HidKeyCodes.KEY_H),
            KeySpec("j", "J", HidKeyCodes.KEY_J),
            KeySpec("k", "K", HidKeyCodes.KEY_K),
            KeySpec("l", "L", HidKeyCodes.KEY_L),
            KeySpec(";", ":", HidKeyCodes.KEY_SEMICOLON),
            KeySpec("'", "\"", HidKeyCodes.KEY_APOSTROPHE),
            KeySpec("Enter", code = HidKeyCodes.KEY_ENTER, weight = 1.9f),
        )
    }

    val rowBottom = remember {
        listOf(
            KeySpec("Shift", code = 0, weight = 1.9f, isModifierBit = HidKeyCodes.MOD_LSHIFT),
            KeySpec("z", "Z", HidKeyCodes.KEY_Z),
            KeySpec("x", "X", HidKeyCodes.KEY_X),
            KeySpec("c", "C", HidKeyCodes.KEY_C),
            KeySpec("v", "V", HidKeyCodes.KEY_V),
            KeySpec("b", "B", HidKeyCodes.KEY_B),
            KeySpec("n", "N", HidKeyCodes.KEY_N),
            KeySpec("m", "M", HidKeyCodes.KEY_M),
            KeySpec(",", "<", HidKeyCodes.KEY_COMMA),
            KeySpec(".", ">", HidKeyCodes.KEY_PERIOD),
            KeySpec("/", "?", HidKeyCodes.KEY_SLASH),
            KeySpec("▲", code = HidKeyCodes.KEY_UP),
            KeySpec("Shift", code = 0, weight = 1.3f, isModifierBit = HidKeyCodes.MOD_RSHIFT),
        )
    }

    val rowSpace = remember {
        listOf(
            KeySpec("Ctrl", code = 0, weight = 1.3f, isModifierBit = HidKeyCodes.MOD_LCTRL),
            KeySpec("Win", code = 0, weight = 1.1f, isModifierBit = HidKeyCodes.MOD_LGUI),
            KeySpec("Alt", code = 0, weight = 1.1f, isModifierBit = HidKeyCodes.MOD_LALT),
            KeySpec("Space", code = HidKeyCodes.KEY_SPACE, weight = 4.6f),
            KeySpec("AltGr", code = 0, weight = 1.1f, isModifierBit = HidKeyCodes.MOD_RALT),
            KeySpec("◀", code = HidKeyCodes.KEY_LEFT),
            KeySpec("▼", code = HidKeyCodes.KEY_DOWN),
            KeySpec("▶", code = HidKeyCodes.KEY_RIGHT),
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Toolbar: Clipboard Paste, Macros, Host LEDs, Phone IME Sheet
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistChip(
                onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    val clip = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                    if (!clip.isNullOrEmpty()) {
                        keyHaptic()
                        onSendTextBurst(clip)
                    }
                },
                label = { Text("Paste Clip") },
                leadingIcon = { Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = { showImeSheet = true },
                label = { Text("Phone IME / Voice") },
                leadingIcon = { Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp)) },
            )
            AssistChip(
                onClick = {
                    keyHaptic()
                    onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_C)
                },
                label = { Text("Ctrl+C") },
            )
            AssistChip(
                onClick = {
                    keyHaptic()
                    onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_V)
                },
                label = { Text("Ctrl+V") },
            )
            AssistChip(
                onClick = {
                    keyHaptic()
                    onSendComboTap(HidKeyCodes.MOD_LALT, HidKeyCodes.KEY_TAB)
                },
                label = { Text("Alt+Tab") },
            )
            AssistChip(
                onClick = {
                    keyHaptic()
                    onSendComboTap(HidKeyCodes.MOD_LGUI, HidKeyCodes.KEY_D)
                },
                label = { Text("Win+D") },
            )
            Spacer(Modifier.width(4.dp))
            HostLedPill("CAPS", uiState.ble.hostStatus.capsLock)
            HostLedPill("NUM", uiState.ble.hostStatus.numLock)
            HostLedPill("SCRL", uiState.ble.hostStatus.scrollLock)
        }

        // Physical-Style 6-Row Landscape Keyboard
        val allRows = listOf(fnRow, rowNum, rowTop, rowHome, rowBottom, rowSpace)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            allRows.forEachIndexed { rowIdx, row ->
                Row(
                    modifier = Modifier
                        .weight(if (rowIdx == 0) 0.78f else 1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    row.forEach { key ->
                        val activeModifier = key.isModifierBit != 0 &&
                            ((uiState.keyboard.stickyModifiers or uiState.keyboard.heldModifiers) and key.isModifierBit) != 0
                        val activeCaps = key.code == HidKeyCodes.KEY_CAPS_LOCK && uiState.ble.hostStatus.capsLock
                        KeyboardKeyCap(
                            spec = key,
                            shiftActive = shiftActive,
                            isHighlighted = activeModifier || activeCaps,
                            onPress = {
                                keyHaptic()
                                if (key.isModifierBit != 0) {
                                    onToggleStickyModifier(key.isModifierBit)
                                } else {
                                    onKeyDown(key.code)
                                }
                            },
                            onRelease = {
                                if (key.isModifierBit == 0) {
                                    onKeyUp(key.code)
                                }
                            },
                            modifier = Modifier
                                .weight(key.weight)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }

    if (showImeSheet) {
        ModalBottomSheet(onDismissRequest = { showImeSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Send Text Using Phone Keyboard / Voice", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { draftText = it },
                    label = { Text("Type or dictate text to send to USB host") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 4,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (draftText.isNotEmpty()) {
                                onSendTextBurst(draftText)
                                draftText = ""
                                showImeSheet = false
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Type on Host")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun KeyboardKeyCap(
    spec: KeySpec,
    shiftActive: Boolean,
    isHighlighted: Boolean,
    onPress: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pressed by remember { mutableStateOf(false) }

    val bg = when {
        pressed -> MaterialTheme.colorScheme.primary
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer
        spec.isModifierBit != 0 || spec.code >= HidKeyCodes.KEY_ENTER -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        pressed -> MaterialTheme.colorScheme.onPrimary
        isHighlighted -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val displayText = if (shiftActive && spec.shiftLabel.isNotEmpty()) {
        spec.shiftLabel
    } else if (spec.primary.length == 1 && spec.primary[0].isLetter()) {
        if (shiftActive) spec.primary.uppercase() else spec.primary
    } else {
        spec.primary
    }

    Surface(
        modifier = modifier
            .pointerInput(spec.code, spec.isModifierBit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPress()
                    do {
                        val ev = awaitPointerEvent()
                    } while (ev.changes.any { !it.changedToUpIgnoreConsumed() && it.pressed })
                    pressed = false
                    onRelease()
                }
            }
            .semantics { contentDescription = "Key ${spec.primary}" },
        shape = MaterialTheme.shapes.small,
        color = bg,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (isHighlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (spec.code) {
                HidKeyCodes.KEY_BACKSPACE -> Icon(
                    Icons.AutoMirrored.Filled.Backspace,
                    contentDescription = "Backspace",
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
                HidKeyCodes.KEY_ENTER -> Icon(
                    Icons.AutoMirrored.Filled.KeyboardReturn,
                    contentDescription = "Enter",
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
                HidKeyCodes.KEY_TAB -> Icon(
                    Icons.AutoMirrored.Filled.KeyboardTab,
                    contentDescription = "Tab",
                    tint = fg,
                    modifier = Modifier.size(16.dp),
                )
                else -> Text(
                    text = displayText,
                    color = fg,
                    fontSize = if (displayText.length > 2) 11.sp else 14.sp,
                    fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
private fun HostLedPill(label: String, active: Boolean) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = if (active) BridgeTheme.extendedColors.linkReadyContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) BridgeTheme.extendedColors.linkReady else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
        )
    }
}
