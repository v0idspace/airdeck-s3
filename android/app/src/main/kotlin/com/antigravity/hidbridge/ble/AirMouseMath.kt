package com.antigravity.hidbridge.ble

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Converts calibrated gyroscope angular velocity (rad/s) and gravity vector (m/s^2)
 * into sub-pixel-accurate HID relative mouse deltas with orientation adaptation,
 * tremor deadzone, and non-linear flick acceleration.
 */
class AirMouseDeltaAccumulator {
    private var remX = 0f
    private var remY = 0f

    fun reset() {
        remX = 0f
        remY = 0f
    }

    fun accumulateGyroDelta(
        omegaX: Float,
        omegaY: Float,
        omegaZ: Float,
        gravX: Float,
        gravY: Float,
        gravZ: Float,
        dtSec: Float,
        sensitivity: Float,
        displayRotation: Int = 0,
    ): IntDelta2D {
        if (dtSec <= 0f) return IntDelta2D(0, 0)
        val clampedDt = dtSec.coerceIn(0.0005f, 0.05f)

        // Transform device-natural axes (X right, Y top, Z screen-out) into viewer axes.
        val vx: Float
        val vy: Float
        val gx: Float
        val gy: Float
        when (displayRotation) {
            1 -> { // Surface.ROTATION_90 (landscape counter-clockwise)
                vx = -omegaY
                vy = omegaX
                gx = -gravY
                gy = gravX
            }
            2 -> { // Surface.ROTATION_180
                vx = -omegaX
                vy = -omegaY
                gx = -gravX
                gy = -gravY
            }
            3 -> { // Surface.ROTATION_270 (landscape clockwise)
                vx = omegaY
                vy = -omegaX
                gx = gravY
                gy = -gravX
            }
            else -> { // Surface.ROTATION_0 (portrait)
                vx = omegaX
                vy = omegaY
                gx = gravX
                gy = gravY
            }
        }
        val vz = omegaZ
        val gz = gravZ

        val gMag = sqrt(gx * gx + gy * gy + gz * gz)
        val gNx: Float
        val gNy: Float
        val gNz: Float
        if (gMag > 0.5f) {
            gNx = gx / gMag
            gNy = gy / gMag
            gNz = gz / gMag
        } else {
            gNx = 0f
            gNy = 0f
            gNz = 1f
        }

        // World vertical yaw turn rate regardless of whether user holds phone flat or angled up.
        val yawRate = vx * gNx + vy * gNy + vz * gNz
        val pitchRate = vx
        val angSpeed = hypot(yawRate, pitchRate)

        if (angSpeed <= TREMOR_DEADZONE_RAD_S) {
            return IntDelta2D(0, 0)
        }

        val scale = (angSpeed - TREMOR_DEADZONE_RAD_S) / angSpeed
        val dYaw = -yawRate * scale * clampedDt
        val dPitch = -pitchRate * scale * clampedDt

        val pxPerRad = BASE_PX_PER_RAD * sensitivity.coerceIn(0.3f, 4.0f)
        val flickBoost = 1f + ((angSpeed - TREMOR_DEADZONE_RAD_S) / 1.15f).coerceIn(0f, 1.85f)

        val totalX = remX + dYaw * pxPerRad * flickBoost
        val totalY = remY + dPitch * pxPerRad * flickBoost
        val outX = totalX.toInt()
        val outY = totalY.toInt()
        remX = totalX - outX
        remY = totalY - outY

        return IntDelta2D(
            x = outX.coerceIn(-127, 127),
            y = outY.coerceIn(-127, 127),
        )
    }

    companion object {
        private const val TREMOR_DEADZONE_RAD_S = 0.016f
        private const val BASE_PX_PER_RAD = 1850f
    }
}
