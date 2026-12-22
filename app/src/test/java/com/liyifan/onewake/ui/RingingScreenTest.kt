// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、RingingScreen、WakeConfirmButton、core 包 OutputChannel 与 R6 长按门槛
// [OUTPUT]: 提供评审 11 的测试（无障碍语义 onClick 不能绕过 1 秒长按门槛）与评审 10 的测试（耳机响铃页显示设备名）
// [POS]: ui 组件测试。用受控 Compose 主时钟验证语义确认需停留满 1 秒才触发，并验证通道提示包含设备名。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class RingingScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun r6_semantic_click_requires_full_one_second_hold() {
        var confirmedCount = 0
        composeRule.setContent {
            OneWakeTheme {
                WakeConfirmButton(onConfirmed = { confirmedCount++ })
            }
        }
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("我醒了").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0, confirmedCount)

        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(0, confirmedCount)

        composeRule.mainClock.advanceTimeBy(700)
        assertEquals(1, confirmedCount)
    }

    @Test
    fun headphone_ringing_shows_device_name() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = null,
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                )
            }
        }

        composeRule.onNodeWithText("正在耳机中响铃（AirPods）").assertIsDisplayed()
    }
}
