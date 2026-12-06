package com.antigravity.hidbridge.ble

import androidx.compose.runtime.Immutable
import java.util.UUID

object HidProtocol {
    val SERVICE_UUID: UUID = UUID.fromString("a7e40001-3b72-4a9c-b81d-9c54e8120000")
    val CHAR_FAST_INPUT_UUID: UUID = UUID.fromString("a7e40002-3b72-4a9c-b81d-9c54e8120000")
    val CHAR_RELIABLE_CMD_UUID: UUID = UUID.fromString("a7e40003-3b72-4a9c-b81d-9c54e8120000")
    val CHAR_HOST_STATUS_UUID: UUID = UUID.fromString("a7e40004-3b72-4a9c-b81d-9c54e8120000")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val OP_MOUSE_MOVE: Byte = 0x01
    const val OP_MOUSE_BUTTONS: Byte = 0x02
    const val OP_KB_RAW_REPORT: Byte = 0x03
    const val OP_KB_TAP: Byte = 0x04
    const val OP_TEXT_BURST: Byte = 0x05
    const val OP_GAMEPAD_STATE: Byte = 0x06
    const val OP_CONSUMER_CTL: Byte = 0x07
    const val OP_PANIC_RELEASE: Byte = 0x08
    const val OP_CONFIG: Byte = 0x09
    const val OP_SET_CONTROLLER_PROFILE: Byte = 0x0A
    const val OP_KB_TAP_REPEAT: Byte = 0x0B
    const val OP_HOST_STATUS: Byte = 0x80.toByte()

    const val HOST_CAP_KB_REPEAT_TAP: Int = 0x01

    enum class ControllerProfile(
        val wireCode: Byte,
        val shortLabel: String,
        val displayLabel: String,
        val usbSummary: String,
    ) {
        GENERIC(
            wireCode = 0,
            shortLabel = "Generic",
            displayLabel = "Generic HID Gamepad",
            usbSummary = "USB 303A:1001 • Universal HID Controller",
        ),
        XBOX_360(
            wireCode = 1,
            shortLabel = "Xbox 360",
            displayLabel = "Xbox 360 (XInput)",
            usbSummary = "USB 045E:02A9 • XInput + Android xpad",
        ),
        DUALSHOCK_4(
            wireCode = 2,
            shortLabel = "PlayStation",
            displayLabel = "PlayStation (DualShock 4)",
            usbSummary = "USB 054C:09CC • Sony DualShock 4 v2",
        );

        companion object {
            fun fromWireCode(code: Int): ControllerProfile =
                entries.firstOrNull { (it.wireCode.toInt() and 0xFF) == code } ?: GENERIC
        }
    }

    const val CONSUMER_TAP: Byte = 0
    const val CONSUMER_PRESS: Byte = 1
    const val CONSUMER_RELEASE: Byte = 2

    const val MOUSE_LEFT: Int = 0x01
    const val MOUSE_RIGHT: Int = 0x02
    const val MOUSE_MIDDLE: Int = 0x04
    const val MOUSE_BACKWARD: Int = 0x08
    const val MOUSE_FORWARD: Int = 0x10

    const val MAX_TEXT_CHUNK_BYTES = 180

    @Immutable
    data class HostStatus(
        val usbMounted: Boolean = false,
        val usbSuspended: Boolean = false,
        val capsLock: Boolean = false,
        val numLock: Boolean = false,
        val scrollLock: Boolean = false,
        val linkEncrypted: Boolean = false,
        val usbProfile: ControllerProfile = ControllerProfile.GENERIC,
        val receivedFromDongle: Boolean = false,
        val supportsProfileSwitching: Boolean = false,
        val supportsTapRepeat: Boolean = false,
    )

    data class IncrementalTextDiff(
        val backspaces: Int,
        val textToType: String,
    )

    data class PhoneTextBufferState(
        val syncedText: String = "",
        val pcCursor: Int = 0,
    )

    data class CursorTextDiff(
        val cursorMoves: Int,
        val backspaces: Int,
        val textToType: String,
        val nextState: PhoneTextBufferState,
    )

    fun computeIncrementalTextDiff(previousText: String, newText: String): IncrementalTextDiff {
        if (previousText == newText) return IncrementalTextDiff(0, "")
        val limit = minOf(previousText.length, newText.length)
        var lcp = 0
        while (lcp < limit && previousText[lcp] == newText[lcp]) {
            lcp++
        }
        val backspaces = (previousText.length - lcp).coerceAtLeast(0)
        val insertion = if (lcp < newText.length) newText.substring(lcp) else ""
        return IncrementalTextDiff(backspaces = backspaces, textToType = insertion)
    }

    /**
     * Counts the number of visible/navigable characters emitted on the USB host for [slice],
     * mirroring firmware `mapUtf8CharToAscii` so cursor steps match host positions cleanly.
     */
    fun countHostCursorSteps(slice: CharSequence): Int {
        var steps = 0
        var i = 0
        while (i < slice.length) {
            val ch = slice[i]
            if (Character.isHighSurrogate(ch) && i + 1 < slice.length && Character.isLowSurrogate(slice[i + 1])) {
                i += 2
                continue
            }
            when {
                ch == '\r' -> Unit
                ch == '\n' || ch in ' '..'~' -> steps++
                ch == '\u2018' || ch == '\u2019' || ch == '\u201C' || ch == '\u201D' ||
                    ch == '\u2013' || ch == '\u2014' || ch == '\u00A0' -> steps++
            }
            i++
        }
        return steps
    }

    /**
     * Computes surgical mid-line cursor movement + minimal backspaces + insertion so editing
     * in the middle of a line does not erase and re-type the entire trailing suffix.
     */
    fun computeCursorAwareDiff(state: PhoneTextBufferState, newText: String): CursorTextDiff {
        val oldText = state.syncedText
        val safeCursor = state.pcCursor.coerceIn(0, oldText.length)
        if (oldText == newText) {
            return CursorTextDiff(
                cursorMoves = 0,
                backspaces = 0,
                textToType = "",
                nextState = state.copy(pcCursor = safeCursor),
            )
        }

        val maxCommon = minOf(oldText.length, newText.length)
        var lcp = 0
        while (lcp < maxCommon && oldText[lcp] == newText[lcp]) {
            lcp++
        }
        if (lcp > 0 && lcp < oldText.length && Character.isLowSurrogate(oldText[lcp])) {
            lcp--
        }

        val maxSuffix = minOf(oldText.length - lcp, newText.length - lcp)
        var lcs = 0
        while (lcs < maxSuffix &&
            oldText[oldText.length - 1 - lcs] == newText[newText.length - 1 - lcs]
        ) {
            lcs++
        }
        if (lcs > 0 && lcs < oldText.length && Character.isHighSurrogate(oldText[oldText.length - lcs])) {
            lcs--
        }

        val oldEditEnd = oldText.length - lcs
        val newEditEnd = newText.length - lcs
        val deletedSlice = oldText.substring(lcp, oldEditEnd)
        val insertedSlice = newText.substring(lcp, newEditEnd)

        val spanStart = minOf(safeCursor, oldEditEnd)
        val spanEnd = maxOf(safeCursor, oldEditEnd)
        val moveSteps = countHostCursorSteps(oldText.substring(spanStart, spanEnd))
        val cursorMoves = if (oldEditEnd < safeCursor) -moveSteps else moveSteps
        val backspaces = countHostCursorSteps(deletedSlice)

        return CursorTextDiff(
            cursorMoves = cursorMoves,
            backspaces = backspaces,
            textToType = insertedSlice,
            nextState = PhoneTextBufferState(syncedText = newText, pcCursor = newEditEnd),
        )
    }

    fun encodeMouseMove(
        dx: Int,
        dy: Int,
        wheel: Int = 0,
        pan: Int = 0,
        buttonsMask: Int = 0,
    ): ByteArray = byteArrayOf(
        OP_MOUSE_MOVE,
        dx.coerceIn(-127, 127).toByte(),
        dy.coerceIn(-127, 127).toByte(),
        wheel.coerceIn(-127, 127).toByte(),
        pan.coerceIn(-127, 127).toByte(),
        (buttonsMask and 0x1F).toByte(),
    )

    fun encodeMouseButtons(buttonsMask: Int): ByteArray = byteArrayOf(
        OP_MOUSE_BUTTONS,
        (buttonsMask and 0x1F).toByte(),
    )

    /**
     * Merges consecutive queued [OP_MOUSE_MOVE] packets instead of discarding intermediate
     * gyro/trackpad deltas while a GATT write is in flight.
     */
    fun coalesceFastMousePacket(existing: ByteArray?, incoming: ByteArray): ByteArray {
        if (existing != null &&
            existing.size == 6 &&
            incoming.size == 6 &&
            existing[0] == OP_MOUSE_MOVE &&
            incoming[0] == OP_MOUSE_MOVE
        ) {
            return byteArrayOf(
                OP_MOUSE_MOVE,
                (existing[1].toInt() + incoming[1].toInt()).coerceIn(-127, 127).toByte(),
                (existing[2].toInt() + incoming[2].toInt()).coerceIn(-127, 127).toByte(),
                (existing[3].toInt() + incoming[3].toInt()).coerceIn(-127, 127).toByte(),
                (existing[4].toInt() + incoming[4].toInt()).coerceIn(-127, 127).toByte(),
                incoming[5],
            )
        }
        return incoming
    }

    fun encodeKeyboardRaw(modifiers: Int, keys: IntArray): ByteArray {
        val out = ByteArray(8)
        out[0] = OP_KB_RAW_REPORT
        out[1] = (modifiers and 0xFF).toByte()
        val count = minOf(keys.size, 6)
        for (i in 0 until count) {
            out[2 + i] = (keys[i] and 0xFF).toByte()
        }
        return out
    }

    fun encodeKeyTap(modifiers: Int, hidKey: Int, holdMs: Int = 18): ByteArray = byteArrayOf(
        OP_KB_TAP,
        (modifiers and 0xFF).toByte(),
        (hidKey and 0xFF).toByte(),
        holdMs.coerceIn(4, 80).toByte(),
    )

    fun encodeKeyTapRepeat(
        modifiers: Int,
        hidKey: Int,
        holdMs: Int = 5,
        count: Int = 1,
    ): ByteArray {
        val clamped = count.coerceIn(1, 0xFFFF)
        return byteArrayOf(
            OP_KB_TAP_REPEAT,
            (modifiers and 0xFF).toByte(),
            (hidKey and 0xFF).toByte(),
            holdMs.coerceIn(4, 80).toByte(),
            (clamped and 0xFF).toByte(),
            ((clamped ushr 8) and 0xFF).toByte(),
        )
    }

    fun encodeTextBurstChunks(delayMs: Int, text: String): List<ByteArray> {
        if (text.isEmpty()) return emptyList()
        val utf8 = text.toByteArray(Charsets.UTF_8)
        val clampedDelay = delayMs.coerceIn(2, 50).toByte()
        val chunks = mutableListOf<ByteArray>()
        var offset = 0
        while (offset < utf8.size) {
            val len = minOf(MAX_TEXT_CHUNK_BYTES, utf8.size - offset)
            val pkt = ByteArray(2 + len)
            pkt[0] = OP_TEXT_BURST
            pkt[1] = clampedDelay
            System.arraycopy(utf8, offset, pkt, 2, len)
            chunks += pkt
            offset += len
        }
        return chunks
    }

    fun encodeGamepadState(
        lx: Int,
        ly: Int,
        rx: Int,
        ry: Int,
        lt: Int,
        rt: Int,
        hat: Int,
        buttons: Int,
    ): ByteArray = byteArrayOf(
        OP_GAMEPAD_STATE,
        lx.coerceIn(-127, 127).toByte(),
        ly.coerceIn(-127, 127).toByte(),
        rx.coerceIn(-127, 127).toByte(),
        ry.coerceIn(-127, 127).toByte(),
        lt.coerceIn(-127, 127).toByte(),
        rt.coerceIn(-127, 127).toByte(),
        hat.coerceIn(0, 8).toByte(),
        (buttons and 0xFF).toByte(),
        ((buttons ushr 8) and 0xFF).toByte(),
        ((buttons ushr 16) and 0xFF).toByte(),
        ((buttons ushr 24) and 0xFF).toByte(),
    )

    fun encodeConsumerControl(usageId: Int, action: Byte = CONSUMER_TAP): ByteArray = byteArrayOf(
        OP_CONSUMER_CTL,
        (usageId and 0xFF).toByte(),
        ((usageId ushr 8) and 0xFF).toByte(),
        action,
    )

    fun encodePanicRelease(): ByteArray = byteArrayOf(OP_PANIC_RELEASE)

    fun encodeConfig(ledBrightness: Int): ByteArray = byteArrayOf(
        OP_CONFIG,
        ledBrightness.coerceIn(0, 255).toByte(),
        0,
    )

    fun encodeControllerProfile(profile: ControllerProfile): ByteArray = byteArrayOf(
        OP_SET_CONTROLLER_PROFILE,
        profile.wireCode,
    )

    fun decodeHostStatus(bytes: ByteArray): HostStatus? {
        if (bytes.size < 5 || bytes[0] != OP_HOST_STATUS) return null
        val leds = bytes[3].toInt() and 0xFF
        val hasProfile = bytes.size >= 6
        val profile = if (hasProfile) {
            ControllerProfile.fromWireCode(bytes[5].toInt() and 0xFF)
        } else {
            ControllerProfile.GENERIC
        }
        val caps = if (bytes.size >= 7) (bytes[6].toInt() and 0xFF) else 0
        return HostStatus(
            usbMounted = bytes[1].toInt() != 0,
            usbSuspended = bytes[2].toInt() != 0,
            numLock = (leds and 0x01) != 0,
            capsLock = (leds and 0x02) != 0,
            scrollLock = (leds and 0x04) != 0,
            linkEncrypted = bytes[4].toInt() != 0,
            usbProfile = profile,
            receivedFromDongle = true,
            supportsProfileSwitching = hasProfile,
            supportsTapRepeat = (caps and HOST_CAP_KB_REPEAT_TAP) != 0,
        )
    }
}
