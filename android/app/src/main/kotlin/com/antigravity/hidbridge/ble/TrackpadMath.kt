package com.antigravity.hidbridge.ble

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sign

data class IntDelta2D(
    val x: Int,
    val y: Int,
)

class TrackpadDeltaAccumulator {
    private var remX = 0f
    private var remY = 0f
    private var scrollRemV = 0f
    private var scrollRemH = 0f

    fun reset() {
        remX = 0f
        remY = 0f
        scrollRemV = 0f
        scrollRemH = 0f
    }

    fun accumulateMove(
        dxPx: Float,
        dyPx: Float,
        sensitivity: Float,
        accelerate: Boolean,
    ): IntDelta2D {
        val speed = hypot(dxPx, dyPx)
        val accelGain = if (accelerate) {
            1f + (speed / 24f).coerceIn(0f, 1.8f)
        } else {
            1f
        }
        val gain = sensitivity * accelGain * 0.55f
        val totalX = remX + dxPx * gain
        val totalY = remY + dyPx * gain
        val outX = totalX.toInt()
        val outY = totalY.toInt()
        remX = totalX - outX
        remY = totalY - outY
        return IntDelta2D(
            x = outX.coerceIn(-127, 127),
            y = outY.coerceIn(-127, 127),
        )
    }

    fun accumulateScroll(
        dxPx: Float,
        dyPx: Float,
        scrollSpeed: Float,
        naturalScroll: Boolean,
    ): IntDelta2D {
        // HID wheel: positive = scroll up, negative = scroll down.
        // HID pan (AC Pan): positive = scroll right, negative = scroll left.
        val stepPx = (26f / scrollSpeed.coerceIn(0.3f, 3.0f))
        val dirV = if (naturalScroll) 1f else -1f
        val dirH = if (naturalScroll) -1f else 1f

        scrollRemV += (dyPx * dirV) / stepPx
        scrollRemH += (dxPx * dirH) / stepPx

        val ticksV = if (abs(scrollRemV) >= 1f) scrollRemV.toInt() else 0
        val ticksH = if (abs(scrollRemH) >= 1f) scrollRemH.toInt() else 0

        scrollRemV -= ticksV
        scrollRemH -= ticksH

        return IntDelta2D(
            x = ticksH.coerceIn(-20, 20),
            y = ticksV.coerceIn(-20, 20),
        )
    }

    fun quantizeStep(delta: Float): Int =
        if (abs(delta) < 0.5f) 0 else (delta.roundToInt().takeIf { it != 0 } ?: delta.sign.toInt())
}
