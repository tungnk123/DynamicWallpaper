package com.tungnk123.dynamicwallpaper.data

/**
 * All gesture + motion settings in one immutable snapshot, read in a single pass over the
 * DataStore. The engine and the settings UI both consume this so neither has to juggle a
 * dozen separate flows. Raw ints match the slider ranges (ported from doodle-android);
 * the engine/renderer normalise them.
 */
data class WallpaperSettings(
    val tiltToChangeEnabled: Boolean = true,
    val timeBasedEnabled: Boolean = true,
    /** When time-based is on: false = tilt cycles the current bucket, true = tilt cycles all images. */
    val tiltBrowseAll: Boolean = false,
    // Parallax — swipe
    val swipeEnabled: Boolean = true,
    val swipeIntensity: Int = 2,        // 1..5
    // Parallax — tilt
    val tiltParallaxEnabled: Boolean = true,
    val tiltIntensity: Int = 2,         // 1..8
    val tiltThreshold: Int = 5,         // 1..10 (how hard to tilt to switch image)
    val tiltRefreshRate: Int = 30000,   // 20000..65000 µs sensor period
    val tiltDamping: Int = 8,           // 1..20 smoothing
    val powerSaveParallax: Boolean = false,
    // Zoom
    val zoomLauncherEnabled: Boolean = true,
    val zoomUnlockEnabled: Boolean = true,
    val zoomIntensity: Int = 3,         // 1..5
    val zoomDamping: Int = 12,          // 5..15
    val zoomDuration: Int = 1200,       // 500..1500 ms
    val powerSaveZoom: Boolean = false,
    val scale: Int = 10,                // 8..20 → /10 base scale
)
