package com.usbtools.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF121212)
val CardDark = Color(0xFF1C1C1C)
val ItemDark = Color(0xFF242424)
val ButtonDark = Color(0xFF2C2C2C)
val SelectedLight = Color(0xFFE6E6E6)
val TextPrimary = Color(0xFFF2F2F2)
val TextSecondary = Color(0xFFA0A0A0)
val TextOnSelected = Color(0xFF141414)
val AccentRed = Color(0xFFE53935)
val AccentGreen = Color(0xFF43A047)

private val UsbToolsDarkScheme = darkColorScheme(
    primary = TextPrimary,
    onPrimary = BgDark,
    background = BgDark,
    onBackground = TextPrimary,
    surface = CardDark,
    onSurface = TextPrimary,
    surfaceVariant = ItemDark,
    onSurfaceVariant = TextSecondary
)

@Composable
fun UsbToolsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UsbToolsDarkScheme,
        content = content
    )
}
