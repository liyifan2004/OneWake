// [INPUT]: 依赖 Compose UI Test（createComposeRule、onNodeWithText、onNodeWithTag、performSemanticsAction）、Robolectric、OneWakeTheme、RingingStatusBar、RINGING_STATUS_BAR_TAG、core 包 OutputChannel 与 R.string
// [OUTPUT]: 提供紧凑响铃状态条测试：三通道文案「正在响铃 · 耳机 / 只震动 / 正在外放」与未知通道保守文案、长按 1 秒「我醒了」才触发确认、48dp 热区与非按钮说明层级
// [POS]: ui 的 M26 F-07 响铃状态条契约。验证与 M24 光唤醒页内状态条同位置同组件风格的紧凑条及 R6 长按门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class RingingStatusBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun ringing_bar_copy_names_each_channel_state() {
        assertEquals("正在响铃 · 耳机", context.getString(R.string.ringing_bar_headphone))
        assertEquals("正在响铃 · 只震动", context.getString(R.string.ringing_bar_vibrate))
        assertEquals("正在响铃 · 正在外放", context.getString(R.string.ringing_bar_speaker))
        assertEquals("正在响铃 · 无法确认是否外放", context.getString(R.string.ringing_bar_unknown))
    }

    @Test
    fun ringing_bar_shows_channel_status_and_confirm_entry_for_every_channel() {
        var channel by mutableStateOf(OutputChannel.HEADPHONE)
        composeRule.setContent {
            OneWakeTheme {
                RingingStatusBar(channel = channel, onConfirmed = {})
            }
        }
        composeRule.onNodeWithText("正在响铃 · 耳机").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
        composeRule.onNodeWithTag(RINGING_STATUS_BAR_TAG).assertIsDisplayed()

        channel = OutputChannel.VIBRATE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在响铃 · 只震动").assertIsDisplayed()

        channel = OutputChannel.SPEAKER
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在响铃 · 正在外放").assertIsDisplayed()

        channel = OutputChannel.NONE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("正在响铃 · 无法确认是否外放").assertIsDisplayed()
    }

    @Test
    fun ringing_bar_requires_one_second_hold_and_has_48dp_touch_target() {
        var confirmed = false
        composeRule.setContent {
            OneWakeTheme {
                RingingStatusBar(channel = OutputChannel.VIBRATE, onConfirmed = { confirmed = true })
            }
        }
        composeRule.onNodeWithText("正在响铃 · 只震动").assertIsDisplayed()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription("我醒了").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.mainClock.advanceTimeByFrame()
        assertFalse("长按不足 1 秒不得确认", confirmed)

        composeRule.mainClock.advanceTimeBy(700)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue("长按满 1 秒应触发确认", confirmed)

        val density = composeRule.density.density
        val bounds = composeRule.onNodeWithContentDescription("我醒了").fetchSemanticsNode().boundsInRoot
        assertTrue("「我醒了」热区高度应 ≥ 48dp：$bounds", bounds.height >= 48f * density - 1f)
        assertTrue("「我醒了」热区宽度应 ≥ 48dp：$bounds", bounds.width >= 48f * density - 1f)
    }
}
