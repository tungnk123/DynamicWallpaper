package com.tungnk123.dynamicwallpaper.time

import android.os.Handler
import android.os.Looper

/**
 * Fires [onBoundary] each time the clock crosses into a new [TimeOfDay] bucket.
 *
 * Instead of polling, it schedules a single delayed callback to the exact next
 * boundary, then reschedules itself. The caller starts it only while the wallpaper
 * is visible and stops it when hidden, so nothing runs in the background.
 */
class TimeScheduler(
    private val onBoundary: () -> Unit,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var running = false

    private val tick = Runnable {
        onBoundary()
        scheduleNext()
    }

    fun start() {
        if (running) return
        running = true
        scheduleNext()
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
    }

    private fun scheduleNext() {
        if (!running) return
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TimeOfDay.millisUntilNextBoundary())
    }
}
