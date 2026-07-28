package com.tungnk123.dynamicwallpaper.sensor

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager

/**
 * A single accelerometer registration that feeds two consumers:
 *  - [onParallax]: the low-passed tilt (x, y) each sample, for the parallax pan.
 *  - [onSwitch]: a discrete LEFT/RIGHT when the user tilts past the threshold (via
 *    [TiltGesture] hysteresis), for changing the image.
 *
 * So a gentle tilt nudges the image (parallax) while a decisive tilt swaps it — one
 * sensor, no double registration. [configure] tunes the switch threshold, smoothing and
 * sampling rate from user settings at runtime.
 */
class TiltDetector(
    private val sensorManager: SensorManager,
    private val onParallax: (tiltX: Float, tiltY: Float) -> Unit,
    private val onSwitch: (TiltDirection) -> Unit,
) : SensorEventListener {

    private val accelerometer: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    private val gesture = TiltGesture()

    private var lowPassAlpha = 0.2f
    private var sensorDelayUs = SensorManager.SENSOR_DELAY_GAME
    private var registered = false

    private var filteredX = 0f
    private var filteredY = 0f
    private var hasSample = false

    /**
     * @param enterThresholdG g-force to trigger an image switch.
     * @param dampingAlpha low-pass factor (lower = smoother parallax).
     * @param delayUs accelerometer sampling period in microseconds.
     */
    fun configure(enterThresholdG: Float, dampingAlpha: Float, delayUs: Int) {
        gesture.setEnterThreshold(enterThresholdG)
        lowPassAlpha = dampingAlpha.coerceIn(0.02f, 1f)
        if (delayUs != sensorDelayUs) {
            sensorDelayUs = delayUs
            if (registered) {
                sensorManager.unregisterListener(this)
                registerNow()
            }
        }
    }

    fun start() {
        if (registered) return
        registerNow()
    }

    fun stop() {
        registered = false
        sensorManager.unregisterListener(this)
    }

    private fun registerNow() {
        accelerometer?.let {
            sensorManager.registerListener(this, it, sensorDelayUs)
            registered = true
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val rawX = event.values[0]
        val rawY = event.values[1]

        if (hasSample) {
            filteredX += lowPassAlpha * (rawX - filteredX)
            filteredY += lowPassAlpha * (rawY - filteredY)
        } else {
            filteredX = rawX
            filteredY = rawY
            hasSample = true
        }
        // doodle convention: invert Y so tilting the top away pans downward.
        onParallax(filteredX, -filteredY)

        val direction = gesture.update(rawX)
        if (direction != TiltDirection.NONE) {
            onSwitch(direction)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
