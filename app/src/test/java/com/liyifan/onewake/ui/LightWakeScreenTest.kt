// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、LightWakeScreen、lightBackgroundColor/lumen 与 core 包 Alarm/Mode
// [OUTPUT]: 提供光唤醒页浅色暖白背景（#EADBC6→#FFF1DC，全程浅色）、深色文字对比度 ≥ 4.5:1、「回到闹钟」入口、阶段标识与剩余时间（「还有 N 分钟响铃」/「即将响铃」）、屏幕朝上提示图标行、长按 1 秒「停止光唤醒」含语义门槛与 48dp 热区测试
// [POS]: ui 组件测试。验证 10-设计改版规格 §5.3 的光唤醒页信息结构与低权重出口门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class LightWakeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleAlarm(): Alarm = Alarm(
        id = "a1",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    @Test
    fun background_is_light_warm_white_throughout() {
        assertEquals(Color(0xFFEADBC6), lightBackgroundColor(0f))
        assertEquals(Color(0xFFFFF1DC), lightBackgroundColor(1f))
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { progress ->
            val background = lightBackgroundColor(progress)
            assertTrue("光唤醒页必须为浅色背景：progress=$progress", background.luminance() >= 0.5f)
            assertTrue("主文字对比度不足：progress=$progress", contrast(lightContentColor(), background) >= 4.5)
            assertTrue("次级文字对比度不足：progress=$progress", contrast(lightSecondaryColor(), background) >= 4.5)
            assertTrue("主文字必须为深色", lightContentColor().luminance() < 0.1f)
        }
    }

    @Test
    fun back_to_alarm_entry_invokes_callback_and_meets_48dp() {
        var backCount = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.2f,
                    alarm = sampleAlarm(),
                    remainingMillis = 480_000L,
                    onStopLight = {},
                    onBackToAlarm = { backCount++ },
                )
            }
        }
        composeRule.onNodeWithText("回到闹钟").assertIsDisplayed().performClick()
        assertEquals(1, backCount)
        val bounds = composeRule.onNodeWithText("回到闹钟").fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f
        assertTrue("回到闹钟热区不足：$bounds", bounds.width >= minTouch && bounds.height >= minTouch)
    }

    @Test
    fun brightness_failure_is_shown_honestly() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.4f,
                    alarm = sampleAlarm(),
                    remainingMillis = 360_000L,
                    onStopLight = {},
                    brightnessFailed = true,
                )
            }
        }
        composeRule.onNodeWithText("未能调高屏幕亮度").assertIsDisplayed()
    }

    @Test
    fun early_stage_shows_stage_label_remaining_minutes_and_hint() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.02f,
                    alarm = sampleAlarm(),
                    remainingMillis = 588_000L,
                    onStopLight = {},
                )
            }
        }

        composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
        composeRule.onNodeWithText("还有 10 分钟响铃").assertIsDisplayed()
        composeRule.onNodeWithText("请将手机屏幕朝上放置").assertIsDisplayed()
        composeRule.onNodeWithText("停止光唤醒").assertIsDisplayed()
        composeRule.onNodeWithText("即将响铃").assertDoesNotExist()
    }

    @Test
    fun full_brightness_shows_imminent_ringing() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 1f,
                    alarm = sampleAlarm(),
                    remainingMillis = 0L,
                    onStopLight = {},
                )
            }
        }

        composeRule.onNodeWithText("即将响铃").assertIsDisplayed()
        composeRule.onNodeWithText("还有", substring = true).assertDoesNotExist()
    }

    @Test
    fun stop_light_semantic_click_requires_full_one_second_hold() {
        var stopCount = 0
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.2f,
                    alarm = sampleAlarm(),
                    remainingMillis = 480_000L,
                    onStopLight = { stopCount++ },
                )
            }
        }
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("停止光唤醒").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0, stopCount)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(0, stopCount)
        composeRule.mainClock.advanceTimeBy(700)
        assertEquals(1, stopCount)
    }

    @Test
    fun stop_light_target_meets_48dp_touch_floor() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.2f,
                    alarm = sampleAlarm(),
                    remainingMillis = 480_000L,
                    onStopLight = {},
                )
            }
        }
        val bounds = composeRule.onNodeWithContentDescription("停止光唤醒").fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f

        assertTrue("停止光唤醒热区不足：$bounds", bounds.width >= minTouch && bounds.height >= minTouch)
    }

    private fun contrast(first: Color, second: Color): Double {
        val lighter = maxOf(first.luminance().toDouble(), second.luminance().toDouble())
        val darker = minOf(first.luminance().toDouble(), second.luminance().toDouble())
        return (lighter + 0.05) / (darker + 0.05)
    }
}
