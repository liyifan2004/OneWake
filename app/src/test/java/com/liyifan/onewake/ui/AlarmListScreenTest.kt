// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmListScreen、AlarmListActions、BedtimeStatusUi 与 core 包 Alarm/Mode
// [OUTPUT]: 提供损坏恢复测试（存储错误时「重置数据」回调）与首页「正在响铃」卡测试（显示闹钟、语义点击需完整长按 1 秒才确认）
// [POS]: ui 组件测试。验证评审 13 的存储重置入口与首页响铃确认门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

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
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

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
}
