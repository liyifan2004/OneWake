// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmListScreen、AlarmListActions、BedtimeStatusUi 与 core 包 Alarm/Mode
// [OUTPUT]: 提供损坏恢复测试（存储错误时「重置数据」回调）、首页「正在响铃」卡测试（显示闹钟、语义点击需完整长按 1 秒才确认）、响铃态只保留响铃卡并隐藏状态卡/试跑/新建按钮、响铃卡贪睡与危险二次确认、非响铃滚动到底 FAB 不遮挡最后一张闹钟卡开关与列表卡三行摘要测试
// [POS]: ui 组件测试。验证评审 13 的存储重置入口、首页响铃确认门槛与原子操作、响铃态信息降噪、列表底部留白与减字后的第三行摘要。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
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
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class AlarmListScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun storage_error_shows_reset_action_and_invokes_callback() {
        var resetCount = 0
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = emptyList(),
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = null,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                    ),
                    actions = AlarmListActions(
                        onToggleEnabled = { _, _ -> },
                        onAdd = {},
                        onEdit = {},
                        onOpenPermissions = {},
                        onOpenEvents = {},
                        onStartTrial = {},
                        onResetStorage = { resetCount++ },
                    ),
                    storageError = "读取闹钟数据失败，已隔离损坏文件",
                )
            }
        }

        composeRule.onNodeWithText("重置数据").performClick()

        assertEquals(1, resetCount)
    }

    @Test
    fun ringing_card_confirms_only_after_full_one_second_hold() {
        val ringingAlarm = Alarm(
            id = "a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        var confirmCount = 0
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = listOf(ringingAlarm),
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = ringingAlarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                    ),
                    actions = AlarmListActions(
                        onToggleEnabled = { _, _ -> },
                        onAdd = {},
                        onEdit = {},
                        onOpenPermissions = {},
                        onOpenEvents = {},
                        onStartTrial = {},
                    ),
                    ringingAlarm = ringingAlarm,
                    onConfirmRinging = { confirmCount++ },
                )
            }
        }
        composeRule.onNodeWithText("正在响铃").assertIsDisplayed()
        composeRule.onNodeWithText("07:30 · 起床").assertIsDisplayed()
        composeRule.mainClock.autoAdvance = false

        composeRule.onNodeWithContentDescription("我醒了").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0, confirmCount)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500)
        assertEquals(0, confirmCount)
        composeRule.mainClock.advanceTimeBy(700)
        assertEquals(1, confirmCount)
    }

    @Test
    fun scrolled_to_bottom_last_alarm_switch_is_above_fab() {
        val alarms = listOf(
            Alarm(id = "a1", hour = 7, minute = 30, days = emptySet(), enabled = true, label = "起床", mode = Mode.FALLBACK),
            Alarm(id = "a2", hour = 8, minute = 0, days = emptySet(), enabled = true, label = "开会", mode = Mode.CUSTOM),
            Alarm(id = "a3", hour = 6, minute = 45, days = emptySet(), enabled = true, label = "晨跑", mode = Mode.STRICT_SILENT),
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = alarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarms.first(),
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = AlarmListActions(
                        onToggleEnabled = { _, _ -> },
                        onAdd = {},
                        onEdit = {},
                        onOpenPermissions = {},
                        onOpenEvents = {},
                        onStartTrial = {},
                    ),
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToIndex(2)

        composeRule.onNodeWithText("晨跑").assertIsDisplayed()
        val switches = composeRule.onAllNodesWithContentDescription("启用闹钟")
        val lastSwitch = switches[switches.fetchSemanticsNodes().lastIndex]
        val fab = composeRule.onNodeWithContentDescription("新建闹钟")
        val ruleLine = composeRule.onNodeWithText("仅一次 · 永不外放")
        val lastSwitchBounds = lastSwitch.fetchSemanticsNode().boundsInRoot
        val ruleLineBounds = ruleLine.fetchSemanticsNode().boundsInRoot
        val fabBounds = fab.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "最后一张闹钟卡开关底部 ${lastSwitchBounds.bottom} 必须高于 FAB 顶部 ${fabBounds.top}",
            lastSwitchBounds.bottom <= fabBounds.top,
        )
        assertTrue(
            "最后一张闹钟卡规则行底部 ${ruleLineBounds.bottom} 必须高于 FAB 顶部 ${fabBounds.top}",
            ruleLineBounds.bottom <= fabBounds.top,
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1600dp-xhdpi")
    fun alarm_cards_show_three_line_summary_without_mode_names() {
        val alarms = listOf(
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
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = alarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = alarms.first(),
                        alarmVolumePercent = 80,
                        exactAlarmDegraded = false,
                    ),
                    actions = noOpActions(),
                )
            }
        }

        composeRule.onNodeWithText("工作日 · 7:40 兜底").assertIsDisplayed()
        composeRule.onNodeWithText("仅一次 · 永不外放").assertIsDisplayed()
        composeRule.onNodeWithText("周一三五 · 永不外放").assertIsDisplayed()
        composeRule.onAllNodesWithText("兜底唤醒").assertCountEquals(0)
        composeRule.onAllNodesWithText("严格静音").assertCountEquals(0)
        composeRule.onAllNodesWithText("自定义").assertCountEquals(0)
        composeRule.onAllNodesWithText("有耳机则", substring = true).assertCountEquals(0)
    }

    @Test
    fun ringing_state_hides_status_card_trial_and_fab_and_shows_ring_actions() {
        val ringingAlarm = Alarm(
            id = "a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            snoozeMinutes = 5,
            snoozeMaxCount = 3,
        )
        var snoozeCount = 0
        var disarmCount = 0
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = listOf(ringingAlarm),
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = ringingAlarm,
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                        headphoneDeviceName = "AirPods",
                    ),
                    actions = noOpActions(),
                    ringingAlarm = ringingAlarm,
                    onConfirmRinging = {},
                    ringingSnoozeRemaining = 2,
                    onSnoozeRinging = { snoozeCount++ },
                    onDisarmRinging = { disarmCount++ },
                )
            }
        }

        composeRule.onNodeWithText("正在响铃").assertIsDisplayed()
        composeRule.onNodeWithText("07:30 · 起床").assertIsDisplayed()
        composeRule.onAllNodesWithText("睡前状态").assertCountEquals(0)
        composeRule.onAllNodesWithText("试跑").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("新建闹钟").assertCountEquals(0)
        composeRule.onNodeWithText("再睡 5 分钟（剩 2 次）").performClick()
        assertEquals(1, snoozeCount)

        composeRule.onNodeWithText("停用这个闹钟").performClick()
        assertEquals(0, disarmCount)
        composeRule.onNodeWithText("停用后以后不再响。").assertIsDisplayed()
        composeRule.onNodeWithText("停用").performClick()
        assertEquals(1, disarmCount)
    }

    @Test
    fun ringing_list_scrolls_to_last_alarm_without_pinned_status_card() {
        val alarms = listOf(
            Alarm(id = "a1", hour = 7, minute = 30, days = emptySet(), enabled = true, label = "起床", mode = Mode.FALLBACK),
            Alarm(id = "a2", hour = 8, minute = 0, days = emptySet(), enabled = true, label = "开会", mode = Mode.CUSTOM),
            Alarm(id = "a3", hour = 6, minute = 45, days = emptySet(), enabled = true, label = "晨跑", mode = Mode.STRICT_SILENT),
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmListScreen(
                    alarms = alarms,
                    status = BedtimeStatusUi(
                        headphoneConnected = true,
                        nextAlarm = alarms.first(),
                        alarmVolumePercent = 60,
                        exactAlarmDegraded = false,
                    ),
                    actions = noOpActions(),
                    ringingAlarm = alarms.first(),
                    onConfirmRinging = {},
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToIndex(3)

        composeRule.onNodeWithText("晨跑").assertIsDisplayed()
        composeRule.onAllNodesWithText("睡前状态").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("新建闹钟").assertCountEquals(0)
    }

    private fun noOpActions(): AlarmListActions = AlarmListActions(
        onToggleEnabled = { _, _ -> },
        onAdd = {},
        onEdit = {},
        onOpenPermissions = {},
        onOpenEvents = {},
        onStartTrial = {},
    )
}
