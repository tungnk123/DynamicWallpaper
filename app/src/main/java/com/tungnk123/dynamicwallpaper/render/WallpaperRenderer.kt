package com.tungnk123.dynamicwallpaper.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect

/** Pure destination rectangle (no Android type) so the transform math is unit-testable. */
data class Dst(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/**
 * Inputs that shape a single wallpaper frame. All optional so a plain centre-crop is the
 * default (parallax off, no zoom).
 *
 * @param swipeOffset home-screen page offset 0..1, 0.5 = centred.
 * @param tiltX/tiltY low-passed accelerometer values (m/s²) for tilt parallax.
 * @param swipeIntensity 0..1; 0 disables swipe panning.
 * @param tiltIntensity 0..1; 0 disables tilt panning.
 * @param zoom extra zoom amount, 0 = none (~0.3 max), from launcher + unlock effects.
 * @param baseScale user size setting multiplier (1.0 = fill).
 * @param rotation Surface.ROTATION_* so tilt maps to the right screen axes.
 */
data class RenderParams(
    val swipeOffset: Float = 0.5f,
    val tiltX: Float = 0f,
    val tiltY: Float = 0f,
    val swipeIntensity: Float = 0f,
    val tiltIntensity: Float = 0f,
    val zoom: Float = 0f,
    val baseScale: Float = 1f,
    val rotation: Int = 0,
)

/**
 * Turns a decoded bitmap + [RenderParams] into a centre-cropped, parallax-panned,
 * zoomable destination rect and draws it. The geometry lives in [computeDst], kept pure
 * (no Canvas) so it can be unit-tested; [draw] just blits with that rect.
 *
 * Ported from doodle-android's parallax/zoom model (LiveWallpaperService updateOffset +
 * drawFrame), adapted from SVG panning to bitmap centre-crop panning.
 */
object WallpaperRenderer {

    /** Always overscan a little so there is room to pan even at zoom 0. */
    const val PAN_HEADROOM = 0.12f

    /** Tilt deviation from rest (m/s²) that produces a full-range pan; smaller = more sensitive. */
    const val TILT_FULL_DEFLECTION = 3f

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, bitmap: Bitmap, w: Int, h: Int, params: RenderParams) {
        if (bitmap.width == 0 || bitmap.height == 0 || w <= 0 || h <= 0) return
        val d = computeDst(bitmap.width, bitmap.height, w, h, params)
        canvas.drawBitmap(bitmap, null, Rect(d.left, d.top, d.right, d.bottom), paint)
    }

    /** Destination rect for the bitmap given the surface size and motion params. */
    fun computeDst(bw: Int, bh: Int, w: Int, h: Int, p: RenderParams): Dst {
        val base = maxOf(w.toFloat() / bw, h.toFloat() / bh) * p.baseScale.coerceAtLeast(0.1f)
        // Overscan only when parallax needs pan room; with everything off this is an
        // exact centre-crop. Zoom enlarges on top and never reveals an edge.
        val panActive = p.swipeIntensity > 0f || p.tiltIntensity > 0f
        val headroom = if (panActive) PAN_HEADROOM else 0f
        val effScale = base * (1f + headroom + p.zoom.coerceAtLeast(0f))
        val scaledW = bw * effScale
        val scaledH = bh * effScale
        val maxShiftX = (scaledW - w) / 2f
        val maxShiftY = (scaledH - h) / 2f

        var offX = 0f
        var offY = 0f
        if (panActive) {
            // Map raw tilt onto screen axes for the current rotation (doodle updateOffset).
            val (ftx, fty) = when (p.rotation) {
                1 -> p.tiltY to -p.tiltX   // ROTATION_90
                2 -> -p.tiltX to -p.tiltY  // ROTATION_180
                3 -> -p.tiltY to p.tiltX   // ROTATION_270
                else -> p.tiltX to p.tiltY // ROTATION_0
            }
            val swipeShiftX = (0.5f - p.swipeOffset) * 2f * maxShiftX * p.swipeIntensity
            val tiltShiftX = (ftx / TILT_FULL_DEFLECTION).coerceIn(-1f, 1f) * maxShiftX * p.tiltIntensity
            val tiltShiftY = (fty / TILT_FULL_DEFLECTION).coerceIn(-1f, 1f) * maxShiftY * p.tiltIntensity
            offX = (swipeShiftX + tiltShiftX).coerceIn(-maxShiftX, maxShiftX)
            offY = tiltShiftY.coerceIn(-maxShiftY, maxShiftY)
        }

        val left = w / 2f + offX - scaledW / 2f
        val top = h / 2f + offY - scaledH / 2f
        return Dst(left.toInt(), top.toInt(), (left + scaledW).toInt(), (top + scaledH).toInt())
    }

    /**
     * Doodle's damped zoom easing: eases [output] toward [input] by [damping] then scales
     * by [input], giving a soft launcher-zoom ramp. [damping] = DAMPING_ZOOM/100 (~0.12).
     */
    fun lowPassZoom(input: Float, output: Float, damping: Float): Float =
        (output + damping * (input - output)) * input
}
