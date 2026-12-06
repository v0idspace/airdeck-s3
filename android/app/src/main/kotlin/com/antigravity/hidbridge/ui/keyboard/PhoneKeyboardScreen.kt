package com.antigravity.hidbridge.ui.keyboard

import android.content.ClipboardManager
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardReturn
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.antigravity.hidbridge.ble.HidKeyCodes
import com.antigravity.hidbridge.ui.BridgeUiState

@Composable
fun PhoneKeyboardScreen(
    uiState: BridgeUiState,
    onSyncText: (newText: String) -> Unit,
    onResetTextSync: (syncedText: String, pcCursor: Int) -> Unit,
    onSendComboTap: (modifiers: Int, keyCode: Int) -> Unit,
    onSendTextBurst: (String) -> Unit,
    onOpenLandscapeKeyboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val isPreview = LocalInspectionMode.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var liveForward by rememberSaveable { mutableStateOf(true) }
    var fieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(""))
    }

    fun bump() {
        if (uiState.settings.hapticsEnabled) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    LaunchedEffect(isPreview) {
        if (!isPreview) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Header: Live Forward switch + jump to full Landscape Keyboard
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FilterChip(
                selected = liveForward,
                onClick = {
                    liveForward = !liveForward
                    if (liveForward) {
                        onResetTextSync(fieldValue.text, fieldValue.selection.end)
                    }
                },
                label = { Text(if (liveForward) "Live Typing ON" else "Draft Only") },
                leadingIcon = {
                    Icon(Icons.Filled.FlashOn, contentDescription = null, modifier = Modifier.size(18.dp))
                },
            )

            FilledTonalButton(onClick = onOpenLandscapeKeyboard) {
                Icon(Icons.Filled.Keyboard, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Full Landscape KB")
            }
        }

        // Helper shortcut strip: Clipboard Paste, Ctrl+C / Ctrl+V / Ctrl+A / Ctrl+Z, Navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistChip(
                onClick = {
                    bump()
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    val clipText = cm?.primaryClip
                        ?.takeIf { it.itemCount > 0 }
                        ?.getItemAt(0)
                        ?.coerceToText(context)
                        ?.toString()
                        .orEmpty()
                    if (clipText.isNotEmpty()) {
                        val selMin = fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
                        val selMax = fieldValue.selection.max.coerceIn(0, fieldValue.text.length)
                        val updated = buildString {
                            append(fieldValue.text, 0, selMin)
                            append(clipText)
                            append(fieldValue.text, selMax, fieldValue.text.length)
                        }
                        fieldValue = TextFieldValue(updated, TextRange(selMin + clipText.length))
                        if (liveForward) {
                            onSyncText(updated)
                        } else {
                            onSendTextBurst(clipText)
                        }
                    }
                },
                label = { Text("Paste Clip") },
                leadingIcon = {
                    Icon(Icons.Filled.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_C) },
                label = { Text("Ctrl+C") },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_V) },
                label = { Text("Ctrl+V") },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_X) },
                label = { Text("Ctrl+X") },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_A) },
                label = { Text("Ctrl+A") },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(HidKeyCodes.MOD_LCTRL, HidKeyCodes.KEY_Z) },
                label = { Text("Ctrl+Z") },
            )
            AssistChip(
                onClick = {
                    bump()
                    val selMin = fieldValue.selection.min.coerceIn(0, fieldValue.text.length)
                    val selMax = fieldValue.selection.max.coerceIn(0, fieldValue.text.length)
                    if (liveForward && (selMin != selMax || selMin > 0)) {
                        val delStart = if (selMin != selMax) {
                            selMin
                        } else {
                            Character.offsetByCodePoints(fieldValue.text, selMin, -1)
                        }
                        val updated = fieldValue.text.removeRange(delStart, selMax)
                        fieldValue = TextFieldValue(updated, TextRange(delStart))
                        onSyncText(updated)
                    } else {
                        onSendComboTap(0, HidKeyCodes.KEY_BACKSPACE)
                    }
                },
                label = { Text("Bksp") },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.Backspace, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(0, HidKeyCodes.KEY_ENTER) },
                label = { Text("Enter") },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.KeyboardReturn, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(0, HidKeyCodes.KEY_TAB) },
                label = { Text("Tab") },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(0, HidKeyCodes.KEY_ESC) },
                label = { Text("Esc") },
            )
            AssistChip(
                onClick = { bump(); onSendComboTap(0, HidKeyCodes.KEY_DELETE) },
                label = { Text("Del") },
            )
        }

        // Vertical Text Mirroring Box driven by the device's default Android IME keyboard
        OutlinedTextField(
            value = fieldValue,
            onValueChange = { updated ->
                val prevText = fieldValue.text
                fieldValue = updated
                if (liveForward && updated.text != prevText) {
                    onSyncText(updated.text)
                }
            },
            label = {
                Text(
                    if (liveForward) {
                        "Type with your phone keyboard (live to S3)"
                    } else {
                        "Draft text before sending"
                    },
                )
            },
            placeholder = { Text("Tap here to type fast using Gboard, swipe, or voice...") },
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 96.dp)
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { keyEvent ->
                    if (!liveForward || keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (keyEvent.key) {
                        Key.Backspace -> {
                            if (fieldValue.text.isEmpty()) {
                                onSendComboTap(0, HidKeyCodes.KEY_BACKSPACE)
                                true
                            } else {
                                false
                            }
                        }
                        Key.Escape -> {
                            onSendComboTap(0, HidKeyCodes.KEY_ESC)
                            true
                        }
                        Key.Tab -> {
                            onSendComboTap(0, HidKeyCodes.KEY_TAB)
                            true
                        }
                        Key.DirectionUp -> {
                            onSendComboTap(0, HidKeyCodes.KEY_UP)
                            true
                        }
                        Key.DirectionDown -> {
                            onSendComboTap(0, HidKeyCodes.KEY_DOWN)
                            true
                        }
                        Key.DirectionLeft -> {
                            onSendComboTap(0, HidKeyCodes.KEY_LEFT)
                            true
                        }
                        Key.DirectionRight -> {
                            onSendComboTap(0, HidKeyCodes.KEY_RIGHT)
                            true
                        }
                        else -> false
                    }
                },
        )

        // Footer Controls: Status info, Clear local buffer, Show IME, or Send draft burst
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        fieldValue = TextFieldValue("")
                        onResetTextSync("", 0)
                    },
                    enabled = fieldValue.text.isNotEmpty(),
                ) {
                    Icon(Icons.Filled.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear Box")
                }

                Spacer(Modifier.weight(1f))

                FilledTonalButton(
                    onClick = {
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    },
                ) {
                    Text("Keyboard")
                }

                if (!liveForward || fieldValue.text.isNotEmpty()) {
                    Button(
                        onClick = {
                            if (fieldValue.text.isNotEmpty()) {
                                bump()
                                onSendTextBurst(fieldValue.text)
                                if (!liveForward) {
                                    fieldValue = TextFieldValue("")
                                    onResetTextSync("", 0)
                                } else {
                                    onResetTextSync(fieldValue.text, fieldValue.text.length)
                                }
                            }
                        },
                        enabled = fieldValue.text.isNotEmpty(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (liveForward) "Resend" else "Send All")
                    }
                }
            }
        }
    }
}
