package com.tungnk123.dynamicwallpaper.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Geometry-only tests for [WallpaperRenderer.computeDst] — no Android Canvas needed since
 * the transform math is pure. Uses a bitmap the exact size of the surface so the base
 * centre-crop scale is 1 and the overscan/pan/zoom effects are easy to reason about.
 */
class WallpaperRendererTest {

    private val w = 1000
    private val h = 2000

    @Test
    fun allEffectsOffIsExactCentreCrop() {
        val dst = WallpaperRenderer.computeDst(w, h, w, h, RenderParams())
        // Nothing enabled → image exactly fills the surface, no overscan.
        assertEquals(0, dst.left)
        assertEquals(0, dst.top)
        assertEquals(w, dst.right)
        assertEquals(h, dst.bottom)
    }

    @Test
    fun parallaxOnOverscansSymmetricallyWhenCentred() {
        val dst = WallpaperRenderer.computeDst(w, h, w, h, RenderParams(swipeIntensity = 1f))
        // Overscan makes the image larger than the surface and symmetric about centre.
        assertTrue("image wider than surface", dst.width > w)
        assertTrue("image taller than surface", dst.height > h)
        assertEquals("left/right margins symmetric", dst.left, -(dst.right - w))
        assertEquals("top/bottom margins symmetric", dst.top, -(dst.bottom - h))
    }

    @Test
    fun swipeToLeftEdgePansImageRight() {
        val centered = WallpaperRenderer.computeDst(w, h, w, h, RenderParams(swipeIntensity = 1f))
        val swiped = WallpaperRenderer.computeDst(
            w, h, w, h, RenderParams(swipeOffset = 0f, swipeIntensity = 1f),
        )
        // xOffset 0 (first page) shifts the image toward +x relative to centred.
        assertTrue(swiped.left > centered.left)
    }

    @Test
    fun parallaxDisabledIgnoresSwipeAndTilt() {
        val a = WallpaperRenderer.computeDst(w, h, w, h, RenderParams(swipeOffset = 0f, tiltX = 5f))
        val b = WallpaperRenderer.computeDst(w, h, w, h, RenderParams(swipeOffset = 1f, tiltX = -5f))
        // With intensity 0 (default), motion inputs must not move the image.
        assertEquals(a, b)
    }

    @Test
    fun zoomEnlargesTheImage() {
        val plain = WallpaperRenderer.computeDst(w, h, w, h, RenderParams())
        val zoomed = WallpaperRenderer.computeDst(w, h, w, h, RenderParams(zoom = 0.3f))
        assertTrue(zoomed.width > plain.width)
        assertTrue(zoomed.height > plain.height)
    }

    @Test
    fun baseScaleEnlargesTheImage() {
        val plain = WallpaperRenderer.computeDst(w, h, w, h, RenderParams())
        val bigger = WallpaperRenderer.computeDst(w, h, w, h, RenderParams(baseScale = 1.5f))
        assertTrue(bigger.width > plain.width)
    }

    @Test
    fun panIsClampedWithinOverscanBounds() {
        // Extreme tilt must never expose an edge: the left stays <= 0 and right >= w.
        val dst = WallpaperRenderer.computeDst(
            w, h, w, h, RenderParams(tiltX = 100f, tiltY = 100f, tiltIntensity = 1f),
        )
        assertTrue("left never reveals edge", dst.left <= 0)
        assertTrue("right never reveals edge", dst.right >= w)
        assertTrue("top never reveals edge", dst.top <= 0)
        assertTrue("bottom never reveals edge", dst.bottom >= h)
    }
}
