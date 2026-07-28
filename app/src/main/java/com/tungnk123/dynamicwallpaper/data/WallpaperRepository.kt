package com.tungnk123.dynamicwallpaper.data

import android.content.Context
import android.net.Uri
import com.tungnk123.dynamicwallpaper.time.TimeOfDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.util.UUID

/**
 * Single source of truth for wallpaper state, shared by the settings UI and the
 * wallpaper Service. Picked images are copied into internal storage
 * ([filesDir]/wallpapers) so the Service can always decode them — Photo Picker URIs
 * only grant temporary, non-persistable access and would be unreadable after the
 * process dies or the device reboots.
 */
class WallpaperRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = WallpaperPreferences(appContext)
    private val imageDir = File(appContext.filesDir, "wallpapers").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The bucket currently in effect. The Service advances this on time boundaries. */
    private val currentBucket = MutableStateFlow(TimeOfDay.now())

    /**
     * The active-list position, held in memory so a tilt updates it instantly. It is
     * seeded once from disk and mirrored back to DataStore asynchronously — the gesture
     * never waits on disk I/O, which is what made switching feel laggy before.
     */
    private val indexState = MutableStateFlow(0)

    init {
        scope.launch { indexState.value = prefs.currentIndex.first() }
    }

    val settings: Flow<WallpaperSettings> = prefs.settings
    val timeBasedEnabled: Flow<Boolean> = prefs.timeBasedEnabled

    fun bucketImages(bucket: TimeOfDay): Flow<List<File>> =
        prefs.images(bucket).map { paths -> paths.map(::File) }

    /**
     * Images to cycle through right now: the current bucket's list when time-based mode
     * is on, otherwise the union of every bucket ("cycle all my wallpapers"). Kept hot as
     * a StateFlow so its `.value` is available synchronously to the tilt handlers.
     */
    val activeImages: StateFlow<List<File>> = combine(
        prefs.timeBasedEnabled,
        currentBucket,
        prefs.images(TimeOfDay.MORNING),
        prefs.images(TimeOfDay.NOON),
        combine(
            prefs.images(TimeOfDay.AFTERNOON),
            prefs.images(TimeOfDay.EVENING),
        ) { afternoon, evening -> afternoon to evening },
    ) { timeBased, bucket, morning, noon, (afternoon, evening) ->
        val paths = if (timeBased) {
            when (bucket) {
                TimeOfDay.MORNING -> morning
                TimeOfDay.NOON -> noon
                TimeOfDay.AFTERNOON -> afternoon
                TimeOfDay.EVENING -> evening
            }
        } else {
            (morning + noon + afternoon + evening).distinct()
        }
        paths.map(::File)
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** The image to draw: active list indexed by the in-memory, wrap-safe position. */
    val currentImage: Flow<File?> = combine(activeImages, indexState) { images, index ->
        if (images.isEmpty()) null else images[index.mod(images.size)]
    }

    /** Tilt-right handler — next image, instantly; wraps around. */
    fun advance() = step(+1)

    /** Tilt-left handler — previous image, instantly; wraps around. */
    fun rewind() = step(-1)

    private fun step(delta: Int) {
        val size = activeImages.value.size
        if (size == 0) return
        val next = (indexState.value + delta).mod(size)
        indexState.value = next
        scope.launch { prefs.setCurrentIndex(next) }
    }

    /** The next and previous image files, so the Service can pre-decode them. */
    fun neighborFiles(): List<File> {
        val images = activeImages.value
        if (images.size <= 1) return emptyList()
        val i = indexState.value.mod(images.size)
        return listOf(images[(i + 1).mod(images.size)], images[(i - 1).mod(images.size)])
    }

    /** Time-boundary handler — adopt the new bucket and restart at its first image. */
    fun onTimeBoundary() {
        currentBucket.value = TimeOfDay.now()
        indexState.value = 0
        scope.launch { prefs.setCurrentIndex(0) }
    }

    /** Re-sync the current bucket to the wall clock (e.g. when the wallpaper reappears). */
    fun syncBucketToNow() {
        currentBucket.value = TimeOfDay.now()
    }

    suspend fun setTiltEnabled(v: Boolean) = prefs.setTiltEnabled(v)
    suspend fun setTimeBasedEnabled(v: Boolean) = prefs.setTimeBasedEnabled(v)
    suspend fun setSwipeEnabled(v: Boolean) = prefs.setSwipeEnabled(v)
    suspend fun setSwipeIntensity(v: Int) = prefs.setSwipeIntensity(v)
    suspend fun setTiltParallaxEnabled(v: Boolean) = prefs.setTiltParallaxEnabled(v)
    suspend fun setTiltIntensity(v: Int) = prefs.setTiltIntensity(v)
    suspend fun setTiltThreshold(v: Int) = prefs.setTiltThreshold(v)
    suspend fun setTiltRefreshRate(v: Int) = prefs.setTiltRefreshRate(v)
    suspend fun setTiltDamping(v: Int) = prefs.setTiltDamping(v)
    suspend fun setPowerSaveParallax(v: Boolean) = prefs.setPowerSaveParallax(v)
    suspend fun setZoomLauncherEnabled(v: Boolean) = prefs.setZoomLauncherEnabled(v)
    suspend fun setZoomUnlockEnabled(v: Boolean) = prefs.setZoomUnlockEnabled(v)
    suspend fun setZoomIntensity(v: Int) = prefs.setZoomIntensity(v)
    suspend fun setZoomDamping(v: Int) = prefs.setZoomDamping(v)
    suspend fun setZoomDuration(v: Int) = prefs.setZoomDuration(v)
    suspend fun setPowerSaveZoom(v: Boolean) = prefs.setPowerSaveZoom(v)
    suspend fun setScale(v: Int) = prefs.setScale(v)

    /** Copy each picked image into internal storage and assign it to [bucket]. */
    suspend fun importImages(uris: List<Uri>, bucket: TimeOfDay) = withContext(Dispatchers.IO) {
        uris.forEach { uri ->
            runCatching {
                val target = File(imageDir, "${UUID.randomUUID()}.jpg")
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                }
                if (target.length() > 0) {
                    prefs.addImage(bucket, target.path)
                } else {
                    target.delete()
                }
            }.onFailure { Timber.w(it, "Failed to import %s", uri) }
        }
    }

    suspend fun removeImage(bucket: TimeOfDay, file: File) {
        prefs.removeImage(bucket, file.path)
        withContext(Dispatchers.IO) { runCatching { file.delete() } }
    }

    companion object {
        @Volatile
        private var instance: WallpaperRepository? = null

        fun getInstance(context: Context): WallpaperRepository =
            instance ?: synchronized(this) {
                instance ?: WallpaperRepository(context).also { instance = it }
            }
    }
}
