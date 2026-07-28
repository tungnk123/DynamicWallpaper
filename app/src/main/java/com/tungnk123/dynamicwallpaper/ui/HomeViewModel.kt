package com.tungnk123.dynamicwallpaper.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tungnk123.dynamicwallpaper.data.WallpaperRepository
import com.tungnk123.dynamicwallpaper.data.WallpaperSettings
import com.tungnk123.dynamicwallpaper.time.TimeOfDay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

data class HomeUiState(
    val settings: WallpaperSettings = WallpaperSettings(),
    val images: Map<TimeOfDay, List<File>> = emptyMap(),
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repository = WallpaperRepository.getInstance(app)

    private val bucketImages = combine(
        repository.bucketImages(TimeOfDay.MORNING),
        repository.bucketImages(TimeOfDay.NOON),
        repository.bucketImages(TimeOfDay.AFTERNOON),
        repository.bucketImages(TimeOfDay.EVENING),
    ) { morning, noon, afternoon, evening ->
        mapOf(
            TimeOfDay.MORNING to morning,
            TimeOfDay.NOON to noon,
            TimeOfDay.AFTERNOON to afternoon,
            TimeOfDay.EVENING to evening,
        )
    }

    val uiState: StateFlow<HomeUiState> = combine(
        bucketImages,
        repository.settings,
    ) { images, settings ->
        HomeUiState(settings = settings, images = images)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun setTiltEnabled(v: Boolean) = launch { repository.setTiltEnabled(v) }
    fun setTimeBasedEnabled(v: Boolean) = launch { repository.setTimeBasedEnabled(v) }
    fun setTiltBrowseAll(v: Boolean) = launch { repository.setTiltBrowseAll(v) }
    fun setSwipeEnabled(v: Boolean) = launch { repository.setSwipeEnabled(v) }
    fun setSwipeIntensity(v: Int) = launch { repository.setSwipeIntensity(v) }
    fun setTiltParallaxEnabled(v: Boolean) = launch { repository.setTiltParallaxEnabled(v) }
    fun setTiltIntensity(v: Int) = launch { repository.setTiltIntensity(v) }
    fun setTiltThreshold(v: Int) = launch { repository.setTiltThreshold(v) }
    fun setTiltRefreshRate(v: Int) = launch { repository.setTiltRefreshRate(v) }
    fun setTiltDamping(v: Int) = launch { repository.setTiltDamping(v) }
    fun setPowerSaveParallax(v: Boolean) = launch { repository.setPowerSaveParallax(v) }
    fun setZoomLauncherEnabled(v: Boolean) = launch { repository.setZoomLauncherEnabled(v) }
    fun setZoomUnlockEnabled(v: Boolean) = launch { repository.setZoomUnlockEnabled(v) }
    fun setZoomIntensity(v: Int) = launch { repository.setZoomIntensity(v) }
    fun setZoomDamping(v: Int) = launch { repository.setZoomDamping(v) }
    fun setZoomDuration(v: Int) = launch { repository.setZoomDuration(v) }
    fun setPowerSaveZoom(v: Boolean) = launch { repository.setPowerSaveZoom(v) }
    fun setScale(v: Int) = launch { repository.setScale(v) }

    fun addImages(bucket: TimeOfDay, uris: List<Uri>) = launch {
        if (uris.isNotEmpty()) repository.importImages(uris, bucket)
    }

    fun removeImage(bucket: TimeOfDay, file: File) = launch {
        repository.removeImage(bucket, file)
    }

    private fun launch(block: suspend () -> Unit) = viewModelScope.launch { block() }
}
