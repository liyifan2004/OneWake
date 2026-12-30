// [INPUT]: 依赖 androidx.compose.material3.MaterialTheme/darkColorScheme、androidx.compose.runtime.Composable/CompositionLocalProvider/Immutable/ReadOnlyComposable/staticCompositionLocalOf 与 androidx.compose.ui.graphics.Color
// [OUTPUT]: 提供 OneWakeTheme（主题入口）与 OneWakeTheme.colors 语义色 token：品牌强调、安全、警戒、文字三层、表面四层与选中容器；导出 OneWakeDefaultColors 供测试与组件引用
// [POS]: ui/theme 的唯一主题定义与颜色真相源。所有页面在 OneWakeTheme 内渲染；颜色分工遵循 10-设计改版规格 §1 与 §15.1 D：琥珀只用于主按钮填充、选中态（含开关 ON）与唯一主信息，状态改用安全/警戒/文字层级。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class OneWakeColors(
    val brand: Color,
    val onBrand: Color,
    val safe: Color,
    val warning: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val surfaceBackground: Color,
    val surfaceCard: Color,
    val surfaceControl: Color,
    val surfaceBorder: Color,
    val selectionContainer: Color,
    val onSelectionContainer: Color,
)

val OneWakeDefaultColors = OneWakeColors(
    brand = Color(0xFFF2B36B),
    onBrand = Color(0xFF14110F),
    safe = Color(0xFF8FBF9F),
    warning = Color(0xFFE8826B),
    textPrimary = Color(0xFFEDE3D6),
    textSecondary = Color(0xFFA39B90),
    textTertiary = Color(0xFF6F675E),
    surfaceBackground = Color(0xFF12100E),
    surfaceCard = Color(0xFF1C1916),
    surfaceControl = Color(0xFF2A2520),
    surfaceBorder = Color(0xFF3A3530),
    selectionContainer = Color(0xFF3A2F20),
    onSelectionContainer = Color(0xFFF2B36B),
)

private val LocalOneWakeColors = staticCompositionLocalOf { OneWakeDefaultColors }

private val OneWakeDarkColorScheme = darkColorScheme(
    primary = OneWakeDefaultColors.brand,
    onPrimary = OneWakeDefaultColors.onBrand,
    primaryContainer = OneWakeDefaultColors.selectionContainer,
    onPrimaryContainer = OneWakeDefaultColors.onSelectionContainer,
    secondary = OneWakeDefaultColors.brand,
    onSecondary = OneWakeDefaultColors.onBrand,
    secondaryContainer = OneWakeDefaultColors.selectionContainer,
    onSecondaryContainer = OneWakeDefaultColors.onSelectionContainer,
    tertiary = OneWakeDefaultColors.safe,
    onTertiary = OneWakeDefaultColors.onBrand,
    background = OneWakeDefaultColors.surfaceBackground,
    onBackground = OneWakeDefaultColors.textPrimary,
    surface = OneWakeDefaultColors.surfaceCard,
    onSurface = OneWakeDefaultColors.textPrimary,
    surfaceVariant = OneWakeDefaultColors.surfaceControl,
    onSurfaceVariant = OneWakeDefaultColors.textSecondary,
    surfaceContainer = OneWakeDefaultColors.surfaceCard,
    surfaceContainerHigh = OneWakeDefaultColors.surfaceControl,
    surfaceContainerHighest = OneWakeDefaultColors.surfaceControl,
    outline = OneWakeDefaultColors.surfaceBorder,
    outlineVariant = OneWakeDefaultColors.surfaceBorder,
    error = OneWakeDefaultColors.warning,
    onError = OneWakeDefaultColors.onBrand,
    errorContainer = OneWakeDefaultColors.selectionContainer,
    onErrorContainer = OneWakeDefaultColors.warning,
)

object OneWakeTheme {
    val colors: OneWakeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalOneWakeColors.current

    @Composable
    operator fun invoke(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalOneWakeColors provides OneWakeDefaultColors) {
            MaterialTheme(
                colorScheme = OneWakeDarkColorScheme,
                content = content,
            )
        }
    }
}
