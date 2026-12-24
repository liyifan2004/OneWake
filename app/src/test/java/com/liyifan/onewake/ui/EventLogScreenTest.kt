// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、EventLogScreen、core 包 Alarm/RecordedEvent
// [OUTPUT]: 提供按闹钟筛选（全部/指定闹钟）与「清空记录」确认对话框回调测试
// [POS]: ui 组件测试。验证事件记录页筛选只显示目标闹钟事件，清空必须经确认。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class EventLogScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val alarms = listOf(
        Alarm(
            id = "a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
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
        ),
    )

    private val events = listOf(
        RecordedEvent(3_000L, "BOOT_RESCHEDULED", null, "系统详情"),
        RecordedEvent(2_000L, "SNOOZED", "a2", "第二条详情"),
        RecordedEvent(1_000L, "CONFIRMED", "a1", "第一条详情"),
    )

    @Test
    fun filtering_by_alarm_shows_only_its_events_and_all_restores() {
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = alarms)
            }
        }

        composeRule.onNodeWithText("第一条详情", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("系统详情", substring = true).assertIsDisplayed()

        composeRule.onNodeWithText("08:00 · 开会").performClick()

        composeRule.onNodeWithText("第二条详情", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("第一条详情", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("系统详情", substring = true).assertDoesNotExist()

        composeRule.onNodeWithText("全部").performClick()
        composeRule.onNodeWithText("第一条详情", substring = true).assertIsDisplayed()
    }

    @Test
    fun clear_requires_confirmation_before_invoking_callback() {
        var clearCount = 0
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(
                    events = events,
                    onBack = {},
                    alarms = alarms,
                    onClear = { clearCount++ },
                )
            }
        }

        composeRule.onNodeWithText("清空记录").performClick()
        assertEquals(0, clearCount)
        composeRule.onNodeWithText("清空事件记录？").assertIsDisplayed()

        composeRule.onNodeWithText("清空").performClick()
        assertEquals(1, clearCount)
    }
}
