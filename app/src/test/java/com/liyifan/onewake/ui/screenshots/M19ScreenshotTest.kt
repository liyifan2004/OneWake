// [INPUT]: 依赖 Compose UI Test、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmEditScreen、TrialScreen、EventLogScreen 与样例数据
// [OUTPUT]: 导出 M19ScreenshotTest：记录编辑页（顶/中/底/高级展开/严格静音）、时间对话框、试跑三态（倒计时/试跑中/试跑完成）与事件记录（同秒去重与去 jargon）共 10 张深色截图（m19_*.png）
// [POS]: ui/screenshots 的 M19 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.EventLogScreen
import com.liyifan.onewake.ui.TrialPhase
import com.liyifan.onewake.ui.TrialScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val m19Weekdays = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

private val m19EditAlarm = Alarm(
    id = "m19-a1",
    hour = 7,
    minute = 30,
    days = m19Weekdays,
    enabled = true,
    label = "起床",
    mode = Mode.FALLBACK,
)

private val m19Alarms = listOf(
    m19EditAlarm,
    Alarm(
        id = "m19-a2",
        hour = 8,
        minute = 0,
        days = emptySet(),
        enabled = true,
        label = "开会",
        mode = Mode.CUSTOM,
        deadlineMinutes = 15,
    ),
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M19ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m19_edit_top_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m19_edit_top_dark.png")
    }

    @Test
    fun m19_edit_mid_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = m19EditAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onNodeWithText("高级设置（10 项）").performScrollTo()
        composeRule.onRoot().captureRoboImage("m19_edit_mid_dark.png")
    }

    @Test
    fun m19_edit_bottom_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = m19EditAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onNodeWithText("删除闹钟").performScrollTo()
        composeRule.onRoot().captureRoboImage("m19_edit_bottom_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1600dp-xhdpi")
    fun m19_edit_advanced_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = m19EditAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.onNodeWithText("高级设置（10 项）").performScrollTo()
        composeRule.onRoot().captureRoboImage("m19_edit_advanced_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1200dp-xhdpi")
    fun m19_edit_strict_silent_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.onNodeWithText("严格静音").performScrollTo().performClick()
        composeRule.onNodeWithText("提醒").performScrollTo()
        composeRule.onRoot().captureRoboImage("m19_edit_strict_silent_dark.png")
    }

    @Test
    fun m19_time_dialog_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onNodeWithText("点击修改").performClick()
        composeRule.onNode(isDialog()).captureRoboImage("m19_time_dialog_dark.png")
    }

    @Test
    fun m19_trial_countdown_dark() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.COUNTDOWN,
                    secondsLeft = 10,
                    channel = OutputChannel.NONE,
                    alarm = m19EditAlarm,
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m19_trial_countdown_dark.png")
    }

    @Test
    fun m19_trial_simulating_dark() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.SIMULATING,
                    secondsLeft = 0,
                    channel = OutputChannel.VIBRATE,
                    alarm = m19EditAlarm,
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m19_trial_simulating_dark.png")
    }

    @Test
    fun m19_trial_finished_dark() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.FINISHED,
                    secondsLeft = 0,
                    channel = OutputChannel.NONE,
                    alarm = m19EditAlarm,
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m19_trial_finished_dark.png")
    }

    @Test
    fun m19_event_log_dark() {
        val events = listOf(
            RecordedEvent(1_766_380_800_600L, "SPEAKER_ROUTE_REJECTED", "m19-a1"),
            RecordedEvent(1_766_380_800_100L, "SPEAKER_ROUTE_REJECTED", "m19-a1"),
            RecordedEvent(1_766_380_700_000L, "ARMED", "m19-a1"),
            RecordedEvent(1_766_380_600_800L, "TRIAL_STARTED", "m19-a1"),
            RecordedEvent(1_766_380_600_200L, "TRIAL_ARMED", "m19-a1"),
            RecordedEvent(1_766_380_500_000L, "DEADLINE_ESCALATED", "m19-a1"),
            RecordedEvent(1_766_380_400_000L, "CONFIRMED", "m19-a1"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = m19Alarms, onClear = {})
            }
        }
        composeRule.onRoot().captureRoboImage("m19_event_log_dark.png")
    }
}
