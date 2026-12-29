// [INPUT]: 依赖 Compose UI Test（createComposeRule、isDialog、onNodeWithText、performClick、performScrollTo）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmListScreen、AlarmEditScreen、EventLogScreen、核心 Alarm/Mode/OutputChannel/RecordedEvent 与样例数据
// [OUTPUT]: 导出 DialogScreenshotTest：记录破坏性操作二次确认弹窗（删除闹钟、停用闹钟、清空记录、重置数据）四张、编辑页选中「严格静音」解释行与首页正在响铃卡兜底外放通道配色两张深色截图
// [POS]: ui/screenshots 的补充证据截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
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
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.EventLogScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val dialogSampleAlarms = listOf(
    Alarm(
        id = "a1",
        hour = 7,
        minute = 30,
        days = setOf(
            DayOfWeek.MONDAY,
            DayOfWeek.TUESDAY,
            DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY,
            DayOfWeek.FRIDAY,
        ),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    ),
    Alarm(
        id = "a2",
        hour = 8,
        minute = 0,
        days = emptySet(),
        enabled = true,
        label = "开会",
        mode = Mode.CUSTOM,
        deadlineMinutes = 0,
    ),
    Alarm(
        id = "a3",
        hour = 6,
        minute = 45,
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        enabled = false,
        label = "晨跑",
        mode = Mode.STRICT_SILENT,
    ),
)

private val dialogNoOpActions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class DialogScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun alarm_list_ringing_speaker_dark() {
        val ringingAlarm = dialogSampleAlarms.first()
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = dialogSampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = ringingAlarm,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                    ),
                    actions = dialogNoOpActions,
                    ringingAlarm = ringingAlarm,
                    ringingChannel = OutputChannel.SPEAKER,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 3,
                    onSnoozeRinging = {},
                    onDisarmRinging = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_ringing_speaker_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1000dp-xhdpi")
    fun alarm_edit_strict_silent_dark() {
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
        composeRule.onNodeWithText("严格静音").performClick()
        composeRule.onNodeWithText("永不用扬声器").assertExists()
        composeRule.onRoot().captureRoboImage("alarm_edit_strict_silent_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h2000dp-xhdpi")
    fun dialog_delete_alarm_dark() {
        val alarm = dialogSampleAlarms.first()
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = alarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        composeRule.onNodeWithText("删除闹钟").performScrollTo().performClick()
        composeRule.onNode(isDialog()).captureRoboImage("dialog_delete_alarm_dark.png")
    }

    @Test
    fun dialog_disarm_alarm_dark() {
        val ringingAlarm = dialogSampleAlarms.first()
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = dialogSampleAlarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = ringingAlarm,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = dialogNoOpActions,
                    ringingAlarm = ringingAlarm,
                    ringingChannel = OutputChannel.HEADPHONE,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 3,
                    onSnoozeRinging = {},
                    onDisarmRinging = {},
                )
            }
        }
        composeRule.onNodeWithText("停用这个闹钟").performClick()
        composeRule.onNode(isDialog()).captureRoboImage("dialog_disarm_alarm_dark.png")
    }

    @Test
    fun dialog_reset_storage_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = emptyList(),
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = null,
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    actions = dialogNoOpActions,
                    storageError = "读取闹钟数据失败，已隔离损坏文件",
                )
            }
        }
        composeRule.onNodeWithText("重置数据").performClick()
        composeRule.onNode(isDialog()).captureRoboImage("dialog_reset_storage_dark.png")
    }

    @Test
    fun dialog_clear_events_dark() {
        val events = listOf(
            RecordedEvent(1_766_380_800_000L, "TRIAL_FINISHED", "a1"),
            RecordedEvent(1_766_380_600_000L, "CONFIRMED", "a1"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = dialogSampleAlarms, onClear = {})
            }
        }
        composeRule.onNodeWithText("清空记录").performClick()
        composeRule.onNode(isDialog()).captureRoboImage("dialog_clear_events_dark.png")
    }
}
