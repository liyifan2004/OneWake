// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、BedtimeStatusCard、BedtimeStatusUi、core 包 Alarm/Mode 与 R.string
// [OUTPUT]: 提供状态卡测试：无启用闹钟单条提示、单行主信息（07:30 起床、无睡前状态标题与重复行）、单行不换行芯片行、非全宽次按钮试跑回调、耳机设备名芯片、兜底/永不外放芯片、音量调高芯片与未连耳机芯片
// [POS]: ui 组件测试。用 Robolectric 加载真实字符串资源断言状态卡压缩后的单行主信息、芯片行与次按钮形态。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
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
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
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
    fun connected_headphone_shows_one_line_main_info_and_chips() {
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
        composeRule.onAllNodesWithText("07:30 起床").assertCountEquals(1)
        composeRule.onAllNodesWithText("耳机 · AirPods").assertCountEquals(1)
        composeRule.onAllNodesWithText("兜底 7:40").assertCountEquals(1)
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
    fun disconnected_headphone_shows_vibrate_chip_and_volume_ok_chip() {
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
        composeRule.onAllNodesWithText("音量 80% ✓").assertCountEquals(1)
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

    private val weekdays = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )
}
