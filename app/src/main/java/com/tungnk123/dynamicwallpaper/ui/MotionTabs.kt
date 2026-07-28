package com.tungnk123.dynamicwallpaper.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.tungnk123.dynamicwallpaper.R
import com.tungnk123.dynamicwallpaper.data.WallpaperSettings

@Composable
fun ParallaxTab(
    settings: WallpaperSettings,
    viewModel: HomeViewModel,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionHeader(stringResource(R.string.section_swipe)) }
        item {
            SettingsCard {
                SettingSwitchRow(
                    icon = Icons.Filled.Swipe,
                    title = stringResource(R.string.swipe_title),
                    subtitle = stringResource(R.string.swipe_subtitle),
                    checked = settings.swipeEnabled,
                    onCheckedChange = viewModel::setSwipeEnabled,
                )
                SettingSliderRow(
                    icon = Icons.Filled.Tune,
                    title = stringResource(R.string.intensity_label),
                    description = stringResource(R.string.swipe_intensity_desc),
                    value = settings.swipeIntensity,
                    valueRange = 1f..5f,
                    steps = 3,
                    visible = settings.swipeEnabled,
                    onCommit = viewModel::setSwipeIntensity,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_tilt)) }
        item {
            SettingsCard {
                SettingSwitchRow(
                    icon = Icons.Filled.ScreenRotation,
                    title = stringResource(R.string.tilt_effect_title),
                    subtitle = stringResource(R.string.tilt_effect_subtitle),
                    checked = settings.tiltParallaxEnabled,
                    onCheckedChange = viewModel::setTiltParallaxEnabled,
                )
                SettingSliderRow(
                    icon = Icons.Filled.Tune,
                    title = stringResource(R.string.intensity_label),
                    description = stringResource(R.string.tilt_intensity_desc),
                    value = settings.tiltIntensity,
                    valueRange = 1f..8f,
                    steps = 6,
                    visible = settings.tiltParallaxEnabled,
                    onCommit = viewModel::setTiltIntensity,
                )
                SettingSliderRow(
                    icon = Icons.Filled.Speed,
                    title = stringResource(R.string.refresh_rate_title),
                    description = stringResource(R.string.refresh_rate_desc),
                    value = settings.tiltRefreshRate,
                    valueRange = 20000f..65000f,
                    steps = 8,
                    visible = settings.tiltParallaxEnabled,
                    valueFormatter = { "${1_000_000 / it} Hz" },
                    onCommit = viewModel::setTiltRefreshRate,
                )
                SettingSliderRow(
                    icon = Icons.Filled.BlurOn,
                    title = stringResource(R.string.damping_title),
                    description = stringResource(R.string.tilt_damping_desc),
                    value = settings.tiltDamping,
                    valueRange = 1f..20f,
                    steps = 18,
                    visible = settings.tiltParallaxEnabled,
                    onCommit = viewModel::setTiltDamping,
                )
                SettingSliderRow(
                    icon = Icons.Filled.Straighten,
                    title = stringResource(R.string.threshold_title),
                    description = stringResource(R.string.threshold_desc),
                    value = settings.tiltThreshold,
                    valueRange = 1f..10f,
                    steps = 8,
                    onCommit = viewModel::setTiltThreshold,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_battery)) }
        item {
            SettingsCard {
                SettingSwitchRow(
                    icon = Icons.Filled.BatterySaver,
                    title = stringResource(R.string.power_save_title),
                    subtitle = stringResource(R.string.power_save_subtitle),
                    checked = settings.powerSaveParallax,
                    onCheckedChange = viewModel::setPowerSaveParallax,
                )
            }
        }
    }
}

@Composable
fun ZoomTab(
    settings: WallpaperSettings,
    viewModel: HomeViewModel,
    contentPadding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { SectionHeader(stringResource(R.string.section_zoom)) }
        item {
            SettingsCard {
                SettingSwitchRow(
                    icon = Icons.Filled.ZoomIn,
                    title = stringResource(R.string.zoom_launcher_title),
                    subtitle = stringResource(R.string.zoom_launcher_subtitle),
                    checked = settings.zoomLauncherEnabled,
                    onCheckedChange = viewModel::setZoomLauncherEnabled,
                )
                SettingSwitchRow(
                    icon = Icons.Filled.LockOpen,
                    title = stringResource(R.string.zoom_unlock_title),
                    subtitle = stringResource(R.string.zoom_unlock_subtitle),
                    checked = settings.zoomUnlockEnabled,
                    onCheckedChange = viewModel::setZoomUnlockEnabled,
                )
                SettingSliderRow(
                    icon = Icons.Filled.Tune,
                    title = stringResource(R.string.intensity_label),
                    description = stringResource(R.string.zoom_intensity_desc),
                    value = settings.zoomIntensity,
                    valueRange = 1f..5f,
                    steps = 3,
                    visible = settings.zoomLauncherEnabled || settings.zoomUnlockEnabled,
                    onCommit = viewModel::setZoomIntensity,
                )
                SettingSliderRow(
                    icon = Icons.Filled.BlurOn,
                    title = stringResource(R.string.damping_title),
                    description = stringResource(R.string.zoom_damping_desc),
                    value = settings.zoomDamping,
                    valueRange = 5f..15f,
                    steps = 9,
                    visible = settings.zoomLauncherEnabled,
                    onCommit = viewModel::setZoomDamping,
                )
                SettingSliderRow(
                    icon = Icons.Filled.Timer,
                    title = stringResource(R.string.zoom_duration_title),
                    description = stringResource(R.string.zoom_duration_desc),
                    value = settings.zoomDuration,
                    valueRange = 500f..1500f,
                    steps = 9,
                    visible = settings.zoomUnlockEnabled,
                    valueFormatter = { "$it ms" },
                    onCommit = viewModel::setZoomDuration,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_size)) }
        item {
            SettingsCard {
                SettingSliderRow(
                    icon = Icons.Filled.AspectRatio,
                    title = stringResource(R.string.image_size_title),
                    description = stringResource(R.string.image_size_desc),
                    value = settings.scale,
                    valueRange = 8f..20f,
                    steps = 11,
                    valueFormatter = { "%.1f×".format(it / 10f) },
                    onCommit = viewModel::setScale,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_battery)) }
        item {
            SettingsCard {
                SettingSwitchRow(
                    icon = Icons.Filled.BatterySaver,
                    title = stringResource(R.string.power_save_title),
                    subtitle = stringResource(R.string.power_save_subtitle),
                    checked = settings.powerSaveZoom,
                    onCheckedChange = viewModel::setPowerSaveZoom,
                )
            }
        }
    }
}
