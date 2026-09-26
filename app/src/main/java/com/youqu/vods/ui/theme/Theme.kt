package com.youqu.vods.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 品牌色与新图标（粉红）呼应
val Brand = Color(0xFFFA7D93)
val OnBrand = Color(0xFF5C1220)

private val LightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    secondary = Color(0xFF00BFA5),
    background = Color(0xFFF6F7FA),
    surface = Color.White,
    surfaceVariant = Color(0xFFEDF0F5),
    onSurface = Color(0xFF17191F),
    onSurfaceVariant = Color(0xFF5C6270),
)

private val DarkColors = darkColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    secondary = Color(0xFF2BD9BD),
    background = Color(0xFF0F1115),
    surface = Color(0xFF171A20),
    surfaceVariant = Color(0xFF20242C),
    onSurface = Color(0xFFE8EAF0),
    onSurfaceVariant = Color(0xFF9AA1AF),
)

@Composable
fun YouQuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
