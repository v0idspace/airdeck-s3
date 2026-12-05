package com.antigravity.hidbridge.ble

import kotlin.math.hypot
import kotlin.math.roundToInt

object GamepadMath {
    private const val DEFAULT_DEADZONE = 0.12f

    data class StickAxes(
        val x: Int,
        val y: Int,
    )

    fun mapStick(
        normX: Float,
        normY: Float,
        deadzone: Float = DEFAULT_DEADZONE,
    ): StickAxes {
        val mag = hypot(normX, normY)
        if (mag <= deadzone) return StickAxes(0, 0)

        val clampedMag = mag.coerceAtMost(1f)
        val rescaled = ((clampedMag - deadzone) / (1f - deadzone)).coerceIn(0f, 1f)
        val scale = rescaled / mag
        return StickAxes(
            x = (normX * scale * 127f).roundToInt().coerceIn(-127, 127),
            y = (normY * scale * 127f).roundToInt().coerceIn(-127, 127),
        )
    }

    fun directionToHat(up: Boolean, down: Boolean, left: Boolean, right: Boolean): Int {
        val v = (if (up) -1 else 0) + (if (down) 1 else 0)
        val h = (if (right) 1 else 0) + (if (left) -1 else 0)
        return when {
            v == -1 && h == 0 -> HidKeyCodes.HAT_UP
            v == -1 && h == 1 -> HidKeyCodes.HAT_UP_RIGHT
            v == 0 && h == 1 -> HidKeyCodes.HAT_RIGHT
            v == 1 && h == 1 -> HidKeyCodes.HAT_DOWN_RIGHT
            v == 1 && h == 0 -> HidKeyCodes.HAT_DOWN
            v == 1 && h == -1 -> HidKeyCodes.HAT_DOWN_LEFT
            v == 0 && h == -1 -> HidKeyCodes.HAT_LEFT
            v == -1 && h == -1 -> HidKeyCodes.HAT_UP_LEFT
            else -> HidKeyCodes.HAT_CENTER
        }
    }

    fun mapGyroRollToAxis(rollRadians: Float, maxAngleRad: Float = 0.65f): Int {
        val norm = (rollRadians / maxAngleRad).coerceIn(-1f, 1f)
        return if (kotlin.math.abs(norm) < 0.06f) 0 else (norm * 127f).roundToInt().coerceIn(-127, 127)
    }
}
