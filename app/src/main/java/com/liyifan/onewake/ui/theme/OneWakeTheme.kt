// [INPUT]: 依赖 androidx.compose.material3.MaterialTheme/darkColorScheme、androidx.compose.runtime.Composable 与 androidx.compose.ui.graphics.Color
// [OUTPUT]: 提供 OneWakeTheme 与 OneWakeColors 深色暖调配色方案
// [POS]: ui/theme 的唯一主题定义。所有页面在 OneWakeTheme 内渲染；夜间场景默认深色、暖色强调、低对比装饰。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private object OneWakeColors {
    val Background = Color(0xFF12100E)
    val Surface = Color(0xFF1C1916)
    val SurfaceVariant = Color(0xFF2A2520)
    val Primary = Color(0xFFF2B45C)
    val OnPrimary = Color(0xFF2B1A00)
    val Secondary = Color(0xFFD9A45B)
    val SecondaryContainer = Color(0xFF3A2F20)
    val OnSecondaryContainer = Color(0xFFF2B45C)
    val OnBackground = Color(0xFFF5EFE6)
    val OnSurface = Color(0xFFF5EFE6)
    val OnSurfaceVariant = Color(0xFFC9BFB2)
    val Error = Color(0xFFFFB4AB)
}

private val OneWakeDarkColorScheme = darkColorScheme(
    primary = OneWakeColors.Primary,
    onPrimary = OneWakeColors.OnPrimary,
    secondary = OneWakeColors.Secondary,
    onSecondary = OneWakeColors.OnPrimary,
    secondaryContainer = OneWakeColors.SecondaryContainer,
    onSecondaryContainer = OneWakeColors.OnSecondaryContainer,
    background = OneWakeColors.Background,
    onBackground = OneWakeColors.OnBackground,
    surface = OneWakeColors.Surface,
    onSurface = OneWakeColors.OnSurface,
    surfaceVariant = OneWakeColors.SurfaceVariant,
    onSurfaceVariant = OneWakeColors.OnSurfaceVariant,
    surfaceContainer = OneWakeColors.Surface,
    surfaceContainerHigh = OneWakeColors.SurfaceVariant,
    error = OneWakeColors.Error,
)

@Composable
fun OneWakeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OneWakeDarkColorScheme,
        content = content,
    )
}
