// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmListScreen、AlarmEditScreen、PermissionGuideScreen、RingingScreen 与样例 Alarm
// [OUTPUT]: 导出 ScreenshotTest：记录列表、列表降级提示、新建编辑、编辑进阶展开、权限引导、响铃耳机与响铃扬声器共 7 张深色截图
// [POS]: ui/screenshots 的 Roborazzi 截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.RingingScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class ScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val weekdays = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )

    private val sampleAlarms = listOf(
        Alarm(
            id = "a1",
            hour = 7,
            minute = 30,
            days = weekdays,
            enabled = true,
            label = "起床",
            mode = com.liyifan.onewake.core.model.Mode.FALLBACK,
        ),
        Alarm(
            id = "a2",
            hour = 8,
            minute = 0,
            days = emptySet(),
            enabled = true,
            label = "开会",
            mode = com.liyifan.onewake.core.model.Mode.CUSTOM,
            deadlineMinutes = 0,
        ),
        Alarm(
            id = "a3",
            hour = 6,
            minute = 45,
            days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
            enabled = false,
            label = "晨跑",
            mode = com.liyifan.onewake.core.model.Mode.STRICT_SILENT,
        ),
    )

    @Test
    fun alarm_list_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    exactAlarmDegraded = false,
                    actions = AlarmListActions(
                        onToggleEnabled = { _, _ -> },
                        onAdd = {},
                        onEdit = {},
                        onOpenPermissions = {},
                    ),
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_dark.png")
    }

    @Test
    fun alarm_list_degraded_dark() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = sampleAlarms,
                    exactAlarmDegraded = true,
                    actions = AlarmListActions(
                        onToggleEnabled = { _, _ -> },
                        onAdd = {},
                        onEdit = {},
                        onOpenPermissions = {},
                    ),
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_list_degraded_dark.png")
    }

    @Test
    fun alarm_edit_new_dark() {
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
        composeRule.onRoot().captureRoboImage("alarm_edit_new_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1600dp-xhdpi")
    fun alarm_edit_advanced_dark() {
        val alarm = Alarm(
            id = "a1",
            hour = 7,
            minute = 30,
            days = weekdays,
            enabled = true,
            label = "起床",
            mode = com.liyifan.onewake.core.model.Mode.CUSTOM,
            deadlineMinutes = 15,
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = alarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("alarm_edit_advanced_dark.png")
    }

    @Test
    fun permission_guide_dark() {
        val items = listOf(
            PermissionGuideItem("精确闹钟", "用于准点触发闹钟；未授予时降级为窗口闹钟。", true, "去设置"),
            PermissionGuideItem("通知", "用于响铃全屏通知与断连提醒。", false, "去设置"),
            PermissionGuideItem("蓝牙耳机", "用于识别蓝牙耳机的连接与断开。", true, "去设置"),
            PermissionGuideItem("电池优化白名单", "防止系统在后台杀掉响铃服务。", false, "去设置"),
        )
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(items = items, onBack = {}, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage("permission_guide_dark.png")
    }

    @Test
    fun ringing_headphone_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.HEADPHONE,
                    onConfirmed = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_headphone_dark.png")
    }

    @Test
    fun ringing_speaker_dark() {
        composeRule.setContent {
            OneWakeTheme {
                RingingScreen(
                    alarm = sampleAlarms.first(),
                    channel = OutputChannel.SPEAKER,
                    onConfirmed = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("ringing_speaker_dark.png")
    }
}
