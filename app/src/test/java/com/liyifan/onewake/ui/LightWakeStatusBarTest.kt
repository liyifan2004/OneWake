// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme 与 LightWakeStatusBar/LightWakeActiveUi
// [OUTPUT]: 提供紧凑光唤醒状态条测试：剩余分钟文案「光唤醒中 · 还有 N 分钟响铃」、即将响铃文案、停止光唤醒回调与 48dp 热区
// [POS]: ui 组件测试。验证 10-设计改版规格 §18.3 的页内紧凑状态条文案与触达门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class LightWakeStatusBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun shows_remaining_minutes_and_stop_action_with_touch_floor() {
        var stops = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                LightWakeStatusBar(
                    active = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                    onStopLightWake = { stops++ },
                )
            }
        }

        composeRule.onNodeWithText("光唤醒中 · 还有 4 分钟响铃").assertIsDisplayed()
        val stop = composeRule.onNodeWithText("停止光唤醒")
        val bounds = stop.fetchSemanticsNode().boundsInRoot
        assertTrue("停止光唤醒热区不足：$bounds", bounds.height >= 48f * density - 1f && bounds.width >= 48f * density - 1f)
        stop.performClick()
        assertEquals(1, stops)
    }

    @Test
    fun shows_imminent_copy_when_progress_reaches_one() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeStatusBar(
                    active = LightWakeActiveUi(remainingMillis = 0L, progress = 1f),
                    onStopLightWake = {},
                )
            }
        }

        composeRule.onNodeWithText("光唤醒中 · 即将响铃").assertIsDisplayed()
        composeRule.onNodeWithText("停止光唤醒").assertIsDisplayed()
    }
}
