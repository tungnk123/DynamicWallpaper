package com.tungnk123.dynamicwallpaper.ui

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.tungnk123.dynamicwallpaper.R
import com.tungnk123.dynamicwallpaper.service.DynamicWallpaperService
import com.tungnk123.dynamicwallpaper.time.TimeOfDay
import java.io.File

private enum class HomeTab(val labelRes: Int, val icon: ImageVector) {
    WALLPAPER(R.string.tab_wallpaper, Icons.Filled.Wallpaper),
    PARALLAX(R.string.tab_parallax, Icons.Filled.Animation),
    ZOOM(R.string.tab_zoom, Icons.Filled.ZoomIn),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(viewModel: HomeViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableStateOf(HomeTab.WALLPAPER) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(selectedTab.labelRes)) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            NavigationBar {
                HomeTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.labelRes)) },
                    )
                }
            }
        },
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 24.dp,
        )
        when (selectedTab) {
            HomeTab.WALLPAPER -> WallpaperTab(state, viewModel, contentPadding)
            HomeTab.PARALLAX -> ParallaxTab(state.settings, viewModel, contentPadding)
            HomeTab.ZOOM -> ZoomTab(state.settings, viewModel, contentPadding)
        }
    }
}

@Composable
private fun WallpaperTab(
    state: HomeUiState,
    viewModel: HomeViewModel,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    val pendingBucket = remember { mutableStateOf(TimeOfDay.MORNING) }
    val pickImages = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PICK),
    ) { uris -> viewModel.addImages(pendingBucket.value, uris) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(
                onClick = { openLiveWallpaperPicker(context) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.set_as_wallpaper))
            }
        }

        item { SectionHeader(stringResource(R.string.section_behaviour)) }
        item {
            SettingsCard {
                SettingSwitchRow(
                    icon = Icons.Filled.ScreenRotation,
                    title = stringResource(R.string.tilt_title),
                    subtitle = stringResource(R.string.tilt_subtitle),
                    checked = state.settings.tiltToChangeEnabled,
                    onCheckedChange = viewModel::setTiltEnabled,
                )
                RowDivider()
                SettingSwitchRow(
                    icon = Icons.Filled.Schedule,
                    title = stringResource(R.string.time_title),
                    subtitle = stringResource(R.string.time_subtitle),
                    checked = state.settings.timeBasedEnabled,
                    onCheckedChange = viewModel::setTimeBasedEnabled,
                )
                RowDivider()
                SettingSwitchRow(
                    icon = Icons.Filled.PhotoLibrary,
                    title = stringResource(R.string.browse_all_title),
                    subtitle = stringResource(R.string.browse_all_subtitle),
                    checked = state.settings.tiltBrowseAll,
                    onCheckedChange = viewModel::setTiltBrowseAll,
                )
            }
        }

        item { SectionHeader(stringResource(R.string.section_images)) }
        items(TimeOfDay.entries) { bucket ->
            BucketSection(
                title = stringResource(bucket.titleRes()),
                images = state.images[bucket].orEmpty(),
                onAddClick = {
                    pendingBucket.value = bucket
                    pickImages.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onRemove = { file -> viewModel.removeImage(bucket, file) },
            )
        }
    }
}

@Composable
private fun BucketSection(
    title: String,
    images: List<File>,
    onAddClick: () -> Unit,
    onRemove: (File) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { AddImageTile(onClick = onAddClick) }
            items(images) { file ->
                ThumbnailTile(file = file, onRemove = { onRemove(file) })
            }
        }
        if (images.isEmpty()) {
            Text(
                text = stringResource(R.string.empty_bucket),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AddImageTile(onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.size(TILE_SIZE)) {
        Box(
            modifier = Modifier.fillMaxWidth().height(TILE_SIZE),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = stringResource(R.string.cd_add_images),
                )
                Text(
                    text = stringResource(R.string.add_images),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ThumbnailTile(file: File, onRemove: () -> Unit) {
    Box(modifier = Modifier.size(TILE_SIZE)) {
        AsyncImage(
            model = file,
            contentDescription = stringResource(R.string.cd_wallpaper_thumbnail),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(TILE_SIZE)
                .clip(MaterialTheme.shapes.medium),
        )
        FilledTonalButton(
            onClick = onRemove,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(32.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.cd_remove_image),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun openLiveWallpaperPicker(context: Context) {
    val component = ComponentName(context, DynamicWallpaperService::class.java)
    val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
        putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, component)
    }
    try {
        context.startActivity(direct)
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
    }
}

private fun TimeOfDay.titleRes(): Int = when (this) {
    TimeOfDay.MORNING -> R.string.bucket_morning
    TimeOfDay.NOON -> R.string.bucket_noon
    TimeOfDay.AFTERNOON -> R.string.bucket_afternoon
    TimeOfDay.EVENING -> R.string.bucket_evening
}

private val TILE_SIZE = 96.dp
private const val MAX_PICK = 10
