package com.mymusic3d.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

data class AppTheme(val name: String, val color: Color)

val Themes = listOf(
    AppTheme("Neon Cyan", Color(0xFF22D3EE)),
    AppTheme("Magenta Pulse", Color(0xFFE879F9)),
    AppTheme("Solar Amber", Color(0xFFFBBF24)),
    AppTheme("Emerald", Color(0xFF34D399)),
    AppTheme("Sunset Blaze", Color(0xFFFF6B4A)),
    AppTheme("Royal Violet", Color(0xFF8B5CF6)),
    AppTheme("Album Auto", Color(0xFF22D3EE))
)
const val AUTO_THEME = 6

/** A stable, readable prism palette. Accent themes remain independent. */
object HoloColors {
    val Cyan = Color(0xFF57DDF7)
    val Violet = Color(0xFFB69BFF)
    val Rose = Color(0xFFF58CCB)
    val Amber = Color(0xFFFFC277)
    val Mint = Color(0xFF70EAB9)
    val Blue = Color(0xFF88B7FF)
    val Ink = Color(0xFF0A1225)
}

val LocalAccent = compositionLocalOf { Color(0xFF22D3EE) }
val LocalAccent2 = compositionLocalOf { Color(0xFFE879F9) }

@Composable
fun MyMusicTheme(accent: Color, content: @Composable () -> Unit) {
    val accent2 = remember(accent) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
        Color.hsv((hsv[0] + 75f) % 360f, 0.75f, 1f)
    }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent, secondary = accent2, background = Color.Black,
            surface = Color(0xFF141F36), surfaceVariant = Color(0xFF25364F),
            onSurface = Color.White, onSurfaceVariant = Color(0xFFD0DCEC), onBackground = Color.White,
            primaryContainer = Color(0xFF203B51), onPrimaryContainer = Color.White
        )
    ) {
        CompositionLocalProvider(LocalAccent provides accent, LocalAccent2 provides accent2, content = content)
    }
}
