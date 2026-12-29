// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、RingingScreen、WakeConfirmButton、core 包 Alarm/DayOfWeek/OutputChannel 与 R6 长按门槛
// [OUTPUT]: 提供无障碍语义 1 秒长按门槛、安全状态三级文案与图标数据、设备名与已外放秒数、备注与重复规则上下文、贪睡按钮「再睡 N 分钟（剩 M 次）」单击/隐藏、危险「停用这个闹钟」二次确认（文案含以后不再响）、亮暗同信息结构与动作区间距/热区测试
// [POS]: ui 组件测试。用受控 Compose 主时钟验证长按确认，并对响铃页最终文案、确认门槛、间距与可点尺寸建立回归保护。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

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
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class RingingScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val weekdays = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )

    private fun sampleAlarm(): Alarm = Alarm(
        id = "a1",
        hour = 7,
        minute = 30,
        days = weekdays,
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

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
    fun headphone_ringing_shows_safe_status_and_device_name() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                )
            }
        }

        composeRule.onNodeWithText("只在耳机里响").assertIsDisplayed()
        composeRule.onNodeWithText("AirPods").assertIsDisplayed()
        composeRule.onNodeWithText("起床").assertIsDisplayed()
        composeRule.onNodeWithText("工作日").assertIsDisplayed()
    }

    @Test
    fun vibrate_ringing_shows_vibrate_status() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.VIBRATE,
                    onConfirmed = {},
                    onDisarm = {},
                )
            }
        }

        composeRule.onNodeWithText("只震动，不出声").assertIsDisplayed()
    }

    @Test
    fun speaker_fallback_shows_warning_status_and_elapsed_seconds() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.SPEAKER,
                    onConfirmed = {},
                    onDisarm = {},
                    speakerElapsedSeconds = 12,
                )
            }
        }

        composeRule.onNodeWithText("正在外放").assertIsDisplayed()
        composeRule.onNodeWithText("已外放 12 秒").assertIsDisplayed()
    }

    @Test
    fun snooze_button_single_click_invokes_on_snooze() {
        var snoozeClicks = 0
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = { snoozeClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("再睡 5 分钟（剩 3 次）").performClick()

        assertEquals(1, snoozeClicks)
    }

    @Test
    fun snooze_button_is_hidden_when_limit_reached_or_disabled() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 0,
                    canSnooze = false,
                    onSnooze = {},
                )
            }
        }

        composeRule.onNodeWithText("再睡 5 分钟（剩 3 次）").assertDoesNotExist()
        composeRule.onNodeWithText("停用这个闹钟").assertIsDisplayed()
    }

    @Test
    fun disarm_requires_second_confirmation_and_warns_never_again() {
        var disarmCount = 0
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = { disarmCount++ },
                )
            }
        }

        composeRule.onNodeWithText("停用这个闹钟").performClick()
        assertEquals(0, disarmCount)
        composeRule.onNodeWithText("停用后以后不再响。").assertIsDisplayed()
        composeRule.onNodeWithText("停用").performClick()
        assertEquals(1, disarmCount)
    }

    @Test
    fun light_background_shares_same_information_structure() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    headphoneDeviceName = "AirPods",
                    lightProgress = 1f,
                    snoozeMinutes = 5,
                    snoozeRemaining = 2,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }

        composeRule.onNodeWithText("只在耳机里响").assertIsDisplayed()
        composeRule.onNodeWithText("工作日").assertIsDisplayed()
        composeRule.onNodeWithText("再睡 5 分钟（剩 2 次）").assertIsDisplayed()
        composeRule.onNodeWithText("停用这个闹钟").assertIsDisplayed()
    }

    @Test
    fun action_tiers_keep_at_least_sixteen_dp_gap_and_touch_targets() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarm(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        val confirm = composeRule.onNodeWithContentDescription("我醒了").fetchSemanticsNode().boundsInRoot
        val hint = composeRule.onNodeWithText("长按 1 秒").fetchSemanticsNode().boundsInRoot
        val snooze = composeRule.onNodeWithText("再睡 5 分钟（剩 3 次）").fetchSemanticsNode().boundsInRoot
        val danger = composeRule.onNodeWithText("停用这个闹钟").fetchSemanticsNode().boundsInRoot
        val minGap = 16f * density - 1f
        val minTouch = 48f * density - 1f

        assertTrue("贪睡按钮上间距不足：${snooze.top - hint.bottom}", snooze.top - hint.bottom >= minGap)
        assertTrue("危险按钮上间距不足：${danger.top - snooze.bottom}", danger.top - snooze.bottom >= minGap)
        assertTrue("我醒了热区不足：$confirm", confirm.width >= minTouch && confirm.height >= minTouch)
        assertTrue("贪睡按钮热区不足：$snooze", snooze.height >= minTouch)
        assertTrue("停用按钮热区不足：$danger", danger.height >= minTouch)
    }
}
