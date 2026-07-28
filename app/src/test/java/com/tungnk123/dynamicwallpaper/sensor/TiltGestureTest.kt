package com.tungnk123.dynamicwallpaper.sensor

import org.junit.Assert.assertEquals
import org.junit.Test

class TiltGestureTest {

    @Test
    fun uprightPhoneReportsNoTilt() {
        val gesture = TiltGesture()
        assertEquals(TiltDirection.NONE, gesture.update(0f))
        assertEquals(TiltDirection.NONE, gesture.update(1.5f))
    }

    @Test
    fun tiltRightFiresRightOnce() {
        val gesture = TiltGesture(enterThreshold = 4f, exitThreshold = 2f)
        assertEquals(TiltDirection.RIGHT, gesture.update(5f))
        // Still held over — must not fire again until re-armed.
        assertEquals(TiltDirection.NONE, gesture.update(6f))
        assertEquals(TiltDirection.NONE, gesture.update(5f))
    }

    @Test
    fun mustReturnToCentreBeforeNextTilt() {
        val gesture = TiltGesture(enterThreshold = 4f, exitThreshold = 2f)
        assertEquals(TiltDirection.RIGHT, gesture.update(5f))
        // Return near upright to re-arm.
        assertEquals(TiltDirection.NONE, gesture.update(1f))
        // Now a fresh tilt right fires again.
        assertEquals(TiltDirection.RIGHT, gesture.update(5f))
    }

    @Test
    fun tiltLeftFiresLeft() {
        val gesture = TiltGesture(enterThreshold = 4f, exitThreshold = 2f)
        assertEquals(TiltDirection.LEFT, gesture.update(-5f))
        assertEquals(TiltDirection.NONE, gesture.update(0f))
        assertEquals(TiltDirection.LEFT, gesture.update(-4.5f))
    }

    @Test
    fun mildTiltBelowThresholdDoesNotFire() {
        val gesture = TiltGesture(enterThreshold = 4f, exitThreshold = 2f)
        assertEquals(TiltDirection.NONE, gesture.update(3.9f))
        assertEquals(TiltDirection.NONE, gesture.update(-3.9f))
    }
}
