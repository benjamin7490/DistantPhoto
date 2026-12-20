package com.distantphoto.app.mobile.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PureBlack = Color(0xFF000000)
val PixelSurface = Color(0xFF16181D)
val PixelTonalButton = Color(0xFF20232A)
val PixelGlass = Color(0xB80E1014)
val PixelAccent = Color(0xFFA8C7FA)      // Google Material You / Pixel soft sky blue
val PixelOnAccent = Color(0xFF062E6F)
val PixelAmber = Color(0xFFFCD34D)
val PixelRed = Color(0xFFEA4335)
val PixelGreen = Color(0xFF34D399)

private val PixelDarkScheme = darkColorScheme(
    primary = PixelAccent,
    onPrimary = PixelOnAccent,
    secondary = PixelAmber,
    background = PureBlack,
    surface = PixelSurface,
    surfaceVariant = PixelTonalButton,
    onBackground = Color(0xFFF3F4F6),
    onSurface = Color(0xFFF3F4F6),
    error = PixelRed,
)

@Composable
fun DistantPhotoPhoneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PixelDarkScheme,
        content = content,
    )
}
