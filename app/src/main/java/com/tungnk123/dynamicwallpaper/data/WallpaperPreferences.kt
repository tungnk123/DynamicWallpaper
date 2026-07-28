package com.tungnk123.dynamicwallpaper.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.tungnk123.dynamicwallpaper.time.TimeOfDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore("wallpaper_settings")

/**
 * Persists the wallpaper configuration: image lists per [TimeOfDay] plus the gesture and
 * motion settings (swipe, tilt, zoom, size). Image lists are newline-joined internal file
 * paths. Every read-modify-write goes through [edit] to avoid stale snapshots.
 *
 * Motion setting ranges mirror doodle-android so the sliders feel familiar. Ints are
 * stored raw and normalised by the engine/renderer.
 */
class WallpaperPreferences(context: Context) {

    private val store = context.applicationContext.dataStore

    private fun boolFlow(key: Preferences.Key<Boolean>, def: Boolean): Flow<Boolean> =
        store.data.map { it[key] ?: def }

    private fun intFlow(key: Preferences.Key<Int>, def: Int): Flow<Int> =
        store.data.map { it[key] ?: def }

    private suspend fun setBool(key: Preferences.Key<Boolean>, value: Boolean) {
        store.edit { it[key] = value }
    }

    private suspend fun setInt(key: Preferences.Key<Int>, value: Int, min: Int, max: Int) {
        store.edit { it[key] = value.coerceIn(min, max) }
    }

    /** Kept separate for the repository's active-list combine. */
    val timeBasedEnabled = boolFlow(TIME_BASED_ENABLED, true)
    val tiltBrowseAll = boolFlow(TILT_BROWSE_ALL, false)

    /** All gesture + motion settings, read in a single pass over the store. */
    val settings: Flow<WallpaperSettings> = store.data.map { p ->
        val d = WallpaperSettings()
        WallpaperSettings(
            tiltToChangeEnabled = p[TILT_ENABLED] ?: d.tiltToChangeEnabled,
            timeBasedEnabled = p[TIME_BASED_ENABLED] ?: d.timeBasedEnabled,
            tiltBrowseAll = p[TILT_BROWSE_ALL] ?: d.tiltBrowseAll,
            swipeEnabled = p[SWIPE_ENABLED] ?: d.swipeEnabled,
            swipeIntensity = p[SWIPE_INTENSITY] ?: d.swipeIntensity,
            tiltParallaxEnabled = p[TILT_PARALLAX_ENABLED] ?: d.tiltParallaxEnabled,
            tiltIntensity = p[TILT_INTENSITY] ?: d.tiltIntensity,
            tiltThreshold = p[TILT_THRESHOLD] ?: d.tiltThreshold,
            tiltRefreshRate = p[TILT_REFRESH_RATE] ?: d.tiltRefreshRate,
            tiltDamping = p[TILT_DAMPING] ?: d.tiltDamping,
            powerSaveParallax = p[POWER_SAVE_PARALLAX] ?: d.powerSaveParallax,
            zoomLauncherEnabled = p[ZOOM_LAUNCHER_ENABLED] ?: d.zoomLauncherEnabled,
            zoomUnlockEnabled = p[ZOOM_UNLOCK_ENABLED] ?: d.zoomUnlockEnabled,
            zoomIntensity = p[ZOOM_INTENSITY] ?: d.zoomIntensity,
            zoomDamping = p[ZOOM_DAMPING] ?: d.zoomDamping,
            zoomDuration = p[ZOOM_DURATION] ?: d.zoomDuration,
            powerSaveZoom = p[POWER_SAVE_ZOOM] ?: d.powerSaveZoom,
            scale = p[SCALE] ?: d.scale,
        )
    }

    val currentIndex = intFlow(CURRENT_INDEX, 0)

    fun images(bucket: TimeOfDay): Flow<List<String>> =
        store.data.map { decode(it[bucketKey(bucket)]) }

    suspend fun setTiltEnabled(v: Boolean) = setBool(TILT_ENABLED, v)
    suspend fun setTimeBasedEnabled(v: Boolean) = setBool(TIME_BASED_ENABLED, v)
    suspend fun setTiltBrowseAll(v: Boolean) = setBool(TILT_BROWSE_ALL, v)
    suspend fun setSwipeEnabled(v: Boolean) = setBool(SWIPE_ENABLED, v)
    suspend fun setSwipeIntensity(v: Int) = setInt(SWIPE_INTENSITY, v, 1, 5)
    suspend fun setTiltParallaxEnabled(v: Boolean) = setBool(TILT_PARALLAX_ENABLED, v)
    suspend fun setTiltIntensity(v: Int) = setInt(TILT_INTENSITY, v, 1, 8)
    suspend fun setTiltThreshold(v: Int) = setInt(TILT_THRESHOLD, v, 1, 10)
    suspend fun setTiltRefreshRate(v: Int) = setInt(TILT_REFRESH_RATE, v, 20000, 65000)
    suspend fun setTiltDamping(v: Int) = setInt(TILT_DAMPING, v, 1, 20)
    suspend fun setPowerSaveParallax(v: Boolean) = setBool(POWER_SAVE_PARALLAX, v)
    suspend fun setZoomLauncherEnabled(v: Boolean) = setBool(ZOOM_LAUNCHER_ENABLED, v)
    suspend fun setZoomUnlockEnabled(v: Boolean) = setBool(ZOOM_UNLOCK_ENABLED, v)
    suspend fun setZoomIntensity(v: Int) = setInt(ZOOM_INTENSITY, v, 1, 5)
    suspend fun setZoomDamping(v: Int) = setInt(ZOOM_DAMPING, v, 5, 15)
    suspend fun setZoomDuration(v: Int) = setInt(ZOOM_DURATION, v, 500, 1500)
    suspend fun setPowerSaveZoom(v: Boolean) = setBool(POWER_SAVE_ZOOM, v)
    suspend fun setScale(v: Int) = setInt(SCALE, v, 8, 20)

    suspend fun setCurrentIndex(index: Int) = store.edit { it[CURRENT_INDEX] = index }

    suspend fun addImage(bucket: TimeOfDay, path: String) {
        store.edit { prefs ->
            val list = decode(prefs[bucketKey(bucket)]).toMutableList()
            if (path !in list) list += path
            prefs[bucketKey(bucket)] = list.joinToString(SEPARATOR)
        }
    }

    suspend fun removeImage(bucket: TimeOfDay, path: String) {
        store.edit { prefs ->
            val list = decode(prefs[bucketKey(bucket)]).toMutableList()
            list.remove(path)
            prefs[bucketKey(bucket)] = list.joinToString(SEPARATOR)
        }
    }

    private fun decode(raw: String?): List<String> =
        raw?.split(SEPARATOR)?.filter { it.isNotBlank() } ?: emptyList()

    companion object {
        private const val SEPARATOR = "\n"

        private val TILT_ENABLED = booleanPreferencesKey("tilt_enabled")
        private val TIME_BASED_ENABLED = booleanPreferencesKey("time_based_enabled")
        private val TILT_BROWSE_ALL = booleanPreferencesKey("tilt_browse_all")
        private val SWIPE_ENABLED = booleanPreferencesKey("swipe_enabled")
        private val SWIPE_INTENSITY = intPreferencesKey("swipe_intensity")
        private val TILT_PARALLAX_ENABLED = booleanPreferencesKey("tilt_parallax_enabled")
        private val TILT_INTENSITY = intPreferencesKey("tilt_intensity")
        private val TILT_THRESHOLD = intPreferencesKey("tilt_threshold")
        private val TILT_REFRESH_RATE = intPreferencesKey("tilt_refresh_rate")
        private val TILT_DAMPING = intPreferencesKey("tilt_damping")
        private val POWER_SAVE_PARALLAX = booleanPreferencesKey("power_save_parallax")
        private val ZOOM_LAUNCHER_ENABLED = booleanPreferencesKey("zoom_launcher_enabled")
        private val ZOOM_UNLOCK_ENABLED = booleanPreferencesKey("zoom_unlock_enabled")
        private val ZOOM_INTENSITY = intPreferencesKey("zoom_intensity")
        private val ZOOM_DAMPING = intPreferencesKey("zoom_damping")
        private val ZOOM_DURATION = intPreferencesKey("zoom_duration")
        private val POWER_SAVE_ZOOM = booleanPreferencesKey("power_save_zoom")
        private val SCALE = intPreferencesKey("scale")
        private val CURRENT_INDEX = intPreferencesKey("current_index")

        private fun bucketKey(bucket: TimeOfDay) =
            stringPreferencesKey("images_${bucket.name.lowercase()}")
    }
}
