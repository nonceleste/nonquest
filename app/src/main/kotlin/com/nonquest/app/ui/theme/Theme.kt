package com.nonquest.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val BrandBlue = Color(0xFF5B63FF)
val BrandInk = Color(0xFF12131A)

private val DarkScheme = darkColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF343A8F),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFF8D92FF),
    onSecondary = BrandInk,
    secondaryContainer = Color(0xFF3B3E4E),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFF9DA1FF),
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF131313),
    surfaceContainer = Color(0xFF1C1C21),
    surfaceContainerHigh = Color(0xFF27272E),
    surfaceContainerHighest = Color(0xFF34343C),
    onBackground = Color(0xFFF3F3F8),
    onSurface = Color(0xFFF3F3F8),
    onSurfaceVariant = Color(0xFFA6A9B8),
    error = Color(0xFFC2413B),
    onError = Color.White,
    outline = Color(0xFF868A9B),
    outlineVariant = Color(0xFF26262C)
)

private val LightScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDEE0FF),
    onPrimaryContainer = BrandInk,
    secondary = Color(0xFF3F46D6),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5D7E5),
    onSecondaryContainer = BrandInk,
    tertiary = Color(0xFF3F46D6),
    background = Color.White,
    surface = Color.White,
    surfaceContainerLow = Color(0xFFF9F9FB),
    surfaceContainer = Color(0xFFF1F1F5),
    surfaceContainerHigh = Color(0xFFE8E8EE),
    surfaceContainerHighest = Color(0xFFDDDDE6),
    onBackground = BrandInk,
    onSurface = BrandInk,
    onSurfaceVariant = Color(0xFF5D6072),
    outline = Color(0xFF7F8294),
    outlineVariant = Color(0xFFE4E4EB)
)

/** Red for text and icons. The red of buttons is too dark to read on black. */
val ColorScheme.alert: Color get() = if (background.luminance() < 0.5f) Color(0xFFF2555A) else error

@Composable
fun NonquestTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) DarkScheme else LightScheme, typography = NonquestTypography, content = content)
}
