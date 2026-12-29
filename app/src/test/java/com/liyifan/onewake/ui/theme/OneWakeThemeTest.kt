// [INPUT]: 依赖 OneWakeDefaultColors、OneWakeMotion、ui 包的 ringingPalette/lightBackgroundColor/lightContentColor/lightSecondaryColor 与 androidx.compose.ui.graphics.Color
// [OUTPUT]: 提供设计系统底座契约测试：语义色值与 10-设计改版规格 §1 一致、主按钮文字与状态色对比度达标、响铃页暗/亮两套主按钮边界与状态色对比度达标、光唤醒两端文字对比度达标、动效时长与按压缩放与 §4 一致
// [POS]: ui/theme 的 token 回归测试。把规格中的颜色、对比度与动效数值固定为可执行断言，防止后续改版漂移。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.theme

import androidx.compose.ui.graphics.Color
import com.liyifan.onewake.ui.lightBackgroundColor
import com.liyifan.onewake.ui.lightContentColor
import com.liyifan.onewake.ui.lightSecondaryColor
import com.liyifan.onewake.ui.ringingPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OneWakeThemeTest {
    @Test
    fun semantic_color_tokens_match_spec() {
        val colors = OneWakeDefaultColors
        assertEquals(Color(0xFFF2B36B), colors.brand)
        assertEquals(Color(0xFF14110F), colors.onBrand)
        assertEquals(Color(0xFF8FBF9F), colors.safe)
        assertEquals(Color(0xFFE8826B), colors.warning)
        assertEquals(Color(0xFFEDE3D6), colors.textPrimary)
        assertEquals(Color(0xFFA39B90), colors.textSecondary)
        assertEquals(Color(0xFF6F675E), colors.textTertiary)
        assertEquals(Color(0xFF12100E), colors.surfaceBackground)
        assertEquals(Color(0xFF1C1916), colors.surfaceCard)
        assertEquals(Color(0xFF2A2520), colors.surfaceControl)
        assertEquals(Color(0xFF3A3530), colors.surfaceBorder)
        assertEquals(Color(0xFF3A2F20), colors.selectionContainer)
    }

    @Test
    fun primary_button_text_and_status_colors_meet_contrast_floor() {
        val colors = OneWakeDefaultColors
        assertTrue(contrast(colors.brand, colors.onBrand) >= PRIMARY_CONTRAST_MIN)
        assertTrue(contrast(colors.safe, colors.surfaceCard) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(colors.warning, colors.surfaceCard) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(colors.textPrimary, colors.surfaceBackground) >= PRIMARY_CONTRAST_MIN)
        assertTrue(contrast(colors.textSecondary, colors.surfaceCard) >= PRIMARY_CONTRAST_MIN)
    }

    @Test
    fun ringing_confirm_boundary_and_status_contrast_meet_spec() {
        val dark = ringingPalette(null)
        assertTrue(contrast(dark.confirmText, dark.confirmFill) >= PRIMARY_CONTRAST_MIN)
        assertTrue(contrast(dark.confirmBoundary, dark.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.safe, dark.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.warning, dark.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.vibrate, dark.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.safe, OneWakeDefaultColors.surfaceCard) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.warning, OneWakeDefaultColors.surfaceCard) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.ringTrack, dark.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(dark.ringProgress, dark.background) >= STATUS_CONTRAST_MIN)

        val light = ringingPalette(1f)
        assertTrue(contrast(light.confirmText, light.confirmFill) >= PRIMARY_CONTRAST_MIN)
        assertTrue(contrast(light.confirmBoundary, light.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(light.safe, light.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(light.warning, light.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(light.vibrate, light.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(light.ringTrack, light.background) >= STATUS_CONTRAST_MIN)
        assertTrue(contrast(light.ringProgress, light.background) >= STATUS_CONTRAST_MIN)
    }

    @Test
    fun fallback_breath_min_alpha_keeps_warning_contrast_above_status_floor() {
        val darkBackground = OneWakeDefaultColors.surfaceBackground
        val darkBreath = blend(OneWakeDefaultColors.warning, darkBackground, OneWakeMotion.FALLBACK_BREATH_MIN_ALPHA)
        assertTrue(contrast(darkBreath, darkBackground) >= STATUS_CONTRAST_MIN)
        val cardBreath = blend(OneWakeDefaultColors.warning, OneWakeDefaultColors.surfaceCard, OneWakeMotion.FALLBACK_BREATH_MIN_ALPHA)
        assertTrue(contrast(cardBreath, OneWakeDefaultColors.surfaceCard) >= STATUS_CONTRAST_MIN)
        val light = ringingPalette(1f)
        val lightBreath = blend(light.warning, light.background, OneWakeMotion.FALLBACK_BREATH_MIN_ALPHA)
        assertTrue(contrast(lightBreath, light.background) >= STATUS_CONTRAST_MIN)
    }

    @Test
    fun light_wake_background_and_text_contrast_meet_spec() {
        assertEquals(Color(0xFF12100E), lightBackgroundColor(0f))
        listOf(0f, 1f).forEach { progress ->
            val background = lightBackgroundColor(progress)
            assertTrue(contrast(lightContentColor(progress), background) >= PRIMARY_CONTRAST_MIN)
            assertTrue(contrast(lightSecondaryColor(progress), background) >= PRIMARY_CONTRAST_MIN)
        }
    }

    @Test
    fun dimmed_disabled_card_switch_off_state_stays_visible() {
        val colors = OneWakeDefaultColors
        val pageBackground = colors.surfaceBackground
        val dimmedCard = blend(colors.surfaceCard, pageBackground, DISABLED_CARD_ALPHA)
        val offThumb = blend(colors.textPrimary, pageBackground, DISABLED_CARD_ALPHA)
        val offBorder = blend(colors.textSecondary, pageBackground, DISABLED_CARD_ALPHA)
        val offTrack = blend(colors.textTertiary, pageBackground, DISABLED_CARD_ALPHA)
        assertTrue("关闭态滑块对比度不足：${contrast(offThumb, dimmedCard)}", contrast(offThumb, dimmedCard) >= STATUS_CONTRAST_MIN)
        assertTrue("关闭态描边对比度不足：${contrast(offBorder, dimmedCard)}", contrast(offBorder, dimmedCard) >= 2.0)
        assertTrue("关闭态轨道对比度不足：${contrast(offTrack, dimmedCard)}", contrast(offTrack, dimmedCard) >= 1.5)
    }

    @Test
    fun motion_tokens_match_spec() {
        assertEquals(300, OneWakeMotion.PAGE_TRANSITION_MILLIS)
        assertEquals(100, OneWakeMotion.PRESS_MILLIS)
        assertEquals(0.98f, OneWakeMotion.PRESS_SCALE, FLOAT_DELTA)
        assertEquals(150, OneWakeMotion.TOGGLE_MILLIS)
        assertEquals(250, OneWakeMotion.BANNER_MILLIS)
        assertEquals(200, OneWakeMotion.RINGING_ENTER_MILLIS)
        assertEquals(1000, OneWakeMotion.HOLD_PROGRESS_MILLIS)
        assertEquals(1200, OneWakeMotion.FALLBACK_BREATH_PERIOD_MILLIS)
    }

    private fun blend(foreground: Color, background: Color, alpha: Float): Color = Color(
        red = foreground.red * alpha + background.red * (1f - alpha),
        green = foreground.green * alpha + background.green * (1f - alpha),
        blue = foreground.blue * alpha + background.blue * (1f - alpha),
        alpha = 1f,
    )

    private fun contrast(first: Color, second: Color): Double {
        val firstLuminance = relativeLuminance(first)
        val secondLuminance = relativeLuminance(second)
        val lighter = maxOf(firstLuminance, secondLuminance)
        val darker = minOf(firstLuminance, secondLuminance)
        return (lighter + LUMINANCE_OFFSET) / (darker + LUMINANCE_OFFSET)
    }

    private fun relativeLuminance(color: Color): Double = RED_WEIGHT * linearize(color.red) +
        GREEN_WEIGHT * linearize(color.green) +
        BLUE_WEIGHT * linearize(color.blue)

    private fun linearize(channel: Float): Double {
        val value = channel.toDouble()
        return if (value <= LINEAR_THRESHOLD) {
            value / LINEAR_DIVISOR
        } else {
            Math.pow((value + GAMMA_OFFSET) / GAMMA_DIVISOR, GAMMA_EXPONENT)
        }
    }

    private companion object {
        const val PRIMARY_CONTRAST_MIN = 4.5
        const val STATUS_CONTRAST_MIN = 3.0
        const val DISABLED_CARD_ALPHA = 0.5f
        const val FLOAT_DELTA = 0.0001f
        const val LUMINANCE_OFFSET = 0.05
        const val RED_WEIGHT = 0.2126
        const val GREEN_WEIGHT = 0.7152
        const val BLUE_WEIGHT = 0.0722
        const val LINEAR_THRESHOLD = 0.04045
        const val LINEAR_DIVISOR = 12.92
        const val GAMMA_OFFSET = 0.055
        const val GAMMA_DIVISOR = 1.055
        const val GAMMA_EXPONENT = 2.4
    }
}
