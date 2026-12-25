package com.youqu.vods.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * 全站设计 Token（v2.0 · MoonTV 视觉体系）
 *
 * 取色依据：MoonTV 网页 green-600/400 语义主色 + 天空蓝到雾白的柔和渐变背景，
 * 配合半透明玻璃导航栏、2:3 竖版海报与底部渐变遮罩。
 * 品牌名称与粉色 App 图标保持不变，作为界面中唯一的暖色点缀。
 */
object AppTokens {
    // 语义强调色（进度条 / 集数徽章 / 焦点）
    val Accent = Color(0xFF22C55E)
    val AccentDark = Color(0xFF16A34A)
    val Sky = Color(0xFF0EA5E9)

    // 玻璃导航层
    val GlassLight = Color(0xE6FFFFFF)
    val GlassDark = Color(0xE61A2024)
    val HairlineLight = Color(0x1F0F172A)
    val HairlineDark = Color(0x24FFFFFF)

    // 海报底部渐变遮罩
    val PosterScrim = listOf(Color.Transparent, Color(0xB3000000))
    val TopScrim = listOf(Color(0xAA000000), Color.Transparent)
    val BottomScrim = listOf(Color.Transparent, Color(0xCC000000))

    // 页面背景渐变（MoonTV 浅色多段渐变 / 深色冷灰渐变）
    val BackgroundLight = listOf(
        Color(0xFFE6F3FB),
        Color(0xFFEDF5F7),
        Color(0xFFF7F7F3),
        Color(0xFFE9ECEF),
        Color(0xFFDCE4EB),
    )
    val BackgroundDark = listOf(
        Color(0xFF0D1418),
        Color(0xFF131B20),
        Color(0xFF171E22),
        Color(0xFF101619),
    )

    val RadiusSm = 8.dp
    val RadiusMd = 12.dp
    val RadiusLg = 16.dp
    /** 胶囊形按钮/标签：用百分比而非超大 dp，避免不同控件 outline 计算异常 */
    val PillShape: Shape = RoundedCornerShape(percent = 50)
    val RadiusPill = 24.dp
}

/** 当前是否深色模式，供全局组件选择玻璃底色与渐变 */
val LocalAppDark = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    // green-700：白字对比度 4.9:1，满足正文级对比度要求
    primary = Color(0xFF15803D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCFCE7),
    onPrimaryContainer = Color(0xFF14532D),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFF475569),
    background = Color(0xFFEDF3F6),
    onBackground = Color(0xFF1E293B),
    surface = Color.White,
    onSurface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFFE8EEF1),
    onSurfaceVariant = Color(0xFF576571),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF991B1B),
    scrim = Color(0xFF0F172A),
)

private val DarkColors = darkColorScheme(
    // green-400：深底高亮，配深绿字保证对比度
    primary = Color(0xFF4ADE80),
    onPrimary = Color(0xFF052E16),
    primaryContainer = Color(0xFF14532D),
    onPrimaryContainer = Color(0xFFDCFCE7),
    secondary = Color(0xFF38BDF8),
    onSecondary = Color(0xFF082F49),
    secondaryContainer = Color(0xFF0C4A6E),
    onSecondaryContainer = Color(0xFFE0F2FE),
    tertiary = Color(0xFF94A3B8),
    background = Color(0xFF131B20),
    onBackground = Color(0xFFE8EEF1),
    surface = Color(0xFF1B2328),
    onSurface = Color(0xFFE8EEF1),
    surfaceVariant = Color(0xFF263137),
    onSurfaceVariant = Color(0xFFB4C1CA),
    outline = Color(0xFF3E4C54),
    outlineVariant = Color(0xFF2C373D),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2),
    scrim = Color(0xFF000000),
)

@Composable
fun YouQuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalAppDark provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            content = content,
        )
    }
}

/** 全站页面背景渐变 Brush */
@Composable
fun appBackgroundBrush(): Brush = Brush.verticalGradient(
    if (LocalAppDark.current) AppTokens.BackgroundDark else AppTokens.BackgroundLight,
)
