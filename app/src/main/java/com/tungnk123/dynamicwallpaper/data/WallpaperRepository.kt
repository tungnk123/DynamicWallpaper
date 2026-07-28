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

    // Latest flags tracked synchronously for the time-boundary jump logic.
    @Volatile private var browseAll = false

    init {
        scope.launch { indexState.value = prefs.currentIndex.first() }
        scope.launch { prefs.tiltBrowseAll.collect { browseAll = it } }
    }

    val settings: Flow<WallpaperSettings> = prefs.settings
    val timeBasedEnabled: Flow<Boolean> = prefs.timeBasedEnabled

    fun bucketImages(bucket: TimeOfDay): Flow<List<File>> =
        prefs.images(bucket).map { paths -> paths.map(::File) }

    /** Every bucket's images, hot, so the time-boundary jump can look up files synchronously. */
    private val bucketLists: StateFlow<Map<TimeOfDay, List<File>>> = combine(
        prefs.images(TimeOfDay.MORNING),
        prefs.images(TimeOfDay.NOON),
        prefs.images(TimeOfDay.AFTERNOON),
        prefs.images(TimeOfDay.EVENING),
    ) { morning, noon, afternoon, evening ->
        mapOf(
            TimeOfDay.MORNING to morning.map(::File),
            TimeOfDay.NOON to noon.map(::File),
            TimeOfDay.AFTERNOON to afternoon.map(::File),
            TimeOfDay.EVENING to evening.map(::File),
        )
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    private fun unionImages(lists: Map<TimeOfDay, List<File>>): List<File> =
        lists.values.flatten().distinct()

    /**
     * Images to cycle through right now:
     *  - time-based off, or "browse all" on → the union of every bucket;
     *  - time-based on → the current bucket, falling back to the union if that bucket is empty.
     * Kept hot as a StateFlow so its `.value` is available synchronously to the tilt handlers.
     */
    val activeImages: StateFlow<List<File>> = combine(
        prefs.timeBasedEnabled,
        prefs.tiltBrowseAll,
        currentBucket,
        bucketLists,
    ) { timeBased, browseAllImages, bucket, lists ->
        when {
            !timeBased || browseAllImages -> unionImages(lists)
            else -> lists[bucket].orEmpty().ifEmpty { unionImages(lists) }
        }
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

    /** Time-boundary handler — adopt the new bucket and jump to its first image. */
    fun onTimeBoundary() {
        val now = TimeOfDay.now()
        currentBucket.value = now
        jumpToBucket(now)
    }

    /** Re-sync to the wall clock when the wallpaper reappears; jump only if the bucket changed. */
    fun syncBucketToNow() {
        val now = TimeOfDay.now()
        if (currentBucket.value != now) {
            currentBucket.value = now
            jumpToBucket(now)
        }
    }

    /**
     * Point the index at the new bucket's first image. In "browse all" mode that means
     * finding that image inside the union list; otherwise the active list is already the
     * bucket, so index 0 is its first image.
     */
    private fun jumpToBucket(bucket: TimeOfDay) {
        val target = if (browseAll) {
            val first = bucketLists.value[bucket]?.firstOrNull() ?: return
            activeImages.value.indexOf(first).takeIf { it >= 0 } ?: return
        } else {
            0
        }
        indexState.value = target
        scope.launch { prefs.setCurrentIndex(target) }
    }

    suspend fun setTiltEnabled(v: Boolean) = prefs.setTiltEnabled(v)
    suspend fun setTimeBasedEnabled(v: Boolean) = prefs.setTimeBasedEnabled(v)
    suspend fun setTiltBrowseAll(v: Boolean) = prefs.setTiltBrowseAll(v)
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
