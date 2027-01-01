// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmListScreen、RingingScreen、EventLogScreen、RingingAlarmSummary 与 core 包 Alarm/Mode/OutputChannel/RecordedEvent
// [OUTPUT]: 导出 M25ScreenshotTest：记录过期会话丢弃后的首页、时效内恢复的响铃页、多闹钟重叠的响铃页与光唤醒超时退出事件页共 4 张合成截图（m25_*.png）
// [POS]: ui/screenshots 的 M25 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.EventLogScreen
import com.liyifan.onewake.ui.RingingAlarmSummary
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val m25PrimaryAlarm = Alarm(
    id = "m25-a1",
    hour = 7,
    minute = 30,
    days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
    enabled = true,
    label = "起床",
    mode = Mode.FALLBACK,
)

private val m25SecondAlarm = Alarm(
    id = "m25-a2",
    hour = 7,
    minute = 35,
    days = emptySet(),
    enabled = true,
    label = "开会",
    mode = Mode.FALLBACK,
)

private val m25Actions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M25ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m25_home_expired_session_cleared() {
        val alarms = listOf(
            m25PrimaryAlarm,
            Alarm(
                id = "m25-disabled",
                hour = 6,
                minute = 45,
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
                enabled = false,
                label = "晨跑",
                mode = Mode.STRICT_SILENT,
            ),
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = alarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = m25PrimaryAlarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = m25Actions,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m25_home_expired_session_cleared.png")
    }

    @Test
    fun m25_ringing_recovered_in_time() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m25PrimaryAlarm,
                    channel = OutputChannel.SPEAKER,
                    speakerElapsedSeconds = 12,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m25_ringing_recovered_in_time.png")
    }

    @Test
    fun m25_ringing_multi_alarm() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m25PrimaryAlarm,
                    channel = OutputChannel.SPEAKER,
                    speakerElapsedSeconds = 12,
                    onConfirmed = {},
                    onDisarm = {},
                    additionalAlarms = listOf(
                        RingingAlarmSummary(
                            alarm = m25SecondAlarm,
                            channel = OutputChannel.VIBRATE,
                        ),
                    ),
                    onConfirmedAll = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m25_ringing_multi_alarm.png")
    }

    @Test
    fun m25_light_wake_timeout_exit() {
        val base = 1_766_380_800_000L
        val events = listOf(
            RecordedEvent(base + 320_000L, "LIGHT_WAKE_ENDED", m25PrimaryAlarm.id, "超时未响铃"),
            RecordedEvent(base + 20_000L, "LIGHT_WAKE_STARTED", m25PrimaryAlarm.id, "提前 5 分钟"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(
                    events = events,
                    onBack = {},
                    alarms = listOf(m25PrimaryAlarm),
                    onClear = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m25_light_wake_timeout_exit.png")
    }
}
