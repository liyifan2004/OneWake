// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、EventLogScreen、core 包 Alarm/RecordedEvent
// [OUTPUT]: 提供按闹钟筛选（全部/指定闹钟）、紧凑行距与术语本地化、事件术语去 jargon（外放失败/闹钟已设定/试跑开始）与同秒重复事件合并、分隔线左缘与行内文字对齐（16dp）、顶栏危险描边「清空记录」热区与确认对话框回调测试
// [POS]: ui 组件测试。验证事件记录页筛选只显示目标闹钟事件，清空必须经确认。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

        composeRule.onAllNodesWithText("08:00 · 开会").onFirst().performClick()

        composeRule.onNodeWithText("第二条详情", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("第一条详情", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("系统详情", substring = true).assertDoesNotExist()

        composeRule.onNodeWithText("全部").performClick()
        composeRule.onNodeWithText("第一条详情", substring = true).assertIsDisplayed()
    }

    @Test
    fun event_rows_are_compact_and_show_time_event_alarm_with_localized_terms() {
        var density = 1f
        val localizedEvents = listOf(
            RecordedEvent(3_000L, "VOLUME_RAISED", "a1", "to=60"),
            RecordedEvent(2_000L, "DEADLINE_ESCALATED", "a1"),
            RecordedEvent(1_000L, "TRIAL_FINISHED", "a2"),
        )
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                EventLogScreen(events = localizedEvents, onBack = {}, alarms = alarms)
            }
        }

        composeRule.onNodeWithText("音量调到 60%").assertIsDisplayed()
        composeRule.onNodeWithText("外放兜底").assertIsDisplayed()
        composeRule.onNodeWithText("试跑结束").assertIsDisplayed()
        composeRule.onAllNodesWithText("07:30 · 起床").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("08:00 · 开会").onFirst().assertIsDisplayed()

        val rowOne = composeRule.onNodeWithText("自动调高音量").fetchSemanticsNode().boundsInRoot
        val rowTwo = composeRule.onNodeWithText("外放兜底").fetchSemanticsNode().boundsInRoot
        val rowPitch = rowTwo.top - rowOne.top
        assertTrue("紧凑行距应 ≤ 64dp：${rowPitch / density}dp", rowPitch <= 64f * density)

        val rowTime = composeRule.onNodeWithText(formatEventTime(3_000L)).fetchSemanticsNode().boundsInRoot
        val divider = composeRule.onAllNodesWithTag(EVENT_DIVIDER_TAG)[0].fetchSemanticsNode().boundsInRoot
        assertEquals("分隔线左缘应与行内时间文字同左缘", rowTime.left, divider.left, 1f)
        assertTrue(
            "行内文字与分隔线左缘应为 16dp：文字 ${rowTime.left / density}dp，分隔线 ${divider.left / density}dp",
            kotlin.math.abs(rowTime.left - 16f * density) <= 1.5f * density,
        )
    }

    @Test
    fun clear_and_back_actions_meet_touch_floor_and_far_chip_scrolls() {
        var density = 1f
        val manyAlarms = alarms + listOf(
            Alarm(id = "a3", hour = 6, minute = 45, days = emptySet(), enabled = true, label = "晨跑", mode = Mode.STRICT_SILENT),
            Alarm(id = "a4", hour = 23, minute = 0, days = emptySet(), enabled = true, label = "早睡", mode = Mode.FALLBACK),
        )
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = manyAlarms, onClear = {})
            }
        }

        val minTouch = 48f * density - 1f
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val clear = composeRule.onNodeWithText("清空记录").fetchSemanticsNode().boundsInRoot
        val allChip = composeRule.onNodeWithText("全部").fetchSemanticsNode().boundsInRoot
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)
        assertTrue("清空记录热区不足：$clear", clear.height >= minTouch)
        assertTrue("筛选芯片热区不足：$allChip", allChip.height >= minTouch)

        composeRule.onNodeWithText("06:45 · 晨跑").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun event_terms_drop_jargon_and_same_second_duplicates_merge() {
        val duplicated = listOf(
            RecordedEvent(5_500L, "SPEAKER_ROUTE_REJECTED", "a1"),
            RecordedEvent(5_100L, "SPEAKER_ROUTE_REJECTED", "a1"),
            RecordedEvent(4_500L, "ARMED", "a1"),
            RecordedEvent(3_200L, "TRIAL_ARMED", "a2"),
            RecordedEvent(3_100L, "TRIAL_STARTED", "a2"),
            RecordedEvent(2_000L, "TRIAL_ARMED", "a2"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = duplicated, onBack = {}, alarms = alarms)
            }
        }

        composeRule.onAllNodesWithText("外放失败").assertCountEquals(1)
        composeRule.onNodeWithText("闹钟已设定").assertIsDisplayed()
        composeRule.onAllNodesWithText("试跑开始").assertCountEquals(2)
        composeRule.onAllNodesWithText("扬声器路由被拒绝").assertCountEquals(0)
        composeRule.onAllNodesWithText("已布防").assertCountEquals(0)
        composeRule.onAllNodesWithText("试跑布防").assertCountEquals(0)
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
