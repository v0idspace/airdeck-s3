package com.antigravity.hidbridge.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HidProtocolTest {

    @Test
    fun encodeMouseMove_packsSignedBytesAndMask() {
        val pkt = HidProtocol.encodeMouseMove(
            dx = -12,
            dy = 45,
            wheel = -3,
            pan = 4,
            buttonsMask = HidProtocol.MOUSE_LEFT or HidProtocol.MOUSE_RIGHT,
        )
        assertArrayEquals(
            byteArrayOf(0x01, (-12).toByte(), 45, (-3).toByte(), 4, 0x03),
            pkt,
        )
    }

    @Test
    fun encodeKeyboardRaw_packsModifiersAndSixKeys() {
        val pkt = HidProtocol.encodeKeyboardRaw(
            modifiers = HidKeyCodes.MOD_LCTRL or HidKeyCodes.MOD_LSHIFT,
            keys = intArrayOf(HidKeyCodes.KEY_C, HidKeyCodes.KEY_V),
        )
        assertArrayEquals(
            byteArrayOf(0x03, 0x03, HidKeyCodes.KEY_C.toByte(), HidKeyCodes.KEY_V.toByte(), 0, 0, 0, 0),
            pkt,
        )
    }

    @Test
    fun encodeGamepadState_packsLittleEndianButtons() {
        val buttons = HidKeyCodes.GP_A or HidKeyCodes.GP_START or HidKeyCodes.GP_R3
        val pkt = HidProtocol.encodeGamepadState(
            lx = -127,
            ly = 127,
            rx = 10,
            ry = -10,
            lt = -128,
            rt = 127,
            hat = HidKeyCodes.HAT_UP_RIGHT,
            buttons = buttons,
        )
        assertEquals(12, pkt.size)
        assertEquals(HidProtocol.OP_GAMEPAD_STATE, pkt[0])
        assertEquals((-127).toByte(), pkt[1])
        assertEquals(127.toByte(), pkt[2])
        assertEquals(HidKeyCodes.HAT_UP_RIGHT.toByte(), pkt[7])
        val decodedButtons =
            (pkt[8].toInt() and 0xFF) or
                ((pkt[9].toInt() and 0xFF) shl 8) or
                ((pkt[10].toInt() and 0xFF) shl 16) or
                ((pkt[11].toInt() and 0xFF) shl 24)
        assertEquals(buttons, decodedButtons)
    }

    @Test
    fun encodeConsumerControl_encodesUsageLittleEndian() {
        val pkt = HidProtocol.encodeConsumerControl(HidKeyCodes.CONSUMER_HOME, HidProtocol.CONSUMER_TAP)
        assertArrayEquals(byteArrayOf(0x07, 0x23, 0x02, 0x00), pkt)
    }

    @Test
    fun encodeTextBurstChunks_splitsLongPayloadAndClampsDelay() {
        val longText = "A".repeat(400)
        val chunks = HidProtocol.encodeTextBurstChunks(delayMs = 1, text = longText)
        assertEquals(3, chunks.size)
        assertEquals(2 + HidProtocol.MAX_TEXT_CHUNK_BYTES, chunks[0].size)
        assertEquals(2, chunks[0][1].toInt()) // clamped min 2ms
        assertTrue(chunks.sumOf { it.size - 2 } == 400)
    }

    @Test
    fun decodeHostStatus_parsesFlagsAndProfilesCorrectly() {
        val legacy = HidProtocol.decodeHostStatus(
            byteArrayOf(HidProtocol.OP_HOST_STATUS, 1, 0, 0x07, 1),
        )
        assertNotNull(legacy)
        assertTrue(legacy!!.usbMounted)
        assertTrue(!legacy.usbSuspended)
        assertTrue(legacy.numLock)
        assertTrue(legacy.capsLock)
        assertTrue(legacy.scrollLock)
        assertTrue(legacy.linkEncrypted)
        assertEquals(HidProtocol.ControllerProfile.GENERIC, legacy.usbProfile)
        assertTrue(!legacy.supportsProfileSwitching)

        val xboxStatus = HidProtocol.decodeHostStatus(
            byteArrayOf(HidProtocol.OP_HOST_STATUS, 1, 0, 0x02, 1, HidProtocol.ControllerProfile.XBOX_360.wireCode),
        )
        assertNotNull(xboxStatus)
        assertEquals(HidProtocol.ControllerProfile.XBOX_360, xboxStatus!!.usbProfile)
        assertTrue(xboxStatus.supportsProfileSwitching)

        val profilePkt = HidProtocol.encodeControllerProfile(HidProtocol.ControllerProfile.DUALSHOCK_4)
        assertArrayEquals(byteArrayOf(0x0A, 0x02), profilePkt)

        assertNull(HidProtocol.decodeHostStatus(byteArrayOf(0x01, 1, 0, 0, 1)))
    }

    @Test
    fun computeIncrementalTextDiff_handlesAppendBackspaceAndAutocorrect() {
        val appended = HidProtocol.computeIncrementalTextDiff("hel", "hello")
        assertEquals(0, appended.backspaces)
        assertEquals("lo", appended.textToType)

        val deleted = HidProtocol.computeIncrementalTextDiff("hello", "he")
        assertEquals(3, deleted.backspaces)
        assertEquals("", deleted.textToType)

        val replaced = HidProtocol.computeIncrementalTextDiff("teh", "the ")
        assertEquals(2, replaced.backspaces)
        assertEquals("he ", replaced.textToType)
    }

    @Test
    fun coalesceFastMousePacket_sumsDeltasAndClampsCleanly() {
        val first = HidProtocol.encodeMouseMove(dx = 40, dy = -30, wheel = 1, pan = 0, buttonsMask = HidProtocol.MOUSE_LEFT)
        val second = HidProtocol.encodeMouseMove(dx = 95, dy = -10, wheel = 2, pan = -1, buttonsMask = HidProtocol.MOUSE_BACKWARD)
        val merged = HidProtocol.coalesceFastMousePacket(first, second)
        assertArrayEquals(
            byteArrayOf(0x01, 127, (-40).toByte(), 3, (-1).toByte(), HidProtocol.MOUSE_BACKWARD.toByte()),
            merged,
        )
    }

    @Test
    fun encodeMouseButtons_mapsGamingSideButtonsCorrectly() {
        val sideMask = HidProtocol.MOUSE_BACKWARD or HidProtocol.MOUSE_FORWARD
        assertArrayEquals(byteArrayOf(0x02, 0x18), HidProtocol.encodeMouseButtons(sideMask))
    }

    @Test
    fun encodeKeyTapRepeat_andCapabilityFlag_roundTripCleanly() {
        val pkt = HidProtocol.encodeKeyTapRepeat(
            modifiers = HidKeyCodes.MOD_NONE,
            hidKey = HidKeyCodes.KEY_LEFT,
            holdMs = 5,
            count = 300,
        )
        assertArrayEquals(
            byteArrayOf(0x0B, 0x00, HidKeyCodes.KEY_LEFT.toByte(), 0x05, 0x2C, 0x01),
            pkt,
        )

        val capable = HidProtocol.decodeHostStatus(
            byteArrayOf(HidProtocol.OP_HOST_STATUS, 1, 0, 0x00, 1, 0x00, 0x01),
        )
        assertNotNull(capable)
        assertTrue(capable!!.supportsTapRepeat)
    }

    @Test
    fun computeCursorAwareDiff_handlesMiddleLineEditsWithoutWipingTrailingText() {
        var state = HidProtocol.PhoneTextBufferState(syncedText = "hello wrold today", pcCursor = 17)

        // Gboard replaces "ro" inside "wrold" -> "or" without touching "ld today"
        val step1 = HidProtocol.computeCursorAwareDiff(state, "hello world today")
        assertEquals(-8, step1.cursorMoves)
        assertEquals(2, step1.backspaces)
        assertEquals("or", step1.textToType)
        state = step1.nextState
        assertEquals(9, state.pcCursor)

        // Continue typing right at the same middle position ("wor|ld today" -> "worx|ld today"): zero arrows!
        val step2 = HidProtocol.computeCursorAwareDiff(state, "hello worxld today")
        assertEquals(0, step2.cursorMoves)
        assertEquals(0, step2.backspaces)
        assertEquals("x", step2.textToType)
        state = step2.nextState
        assertEquals(10, state.pcCursor)

        // Move forward to end word and backspace 'y' ("today" -> "toda")
        val step3 = HidProtocol.computeCursorAwareDiff(state, "hello worxld toda")
        assertEquals(8, step3.cursorMoves)
        assertEquals(1, step3.backspaces)
        assertEquals("", step3.textToType)
        assertEquals(17, step3.nextState.pcCursor)

        // Unmapped emoji does not generate bogus host arrow steps
        val emojiState = HidProtocol.PhoneTextBufferState(syncedText = "hi 😀 end", pcCursor = 9)
        val stepEmoji = HidProtocol.computeCursorAwareDiff(emojiState, "hi! 😀 end")
        // 'hi' -> 'hi!' inserts '!' before " 😀 end" (6 chars, emoji counts 0 host steps, leaving space + end = 5)
        assertEquals(-5, stepEmoji.cursorMoves)
        assertEquals(0, stepEmoji.backspaces)
        assertEquals("!", stepEmoji.textToType)
    }
}
