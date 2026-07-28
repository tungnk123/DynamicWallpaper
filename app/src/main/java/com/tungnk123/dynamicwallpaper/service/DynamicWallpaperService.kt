package com.tungnk123.dynamicwallpaper.service

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.hardware.SensorManager
import android.os.PowerManager
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.Surface
import android.view.SurfaceHolder
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.content.ContextCompat
import com.tungnk123.dynamicwallpaper.data.WallpaperRepository
import com.tungnk123.dynamicwallpaper.data.WallpaperSettings
import com.tungnk123.dynamicwallpaper.render.BitmapLoader
import com.tungnk123.dynamicwallpaper.render.RenderParams
import com.tungnk123.dynamicwallpaper.render.WallpaperRenderer
import com.tungnk123.dynamicwallpaper.sensor.TiltDetector
import com.tungnk123.dynamicwallpaper.sensor.TiltDirection
import com.tungnk123.dynamicwallpaper.time.TimeScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

/**
 * Native live wallpaper. Draws user images to the surface with plain [Canvas] — no heavy
 * UI toolkit — so it stays light on battery and heat, and Play-policy clean.
 *
 * Motion (ported from doodle-android): parallax pans on home-screen swipe and gentle tilt;
 * zoom scales on launcher overview and eases in on unlock; a decisive tilt switches the
 * image. Every knob (intensities, tilt threshold/refresh/damping, zoom damping/duration,
 * size, power-save) comes from [WallpaperSettings]. No render loop — a frame is drawn only
 * on a real event, and continuous sources are throttled to the display refresh rate. The
 * sensor and the time scheduler run only while visible.
 */
class DynamicWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = WallpaperEngine()

    private inner class WallpaperEngine : Engine() {

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val loader = BitmapLoader()
        private val drawLock = Any()
        private val powerManager = getSystemService(POWER_SERVICE) as PowerManager

        private val repository = WallpaperRepository.getInstance(applicationContext)
        private val tiltDetector = TiltDetector(
            sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager,
            onParallax = { x, y ->
                tiltX = x
                tiltY = y
                // Dead-zone: only redraw when the tilt actually moved, so a still phone draws nothing.
                if (settings.tiltParallaxEnabled && !parallaxPowerGated() &&
                    abs(x - lastTiltDrawX) + abs(y - lastTiltDrawY) > TILT_EPSILON
                ) {
                    drawFrame(force = false)
                }
            },
            onSwitch = { direction ->
                // Time-debounce so a fast shake can't strobe through images (the flicker Tùng saw).
                val now = SystemClock.elapsedRealtime()
                if (settings.tiltToChangeEnabled && now - lastSwitchMs >= SWITCH_DEBOUNCE_MS) {
                    lastSwitchMs = now
                    if (direction == TiltDirection.RIGHT) repository.advance() else repository.rewind()
                }
            },
        )
        private val scheduler = TimeScheduler(onBoundary = { repository.onTimeBoundary() })

        private val unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!settings.zoomUnlockEnabled) return
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> zoomUnlock = 1f // zoomed in while locked
                    Intent.ACTION_USER_PRESENT -> animateUnlockZoom()
                }
            }
        }
        private var zoomAnimator: ValueAnimator? = null

        private var width = 0
        private var height = 0
        private var visible = false
        private var rotation = Surface.ROTATION_0
        private var frameIntervalMs = 16L
        private var lastFrameDraw = 0L

        private var settings = WallpaperSettings()
        private var sensorRegistered = false

        // Live motion state.
        private var swipeOffset = 0.5f
        private var tiltX = 0f
        private var tiltY = 0f
        private var lastTiltDrawX = 0f
        private var lastTiltDrawY = 0f
        private var lastSwitchMs = 0L
        private var zoomLauncher = 0f
        private var zoomUnlock = 0f

        private var currentFile: File? = null
        // Decoded bitmap cache: only re-decode when the image or surface size changes.
        private var renderBitmap: Bitmap? = null
        private var bitmapDirty = true

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            readDisplayMetrics()
            ContextCompat.registerReceiver(
                applicationContext,
                unlockReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_USER_PRESENT)
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )

            scope.launch {
                repository.settings.collect { s ->
                    settings = s
                    applySettings()
                    drawFrame(force = true)
                }
            }
            scope.launch {
                repository.currentImage.collect { file ->
                    currentFile = file
                    bitmapDirty = true
                    drawFrame(force = true)
                    prefetchNeighbors()
                }
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            if (visible) {
                repository.syncBucketToNow()
                drawFrame(force = true)
            }
            updateSensor()
            updateScheduler()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w
            height = h
            bitmapDirty = true
            readDisplayMetrics()
            drawFrame(force = true)
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float,
            xStep: Float, yStep: Float,
            xPixels: Int, yPixels: Int,
        ) {
            swipeOffset = xOffset
            if (settings.swipeEnabled && !parallaxPowerGated()) drawFrame(force = false)
        }

        override fun onZoomChanged(zoom: Float) {
            if (!settings.zoomLauncherEnabled || zoomPowerGated()) return
            zoomLauncher = WallpaperRenderer.lowPassZoom(zoom, zoomLauncher, settings.zoomDamping / 100f)
            drawFrame(force = false)
        }

        override fun onDestroy() {
            super.onDestroy()
            tiltDetector.stop()
            scheduler.stop()
            zoomAnimator?.cancel()
            runCatching { applicationContext.unregisterReceiver(unlockReceiver) }
            loader.clear()
            scope.cancel()
        }

        /** Push the latest settings into the sensor + scheduler. */
        private fun applySettings() {
            tiltDetector.configure(
                enterThresholdG = 1.5f + settings.tiltThreshold * 0.5f,
                dampingAlpha = 1f / settings.tiltDamping.coerceAtLeast(1),
                delayUs = settings.tiltRefreshRate,
            )
            updateSensor()
            updateScheduler()
        }

        private fun readDisplayMetrics() {
            val display = (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay
            rotation = display.rotation
            // Cap continuous (parallax/zoom) draws at 60fps — no need to blit at 120Hz, and
            // software-canvas scaling that fast is what makes it feel laggy.
            val fps = display.refreshRate.takeIf { it > 1f } ?: 60f
            frameIntervalMs = (1000f / fps.coerceAtMost(60f)).toLong().coerceAtLeast(16L)
        }

        private fun animateUnlockZoom() {
            if (zoomPowerGated()) return
            zoomAnimator?.cancel()
            zoomAnimator = ValueAnimator.ofFloat(zoomUnlock, 0f).apply {
                duration = settings.zoomDuration.toLong()
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener {
                    zoomUnlock = it.animatedValue as Float
                    drawFrame(force = false)
                }
                start()
            }
        }

        private fun updateSensor() {
            val shouldRun = visible && (settings.tiltToChangeEnabled || settings.tiltParallaxEnabled)
            if (shouldRun && !sensorRegistered) {
                tiltDetector.start()
                sensorRegistered = true
            } else if (!shouldRun && sensorRegistered) {
                tiltDetector.stop()
                sensorRegistered = false
            }
        }

        private fun updateScheduler() {
            if (visible && settings.timeBasedEnabled) scheduler.start() else scheduler.stop()
        }

        /** Warm the cache with the next/previous images so the following tilt draws instantly. */
        private fun prefetchNeighbors() {
            if (width <= 0 || height <= 0) return
            repository.neighborFiles().forEach { loader.load(it, width, height) }
        }

        private fun parallaxPowerGated() = settings.powerSaveParallax && powerManager.isPowerSaveMode
        private fun zoomPowerGated() = settings.powerSaveZoom && powerManager.isPowerSaveMode

        private fun zoomAmount(): Float {
            if (zoomPowerGated()) return 0f
            val launcher = if (settings.zoomLauncherEnabled) zoomLauncher else 0f
            val unlock = if (settings.zoomUnlockEnabled) zoomUnlock else 0f
            val combined = (launcher + unlock).coerceIn(0f, 1f)
            return combined * MAX_ZOOM * (settings.zoomIntensity / 5f)
        }

        private fun drawFrame(force: Boolean) = synchronized(drawLock) {
            if (!visible) return // never draw while the wallpaper is hidden
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastFrameDraw < frameIntervalMs) return
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                // Hardware canvas GPU-accelerates the scaled bitmap blit (parallax/zoom).
                canvas = holder.lockHardwareCanvas() ?: holder.lockCanvas() ?: return
                lastFrameDraw = now
                lastTiltDrawX = tiltX
                lastTiltDrawY = tiltY
                val w = if (width > 0) width else canvas.width
                val h = if (height > 0) height else canvas.height
                if (bitmapDirty) {
                    // Keep the previous good bitmap if a decode transiently fails, so switching
                    // never flashes the placeholder. Only clear when there is truly no image.
                    val file = currentFile
                    if (file == null) {
                        renderBitmap = null
                    } else {
                        loader.load(file, w, h)?.let { renderBitmap = it }
                    }
                    bitmapDirty = false
                }
                // Clear the freshly-locked (hardware) buffer so uncovered pixels never flicker.
                canvas.drawColor(Color.BLACK)
                val bitmap = renderBitmap
                if (bitmap != null && !bitmap.isRecycled) {
                    WallpaperRenderer.draw(canvas, bitmap, w, h, buildParams())
                } else {
                    drawPlaceholder(canvas, w, h)
                }
            } finally {
                canvas?.let { holder.unlockCanvasAndPost(it) }
            }
        }

        private fun buildParams(): RenderParams {
            val panGated = parallaxPowerGated()
            return RenderParams(
                swipeOffset = swipeOffset,
                tiltX = tiltX,
                tiltY = tiltY,
                swipeIntensity = if (settings.swipeEnabled && !panGated) settings.swipeIntensity / 5f else 0f,
                tiltIntensity = if (settings.tiltParallaxEnabled && !panGated) settings.tiltIntensity / 8f else 0f,
                zoom = zoomAmount(),
                baseScale = settings.scale / 10f,
                rotation = rotation,
            )
        }

        /** Shown when no images are configured yet: a calm vertical gradient. */
        private fun drawPlaceholder(canvas: Canvas, w: Int, h: Int) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    Color.parseColor("#1B2A4A"),
                    Color.parseColor("#0B1220"),
                    Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        }
    }

    private companion object {
        /** Max extra scale at full zoom intensity (30%). */
        const val MAX_ZOOM = 0.3f

        /** Minimum tilt change (m/s²) before redrawing parallax — dead-zone for a still phone. */
        const val TILT_EPSILON = 0.03f

        /** Minimum gap between tilt-triggered image switches, so a fast shake can't strobe. */
        const val SWITCH_DEBOUNCE_MS = 600L
    }
}
