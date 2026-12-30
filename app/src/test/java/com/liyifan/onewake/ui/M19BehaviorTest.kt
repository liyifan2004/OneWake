// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmEditScreen、TrialScreen、EventLogScreen、core 包 Alarm/Mode/OutputChannel/RecordedEvent 与 UiTestSupport
// [OUTPUT]: 提供 M19 行为契约测试：编辑页顶栏固定与 48dp 热区、严格静音模式联动接线、兜底分钟可点行、高级设置并入同卡与 16dp 箭头、时间对话框 12 小时制与按钮颜色、备注文字主色、试跑倒计时单位与说明及安全状态图标、事件术语去 jargon 与同秒合并、全部可点目标 ≥48dp
// [POS]: ui 的 M19 行为测试。覆盖 10-设计改版规格 §15.1 与 §15.2 的可交互行为，与 M19MeasurementsTest 的几何实测互补。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M19BehaviorTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val existingAlarm = Alarm(
        id = "m19-a1",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "",
        mode = Mode.FALLBACK,
    )

    @Test
    fun edit_top_bar_stays_fixed_while_content_scrolls() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existingAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }

        val titleBefore = composeRule.onNodeWithText("编辑闹钟").fetchSemanticsNode().boundsInRoot
        val saveBefore = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        val backBefore = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val header = composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot
        val scroll = composeRule.onNodeWithTag(EDIT_SCROLL_TAG).fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithText("删除闹钟").performScrollTo()

        val titleAfter = composeRule.onNodeWithText("编辑闹钟").fetchSemanticsNode().boundsInRoot
        val saveAfter = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        assertEquals("滚动后顶栏标题不应移动", titleBefore, titleAfter)
        assertEquals("滚动后保存按钮不应移动", saveBefore, saveAfter)
        assertEquals("内容区应从顶栏下方开始", header.bottom, scroll.top, 1f)
        assertTrue("保存右端距应 ≥ 8dp", 400f * density - saveAfter.right >= 8f * density - 1.5f)
        assertTrue("返回热区应 ≥ 48dp", backBefore.height >= 48f * density - 1f && backBefore.width >= 48f * density - 1f)
        assertTrue("保存热区应 ≥ 48dp", saveBefore.height >= 48f * density - 1f)
    }

    @Test
    fun strict_silent_disables_deadline_and_auto_volume_but_keeps_auto_resume() {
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

        composeRule.onNodeWithText("严格静音").performClick()

        composeRule.onNodeWithContentDescription("兜底分钟").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("自动把闹钟音量提高到 60%").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("重连耳机时自动切回").assertIsEnabled()
        composeRule.onAllNodesWithText("严格静音下不生效").assertCountEquals(1)
        composeRule.onAllNodesWithText("严格静音：永不扬声器").assertCountEquals(0)
    }

    @Test
    fun strict_silent_note_lives_in_mode_card_when_advanced_is_collapsed() {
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

        composeRule.onNodeWithText("严格静音下不生效").assertIsDisplayed()
        composeRule.onAllNodesWithText("严格静音下不生效").assertCountEquals(1)
        composeRule.onAllNodesWithText("兜底与安全").assertCountEquals(0)
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h2000dp-xhdpi")
    fun fallback_deadline_row_shows_current_minutes_and_enters_custom() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existingAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }

        composeRule.onNodeWithText("兜底分钟").assertIsDisplayed()
        composeRule.onNodeWithText("10 分钟").assertIsDisplayed()
        val row = composeRule.onNodeWithText("兜底分钟").fetchSemanticsNode().boundsInRoot
        assertTrue("兜底分钟行热区应 ≥ 48dp", row.height >= 48f * density - 1f)
        composeRule.onNodeWithContentDescription("兜底分钟").assertDoesNotExist()

        composeRule.onNodeWithText("兜底分钟").performClick()

        composeRule.onNodeWithContentDescription("兜底分钟").assertIsEnabled()
        composeRule.onNodeWithText("10 分钟").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h2000dp-xhdpi")
    fun advanced_settings_expand_into_same_card_with_16dp_chevron() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }

        val collapsedChevron = composeRule
            .onNodeWithTag(ADVANCED_CHEVRON_TAG, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals("展开箭头应为 16dp", 16f, collapsedChevron.height / density, 0.5f)
        assertEquals("展开箭头应为 16dp", 16f, collapsedChevron.width / density, 0.5f)

        composeRule.onNodeWithText("高级设置（10 项）").performClick()

        val expandedChevron = composeRule
            .onNodeWithTag(ADVANCED_CHEVRON_TAG, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals(16f, expandedChevron.height / density, 0.5f)

        val headerLeft = composeRule.onNodeWithText("高级设置（10 项）").fetchSemanticsNode().boundsInRoot.left
        val sectionLeft = composeRule.onNodeWithText("兜底与安全").fetchSemanticsNode().boundsInRoot.left
        val reminderLeft = composeRule.onNodeWithText("提醒").fetchSemanticsNode().boundsInRoot.left
        val snoozeLeft = composeRule.onNodeWithText("贪睡").fetchSemanticsNode().boundsInRoot.left
        assertEquals("展开内容应与标题同在一张卡内（同左缘）", headerLeft, sectionLeft, 1f)
        assertEquals(headerLeft, reminderLeft, 1f)
        assertEquals(headerLeft, snoozeLeft, 1f)
        assertEquals("卡片正文左缘应为 32dp", 32f * density, sectionLeft, 1.5f)
    }

    @Test
    fun time_dialog_uses_12_hour_period_and_spec_button_colors() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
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

        val confirm = composeRule.onNodeWithText("确定").fetchSemanticsNode()
        val cancel = composeRule.onNodeWithText("取消").fetchSemanticsNode()
        assertEquals(OneWakeDefaultColors.brand, confirm.textLayoutResult().layoutInput.style.color)
        assertEquals(OneWakeDefaultColors.textSecondary, cancel.textLayoutResult().layoutInput.style.color)
        assertTrue("确定热区应 ≥ 48dp", confirm.boundsInRoot.height >= 48f * density - 1f)
        assertTrue("取消热区应 ≥ 48dp", cancel.boundsInRoot.height >= 48f * density - 1f)
        composeRule.onAllNodesWithText("上午").fetchSemanticsNodes().let { nodes ->
            assertTrue("12 小时制表盘应提供上午/下午切换", nodes.isNotEmpty())
        }
        composeRule.onAllNodesWithText("下午").fetchSemanticsNodes().let { nodes ->
            assertTrue("12 小时制表盘应提供上午/下午切换", nodes.isNotEmpty())
        }
    }

    @Test
    fun filled_remark_uses_primary_color_and_empty_uses_placeholder_color() {
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existingAlarm.copy(label = "晨跑"),
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        val filled = composeRule.onNodeWithText("晨跑").fetchSemanticsNode()
        assertEquals(OneWakeDefaultColors.textPrimary, filled.textLayoutResult().layoutInput.style.color)
    }

    @Test
    fun empty_remark_placeholder_matches_home_default_and_uses_tertiary_color() {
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
        val placeholderNodes = composeRule.onAllNodesWithText("该起床了", useUnmergedTree = true).fetchSemanticsNodes()
        val placeholder = placeholderNodes.firstOrNull { node ->
            runCatching { node.textLayoutResult().layoutInput.style.color }.getOrNull() == OneWakeDefaultColors.textTertiary
        }
        assertTrue("应存在文字弱色占位节点", placeholder != null)
    }

    @Test
    fun trial_countdown_shows_seconds_unit_and_schedule_copy_and_simulating_has_status_icon() {
        composeRule.setContent {
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.COUNTDOWN,
                    secondsLeft = 10,
                    channel = OutputChannel.NONE,
                    alarm = existingAlarm.copy(label = "起床"),
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        composeRule.onNodeWithText("10 秒").assertIsDisplayed()
        composeRule.onNodeWithText("10 秒后自动开始").assertIsDisplayed()
        composeRule.onNodeWithText("结束后自动停止").assertIsDisplayed()
    }

    @Test
    fun trial_simulating_safe_status_has_icon() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.SIMULATING,
                    secondsLeft = 0,
                    channel = OutputChannel.VIBRATE,
                    alarm = existingAlarm.copy(label = "起床"),
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        val icon = composeRule
            .onNodeWithTag(TRIAL_STATUS_ICON_TAG, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals("试跑安全状态图标应为 24dp", 24f, icon.height / density, 0.5f)
        assertEquals(24f, icon.width / density, 0.5f)
    }

    @Test
    fun event_log_removes_jargon_and_merges_same_second_duplicates() {
        val events = listOf(
            RecordedEvent(5_500L, "SPEAKER_ROUTE_REJECTED", "a1"),
            RecordedEvent(5_100L, "SPEAKER_ROUTE_REJECTED", "a1"),
            RecordedEvent(4_500L, "ARMED", "a1"),
            RecordedEvent(3_200L, "TRIAL_ARMED", "a2"),
            RecordedEvent(3_100L, "TRIAL_STARTED", "a2"),
            RecordedEvent(2_000L, "TRIAL_ARMED", "a2"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = listOf(existingAlarm))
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
    fun all_clickable_targets_on_edit_screen_meet_48dp() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existingAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.waitForIdle()
        val root = composeRule.onRoot(useUnmergedTree = true).fetchSemanticsNode()
        val clickables = mutableListOf<SemanticsNode>()
        fun collect(node: SemanticsNode) {
            if (node.config.contains(SemanticsActions.OnClick) && node.boundsInRoot.width > 0f) {
                clickables += node
            }
            node.children.forEach(::collect)
        }
        collect(root)
        assertTrue("编辑页应存在可点目标", clickables.isNotEmpty())
        val minTouch = 48f * density - 1f
        clickables.forEach { node ->
            val bounds = node.boundsInRoot
            assertTrue(
                "可点目标热区不足：$bounds",
                bounds.height >= minTouch && bounds.width >= minTouch,
            )
        }
    }
}
