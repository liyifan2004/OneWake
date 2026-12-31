// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、BedtimeStatusCard、BedtimeStatusUi、core 包 Alarm/Mode 与 R.string、ui/theme 语义色与 UiTestSupport
// [OUTPUT]: 提供状态卡测试：无启用闹钟单条提示、时间（琥珀 40sp）与备注（文字主色）分列、芯片行单行不换行、兜底时刻文字次色、音量芯片无对勾、光唤醒布防芯片、光唤醒进行中状态与「回到光唤醒」「停止光唤醒」入口、兜底/永不外放芯片、耳机设备名芯片、降级提示为次按钮
// [POS]: ui 组件测试。用 Robolectric 加载真实字符串资源断言状态卡的两级时间层级、实时状态芯片与次按钮形态。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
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
class BedtimeStatusCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun no_enabled_alarm_shows_message_once_and_hides_rule_and_volume_rows() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val noAlarmText = context.getString(R.string.status_no_alarm)
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = null,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText(noAlarmText).assertCountEquals(1)
        composeRule.onAllNodesWithText("音量", substring = true).assertCountEquals(0)
    }

    @Test
    fun connected_headphone_shows_time_and_label_separately_with_realtime_chips() {
        val alarm = Alarm(
            id = "named-a1",
            hour = 7,
            minute = 30,
            days = weekdays,
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("睡前状态").assertCountEquals(0)
        composeRule.onAllNodesWithText("工作日").assertCountEquals(0)
        composeRule.onAllNodesWithText("07:30 起床").assertCountEquals(0)
        composeRule.onAllNodesWithText("07:30").assertCountEquals(1)
        composeRule.onAllNodesWithText("起床").assertCountEquals(1)
        val timeNode = composeRule.onNodeWithText("07:30").fetchSemanticsNode()
        val timeLayout = timeNode.textLayoutResult()
        assertEquals(40f, timeLayout.layoutInput.style.fontSize.value, 0.1f)
        assertEquals(OneWakeDefaultColors.brand, timeLayout.layoutInput.style.color)
        val labelLayout = composeRule.onNodeWithText("起床").fetchSemanticsNode().textLayoutResult()
        assertEquals(OneWakeDefaultColors.textPrimary, labelLayout.layoutInput.style.color)

        composeRule.onAllNodesWithText("耳机 · AirPods").assertCountEquals(1)
        composeRule.onAllNodesWithText("兜底 7:40").assertCountEquals(1)
        val fallbackColor = composeRule.onNodeWithText("兜底 7:40").fetchSemanticsNode().textLayoutResult().layoutInput.style.color
        assertEquals(OneWakeDefaultColors.textSecondary, fallbackColor)
        composeRule.onAllNodesWithText("音量 40→60%").assertCountEquals(1)

        val connectionTop = composeRule.onNodeWithText("耳机 · AirPods").fetchSemanticsNode().boundsInRoot.top
        val ruleTop = composeRule.onNodeWithText("兜底 7:40").fetchSemanticsNode().boundsInRoot.top
        val volumeTop = composeRule.onNodeWithText("音量 40→60%").fetchSemanticsNode().boundsInRoot.top
        assertEquals("芯片应保持单行不换行", connectionTop, ruleTop, 1f)
        assertEquals("芯片应保持单行不换行", connectionTop, volumeTop, 1f)
        composeRule.onAllNodesWithText("仍未确认", substring = true).assertCountEquals(0)
    }

    @Test
    fun trial_button_is_secondary_not_full_width_and_invokes_callback() {
        val alarm = Alarm(
            id = "trial-a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        var trialCount = 0
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = { trialCount++ },
                )
            }
        }

        val rootWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
        val trialBounds = composeRule.onNodeWithText("试跑").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "试跑按钮应为非全宽次按钮：宽 ${trialBounds.width}，容器 $rootWidth",
            trialBounds.width < rootWidth * 0.6f,
        )
        composeRule.onNodeWithText("试跑").performClick()
        assertEquals(1, trialCount)
    }

    @Test
    fun disconnected_headphone_shows_vibrate_chip_and_volume_without_check_mark() {
        val alarm = Alarm(
            id = "named-a2",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "",
            mode = Mode.FALLBACK,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("07:30").assertCountEquals(1)
        composeRule.onAllNodesWithText("仅一次").assertCountEquals(0)
        composeRule.onAllNodesWithText("未连耳机 · 只震动").assertCountEquals(1)
        composeRule.onAllNodesWithText("兜底 7:40").assertCountEquals(1)
        composeRule.onAllNodesWithText("音量 80%").assertCountEquals(1)
        composeRule.onAllNodesWithText("音量 80% ✓").assertCountEquals(0)
    }

    @Test
    fun light_wake_armed_alarm_adds_light_wake_status_chip() {
        val alarm = Alarm(
            id = "light-a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            lightWakeEnabled = true,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("光唤醒 · 屏幕需朝上").assertCountEquals(1)
    }

    @Test
    fun light_wake_off_alarm_has_no_light_wake_chip() {
        val alarm = Alarm(
            id = "light-a2",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("光唤醒 · 屏幕需朝上").assertCountEquals(0)
    }

    @Test
    fun strict_silent_alarm_shows_never_external_chip() {
        val alarm = Alarm(
            id = "strict-a1",
            hour = 6,
            minute = 45,
            days = emptySet(),
            enabled = true,
            label = "晨跑",
            mode = Mode.STRICT_SILENT,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("耳机 · AirPods").assertCountEquals(1)
        composeRule.onAllNodesWithText("永不外放").assertCountEquals(1)
        composeRule.onAllNodesWithText("兜底", substring = true).assertCountEquals(0)
    }

    @Test
    fun custom_no_fallback_alarm_uses_never_external_chip() {
        val alarm = Alarm(
            id = "custom-a1",
            hour = 8,
            minute = 0,
            days = emptySet(),
            enabled = true,
            label = "开会",
            mode = Mode.CUSTOM,
            deadlineMinutes = 0,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("永不外放").assertCountEquals(1)
        composeRule.onAllNodesWithText("无兜底", substring = true).assertCountEquals(0)
    }

    @Test
    fun degraded_action_is_secondary_button_with_48dp_target() {
        val alarm = Alarm(
            id = "degraded-a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        var openCount = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = true,
                    ),
                    onOpenPermissions = { openCount++ },
                    onStartTrial = {},
                )
            }
        }

        val bounds = composeRule.onNodeWithText("去开启").fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f
        assertTrue("去开启热区不足：$bounds", bounds.height >= minTouch && bounds.width >= minTouch)
        composeRule.onNodeWithText("去开启").performClick()
        assertEquals(1, openCount)
    }

    @Test
    fun light_wake_active_shows_remaining_and_open_stop_actions() {
        val alarm = Alarm(
            id = "light-active",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            lightWakeEnabled = true,
        )
        var openCount = 0
        var stopCount = 0
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                        lightWakeActive = LightWakeActiveUi(remainingMillis = 240_000L, progress = 0.4f),
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                    onOpenLightWake = { openCount++ },
                    onStopLightWake = { stopCount++ },
                )
            }
        }

        composeRule.onAllNodesWithText("光唤醒中 · 还有 4 分钟响铃").assertCountEquals(1)
        composeRule.onAllNodesWithText("光唤醒 · 屏幕需朝上").assertCountEquals(0)
        composeRule.onNodeWithText("回到光唤醒").performClick()
        composeRule.onNodeWithText("停止光唤醒").performClick()
        assertEquals(1, openCount)
        assertEquals(1, stopCount)
    }

    @Test
    fun light_wake_active_shows_imminent_when_full() {
        val alarm = Alarm(
            id = "light-imminent",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            lightWakeEnabled = true,
        )
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = alarm,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                        lightWakeActive = LightWakeActiveUi(remainingMillis = 0L, progress = 1f),
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText("光唤醒中 · 即将响铃").assertCountEquals(1)
    }

    private val weekdays = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )
}
