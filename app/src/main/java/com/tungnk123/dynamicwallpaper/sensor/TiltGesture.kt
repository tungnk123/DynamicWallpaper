package com.tungnk123.dynamicwallpaper.sensor

import kotlin.math.abs

enum class TiltDirection { LEFT, RIGHT, NONE }

/**
 * Recognises a gentle left/right tilt of the phone from the accelerometer's X axis,
 * with hysteresis so one tilt fires exactly once. The device must return near upright
 * (|x| below [exitThreshold]) before the next tilt can register — so the user tilts
 * right, back to centre, right again, rather than having to shake.
 *
 * Pure and Android-free so it can be unit-tested with synthetic samples.
 *
 * X is the phone's horizontal axis in m/s²: at rest upright X ≈ 0, tilting one way
 * pushes it positive, the other negative. Which side maps to RIGHT vs LEFT depends on
 * the hold, so the caller decides what each direction does.
 */
class TiltGesture(
    private var enterThreshold: Float = 4.0f, // ≈ 24° of tilt to trigger
    private var exitThreshold: Float = 2.0f,  // must fall back under this to re-arm
) {
    private var armed = true

    /** Update how hard the user must tilt to switch; exit (re-arm) tracks at half. */
    fun setEnterThreshold(enter: Float) {
        enterThreshold = enter
        exitThreshold = enter * 0.5f
    }

    fun update(x: Float): TiltDirection {
        if (armed) {
            if (x >= enterThreshold) {
                armed = false
                return TiltDirection.RIGHT
            }
            if (x <= -enterThreshold) {
                armed = false
                return TiltDirection.LEFT
            }
        } else if (abs(x) < exitThreshold) {
            armed = true
        }
        return TiltDirection.NONE
    }
}
