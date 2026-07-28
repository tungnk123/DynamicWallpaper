package com.tungnk123.dynamicwallpaper

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tungnk123.dynamicwallpaper.ui.HomeScreen
import com.tungnk123.dynamicwallpaper.ui.theme.DynamicWallpaperTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DynamicWallpaperTheme {
                HomeScreen()
            }
        }
    }
}