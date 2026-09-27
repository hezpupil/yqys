package com.youqu.vods.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// 品牌色与新图标（粉红）呼应；Primary 用加深的粉以保证浅色底 + 白字达到 4.5:1 对比度
val Brand = Color(0xFFD6336C)
val OnBrand = Color(0xFFFFFFFF)

private val LightColors = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1E9),
    onPrimaryContainer = Color(0xFF7A0F2E),
    secondary = Color(0xFF7C5C8A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF1E7F6),
    onSecondaryContainer = Color(0xFF33224A),
    background = Color(0xFFFBF7F8),
    onBackground = Color(0xFF1C1719),
    surface = Color.White,
    onSurface = Color(0xFF1C1719),
    surfaceVariant = Color(0xFFF5EEF1),
    onSurfaceVariant = Color(0xFF6A5F64),
    outline = Color(0xFFD9C7CE),
    outlineVariant = Color(0xFFECDFE4),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFCE4E6),
    onErrorContainer = Color(0xFF601410),
    scrim = Color(0xFF1C1719),
)

/** 全应用固定浅色系 */
@Composable
fun YouQuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content,
    )
}
