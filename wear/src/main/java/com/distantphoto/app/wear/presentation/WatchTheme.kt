package com.distantphoto.app.wear.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

val WatchPureBlack = Color(0xFF000000)
val WatchGlass = Color(0xA60C0E12)
val WatchSurface = Color(0xFF1A1D24)
val WatchAccent = Color(0xFFA8C7FA)
val WatchOnAccent = Color(0xFF062E6F)
val WatchAmber = Color(0xFFFCD34D)
val WatchRed = Color(0xFFEA4335)
val WatchGreen = Color(0xFF34D399)

private val WearDarkColors = ColorScheme(
    primary = WatchAccent,
    onPrimary = WatchOnAccent,
    secondary = WatchAmber,
    onSecondary = Color.Black,
    background = WatchPureBlack,
    onBackground = Color.White,
    surfaceContainer = WatchSurface,
    onSurface = Color.White,
    error = WatchRed,
    onError = Color.White,
)

@Composable
fun DistantPhotoWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WearDarkColors,
        content = content,
    )
}
