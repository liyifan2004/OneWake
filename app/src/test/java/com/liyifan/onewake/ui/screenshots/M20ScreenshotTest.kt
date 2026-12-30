// [INPUT]: 依赖 Compose UI Test、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、RingingScreen、LightWakeScreen、AlarmListScreen 与样例数据
// [OUTPUT]: 导出 M20ScreenshotTest：记录前台响铃页、兜底外放响铃页、光唤醒页、首页响铃态与首页兜底外放态共 5 张深色合成截图（m20_*.png）
// [POS]: ui/screenshots 的 M20 证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.LightWakeScreen
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val m20Alarm = Alarm(
    id = "m20-a1",
    hour = 7,
    minute = 30,
    days = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
    enabled = true,
    label = "起床",
    mode = Mode.FALLBACK,
    snoozeMinutes = 5,
    snoozeMaxCount = 3,
)

private val m20OtherAlarm = Alarm(
    id = "m20-a2",
    hour = 8,
    minute = 0,
    days = emptySet(),
    enabled = true,
    label = "开会",
    mode = Mode.CUSTOM,
)

private val m20NoOpActions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M20ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun m20_ringing_foreground_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m20Alarm,
                    channel = OutputChannel.HEADPHONE,
                    headphoneDeviceName = "AirPods",
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m20_ringing_foreground_dark.png")
    }

    @Test
    fun m20_ringing_speaker_fallback_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = m20Alarm,
                    channel = OutputChannel.SPEAKER,
                    onConfirmed = {},
                    onDisarm = {},
                    snoozeMinutes = 5,
                    snoozeRemaining = 3,
                    canSnooze = true,
                    onSnooze = {},
                    speakerElapsedSeconds = 12,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m20_ringing_speaker_fallback_dark.png")
    }

    @Test
    fun m20_light_wake_dark() {
        composeRule.setContent {
            OneWakeTheme {
                LightWakeScreen(
                    progress = 0.45f,
                    alarm = m20Alarm,
                    remainingMillis = 330_000L,
                    onStopLight = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m20_light_wake_dark.png")
    }

    @Test
    fun m20_home_ringing_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = listOf(m20Alarm, m20OtherAlarm),
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = m20Alarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = m20NoOpActions,
                    ringingAlarm = m20Alarm,
                    ringingChannel = OutputChannel.HEADPHONE,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 3,
                    onSnoozeRinging = {},
                    onDisarmRinging = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m20_home_ringing_dark.png")
    }

    @Test
    fun m20_home_ringing_speaker_fallback_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = listOf(m20Alarm, m20OtherAlarm),
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = m20Alarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                    ),
                    actions = m20NoOpActions,
                    ringingAlarm = m20Alarm,
                    ringingChannel = OutputChannel.SPEAKER,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 3,
                    onSnoozeRinging = {},
                    onDisarmRinging = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("m20_home_ringing_speaker_fallback_dark.png")
    }
}
