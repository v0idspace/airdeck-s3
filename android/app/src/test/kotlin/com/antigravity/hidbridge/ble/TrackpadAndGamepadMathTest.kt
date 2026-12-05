package com.antigravity.hidbridge.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackpadAndGamepadMathTest {

    @Test
    fun trackpadAccumulator_preservesSubPixelRemainder() {
        val acc = TrackpadDeltaAccumulator()
        val first = acc.accumulateMove(1f, 0f, sensitivity = 1.0f, accelerate = false)
        val second = acc.accumulateMove(1f, 0f, sensitivity = 1.0f, accelerate = false)
        assertEquals(0, first.x)
        assertEquals(1, second.x)
    }

    @Test
    fun trackpadScroll_handlesVerticalAndHorizontalPan() {
        val acc = TrackpadDeltaAccumulator()
        val out = acc.accumulateScroll(dxPx = 30f, dyPx = -30f, scrollSpeed = 1.0f, naturalScroll = false)
        assertTrue(out.y > 0) // dragging up scrolls up in non-natural mode
        assertTrue(out.x > 0) // dragging right pans right
    }

    @Test
    fun gamepadStick_appliesDeadzoneAndClamps() {
        val center = GamepadMath.mapStick(0.05f, -0.05f)
        assertEquals(0, center.x)
        assertEquals(0, center.y)

        val full = GamepadMath.mapStick(1.2f, 0f)
        assertEquals(127, full.x)
        assertEquals(0, full.y)
    }

    @Test
    fun gamepadHat_mapsEightDirections() {
        assertEquals(HidKeyCodes.HAT_UP, GamepadMath.directionToHat(up = true, down = false, left = false, right = false))
        assertEquals(HidKeyCodes.HAT_UP_RIGHT, GamepadMath.directionToHat(up = true, down = false, left = false, right = true))
        assertEquals(HidKeyCodes.HAT_CENTER, GamepadMath.directionToHat(up = true, down = true, left = false, right = false))
    }

    @Test
    fun airMouse_ignoresMicroTremorBelowDeadzone() {
        val acc = AirMouseDeltaAccumulator()
        val jitter = acc.accumulateGyroDelta(
            omegaX = 0.01f,
            omegaY = -0.01f,
            omegaZ = 0.01f,
            gravX = 0f,
            gravY = 0f,
            gravZ = 9.81f,
            dtSec = 0.02f,
            sensitivity = 1.5f,
        )
        assertEquals(0, jitter.x)
        assertEquals(0, jitter.y)
    }

    @Test
    fun airMouse_mapsFlatAndUprightYawAndPitchDirections() {
        val flatAcc = AirMouseDeltaAccumulator()
        // Turning clockwise around +Z world-up (negative omegaZ) should move cursor RIGHT (+dx)
        val turnRightFlat = flatAcc.accumulateGyroDelta(
            omegaX = 0f,
            omegaY = 0f,
            omegaZ = -0.8f,
            gravX = 0f,
            gravY = 0f,
            gravZ = 9.81f,
            dtSec = 0.02f,
            sensitivity = 1.4f,
        )
        assertTrue(turnRightFlat.x > 0)
        assertEquals(0, turnRightFlat.y)

        val uprightAcc = AirMouseDeltaAccumulator()
        // Phone upright (+Y up): clockwise from top is negative omegaY -> still moves cursor RIGHT (+dx)
        val turnRightUpright = uprightAcc.accumulateGyroDelta(
            omegaX = 0f,
            omegaY = -0.8f,
            omegaZ = 0f,
            gravX = 0f,
            gravY = 9.81f,
            gravZ = 0f,
            dtSec = 0.02f,
            sensitivity = 1.4f,
        )
        assertTrue(turnRightUpright.x > 0)

        // Tilting top nose UP (+omegaX) moves cursor UP (-dy)
        val tiltUp = uprightAcc.accumulateGyroDelta(
            omegaX = 0.8f,
            omegaY = 0f,
            omegaZ = 0f,
            gravX = 0f,
            gravY = 9.81f,
            gravZ = 0f,
            dtSec = 0.02f,
            sensitivity = 1.4f,
        )
        assertTrue(tiltUp.y < 0)
    }
}
