// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、TrialScreen、TrialPhase、core 包 Alarm/Mode/OutputChannel
// [OUTPUT]: 提供试跑页倒计时环形进度（数字带「秒」单位与自动开始/停止两行说明）、预测文案（耳机响/只震动）、试跑中安全状态图标、合并重复文案、取消次按钮 48dp、说明非按钮、试跑中仅提供「取消」次按钮（无手动结束按钮）与完成态「返回」次按钮测试
// [POS]: ui 组件测试。验证 10-设计改版规格 §5.9 的试跑文案收敛、预测、自动结束与按钮层级。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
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
class TrialScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val alarm = Alarm(
        id = "trial-a1",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    @Test
    fun countdown_shows_ring_seconds_prediction_and_merged_copy() {
        var exits = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.COUNTDOWN,
                    secondsLeft = 7,
                    channel = OutputChannel.NONE,
                    alarm = alarm,
                    onExit = { exits++ },
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }

        composeRule.onNodeWithText("7 秒").assertIsDisplayed()
        composeRule.onNodeWithText("10 秒后自动开始").assertIsDisplayed()
        composeRule.onNodeWithText("结束后自动停止").assertIsDisplayed()
        composeRule.onNodeWithText("将按：只震动").assertIsDisplayed()
        composeRule.onNodeWithText("07:30 · 起床").assertIsDisplayed()
        composeRule.onAllNodesWithText("10 秒后按当前规则试跑一次").assertCountEquals(0)
        composeRule.onAllNodesWithText("按 07:30 闹钟的当前规则试跑").assertCountEquals(0)
        composeRule.onAllNodesWithText("试跑", substring = true).assertCountEquals(2)

        val cancel = composeRule.onNodeWithText("取消").fetchSemanticsNode().boundsInRoot
        assertTrue("取消次按钮热区不足：$cancel", cancel.height >= 48f * density - 1f)
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, exits)

        val noteNode = composeRule.onNodeWithText("试跑不会外放兜底").fetchSemanticsNode()
        assertFalse("说明不应是按钮", noteNode.config.contains(SemanticsActions.OnClick))
    }

    @Test
    fun countdown_prediction_switches_to_headphone() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.COUNTDOWN,
                    secondsLeft = 10,
                    channel = OutputChannel.NONE,
                    alarm = alarm,
                    onExit = {},
                    predictedChannel = OutputChannel.HEADPHONE,
                )
            }
        }

        composeRule.onNodeWithText("将按：耳机响").assertIsDisplayed()
        composeRule.onAllNodesWithText("将按：只震动").assertCountEquals(0)
    }

    @Test
    fun simulating_state_offers_cancel_instead_of_manual_finish() {
        var exits = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.SIMULATING,
                    secondsLeft = 0,
                    channel = OutputChannel.VIBRATE,
                    alarm = alarm,
                    onExit = { exits++ },
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }

        composeRule.onNodeWithText("试跑中").assertIsDisplayed()
        composeRule.onNodeWithText("只震动，不出声").assertIsDisplayed()
        composeRule.onAllNodesWithText("结束试跑").assertCountEquals(0)
        composeRule.onAllNodesWithText("试跑", substring = true).assertCountEquals(2)
        val cancel = composeRule.onNodeWithText("取消").fetchSemanticsNode().boundsInRoot
        assertTrue("试跑中取消次按钮热区不足：$cancel", cancel.height >= 48f * density - 1f)
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, exits)
    }

    @Test
    fun finished_state_returns_via_secondary_button() {
        var exits = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.FINISHED,
                    secondsLeft = 0,
                    channel = OutputChannel.NONE,
                    alarm = alarm,
                    onExit = { exits++ },
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }

        composeRule.onNodeWithText("试跑完成").assertIsDisplayed()
        val back = composeRule.onNodeWithText("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("返回次按钮热区不足：$back", back.height >= 48f * density - 1f)
        composeRule.onNodeWithText("返回").performClick()
        assertEquals(1, exits)
    }
}
