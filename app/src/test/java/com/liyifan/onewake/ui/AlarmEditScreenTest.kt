// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmEditScreen 与 core 包 Alarm
// [OUTPUT]: 提供时间区可点与提示、六组卡片与折叠高级设置（展开内容并入卡片、与卡片正文同左缘）、模式解释、铃声左缘对齐、危险区删除二次确认、48dp 热区、进阶设置、光唤醒（含一行小字提示）、贪睡、断连提醒间隔重复与自定义铃声测试
// [POS]: ui 组件测试。验证草稿字段默认值、开关交互与保存映射。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1600dp-xhdpi")
class AlarmEditScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun bluetooth_as_speaker_defaults_to_false() {
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }

        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertFalse(saved?.bluetoothDevicesAreSpeakers == true)
    }

    @Test
    fun toggling_bluetooth_as_speaker_saves_true() {
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }

        composeRule.onNodeWithContentDescription("把蓝牙音频设备当作音箱").performClick()
        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertTrue(saved?.bluetoothDevicesAreSpeakers == true)
    }

    @Test
    fun light_wake_defaults_to_off_with_ten_minute_lead() {
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertFalse(saved?.lightWakeEnabled == true)
        assertEquals(10, saved?.lightWakeLeadMinutes)
    }

    @Test
    fun toggling_light_wake_and_choosing_lead_saves_values() {
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithContentDescription("开启光唤醒").performClick()
        composeRule.onNodeWithText("提前 15 分钟").performClick()
        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertTrue(saved?.lightWakeEnabled == true)
        assertEquals(15, saved?.lightWakeLeadMinutes)
    }

    @Test
    fun snooze_defaults_to_five_minutes_and_three_rounds() {
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }

        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertEquals(5, saved?.snoozeMinutes)
        assertEquals(3, saved?.snoozeMaxCount)
    }

    @Test
    fun repeat_and_ringtone_defaults_are_off_built_in() {
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }

        composeRule.onNodeWithText("内置渐强音（默认）").assertIsDisplayed()
        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertFalse(saved?.disconnectAlertRepeatEnabled == true)
        assertEquals(5, saved?.disconnectAlertRepeatMinutes)
        assertEquals(null, saved?.ringtoneUri)
    }

    @Test
    fun toggling_disconnect_repeat_saves_enabled_and_existing_ringtone() {
        val customUri = "content://media/internal/audio/media/42"
        val existing = Alarm(
            id = "edit-repeat",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            ringtoneUri = customUri,
        )
        var saved: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existing,
                    onBack = {},
                    onSave = { saved = it },
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }

        composeRule.onNodeWithContentDescription("断连提醒间隔重复").performClick()
        composeRule.onNodeWithText("保存").performClick()

        assertNotNull(saved)
        assertEquals(true, saved?.disconnectAlertRepeatEnabled)
        assertEquals(5, saved?.disconnectAlertRepeatMinutes)
        assertEquals(customUri, saved?.ringtoneUri)
        composeRule.onNodeWithText("恢复内置渐强音").assertIsDisplayed()
    }

    @Test
    fun time_block_hints_tap_opens_picker_and_meets_touch_floor() {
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

        composeRule.onNodeWithText("点击修改").assertIsDisplayed()
        val timeBlock = composeRule.onNodeWithText("07:30").fetchSemanticsNode().boundsInRoot
        assertTrue("时间区高度不足：$timeBlock", timeBlock.height >= 48f * density - 1f)
        composeRule.onNodeWithText("07:30").performClick()
        composeRule.onNodeWithText("确定").assertIsDisplayed()
        composeRule.onNodeWithText("取消").performClick()
    }

    @Test
    fun mode_choice_shows_explanation_matching_selection() {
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

        composeRule.onNodeWithText("到点没确认就外放").assertIsDisplayed()
        composeRule.onNodeWithText("严格静音").performClick()
        composeRule.onNodeWithText("永不用扬声器").assertIsDisplayed()
        composeRule.onNodeWithText("自定义").performClick()
        composeRule.onNodeWithText("自己设兜底和提醒").assertIsDisplayed()
    }

    @Test
    fun six_groups_keep_advanced_collapsed_by_default() {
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

        composeRule.onNodeWithText("时间与重复").assertIsDisplayed()
        composeRule.onNodeWithText("唤醒方式").assertIsDisplayed()
        composeRule.onNodeWithText("高级设置（10 项）").assertIsDisplayed()
        composeRule.onAllNodesWithText("兜底与安全").assertCountEquals(0)
        composeRule.onAllNodesWithText("提醒").assertCountEquals(0)
        composeRule.onAllNodesWithText("贪睡").assertCountEquals(0)

        composeRule.onNodeWithText("高级设置（10 项）").performClick()
        composeRule.onNodeWithText("兜底与安全").assertIsDisplayed()
        composeRule.onNodeWithText("提醒").assertIsDisplayed()
        composeRule.onNodeWithText("贪睡").assertIsDisplayed()

        composeRule.onNodeWithText("高级设置（10 项）").performClick()
        composeRule.onAllNodesWithText("兜底与安全").assertCountEquals(0)
    }

    @Test
    fun delete_alarm_is_in_danger_zone_and_requires_confirmation() {
        val existing = Alarm(
            id = "delete-me",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        var deleted: Alarm? = null
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existing,
                    onBack = {},
                    onSave = {},
                    onDelete = { deleted = it },
                )
            }
        }

        composeRule.onNodeWithText("危险区").assertIsDisplayed()
        composeRule.onNodeWithText("删除闹钟").performClick()
        composeRule.onNodeWithText("删除这个闹钟？").assertIsDisplayed()
        assertEquals(null, deleted)
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(null, deleted)

        composeRule.onNodeWithText("删除闹钟").performClick()
        composeRule.onNodeWithText("删除").performClick()
        assertEquals(existing, deleted)
    }

    @Test
    fun ringtone_value_and_actions_share_left_edge_with_other_wake_controls() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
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

        composeRule.onNodeWithText("自定义").performClick()
        val valueBounds = composeRule.onNodeWithText("内置渐强音（默认）").fetchSemanticsNode().boundsInRoot
        val pickBounds = composeRule.onNodeWithText("选择铃声").fetchSemanticsNode().boundsInRoot
        val valueLeft = valueBounds.left
        val pickLeft = pickBounds.left
        val valueActionGap = pickBounds.top - valueBounds.bottom
        assertTrue(
            "铃声值与动作间距应为 8dp：${valueActionGap / density}dp",
            kotlin.math.abs(valueActionGap - 8f * density) <= 1.5f * density,
        )
        val wakeLeft = composeRule.onNodeWithText("开启光唤醒").fetchSemanticsNode().boundsInRoot.left
        assertEquals(valueLeft, pickLeft)
        assertEquals(valueLeft, wakeLeft)

        val safetyLeft = composeRule.onNodeWithText("兜底分钟").fetchSemanticsNode().boundsInRoot.left
        val reminderLeft = composeRule.onNodeWithText("断连提醒").fetchSemanticsNode().boundsInRoot.left
        composeRule.onNodeWithText("再睡时长（分钟）").performScrollTo()
        val snoozeLeft = composeRule.onNodeWithText("再睡时长（分钟）").fetchSemanticsNode().boundsInRoot.left
        assertEquals(valueLeft, safetyLeft)
        assertEquals(valueLeft, reminderLeft)
        assertEquals(valueLeft, snoozeLeft)

        val timeGroupLeft = composeRule.onNodeWithText("时间与重复").fetchSemanticsNode().boundsInRoot.left
        val wakeGroupLeft = composeRule.onNodeWithText("唤醒方式").fetchSemanticsNode().boundsInRoot.left
        val safetyGroupLeft = composeRule.onNodeWithText("兜底与安全").fetchSemanticsNode().boundsInRoot.left
        assertEquals(timeGroupLeft, wakeGroupLeft)
        assertEquals("高级设置展开内容并入卡片内，与卡片正文同左缘", valueLeft, safetyGroupLeft)
        val timeTextLeft = composeRule.onNodeWithText("07:30").fetchSemanticsNode().boundsInRoot.left
        assertEquals("组标题左缘应与卡片 16dp 左缘对齐", 16f * density, timeGroupLeft, 1.5f)
        assertEquals("组标题左缘应与卡片内容左缘相差 16dp 内边距", timeTextLeft - 16f * density, timeGroupLeft, 1.5f)
        composeRule.onAllNodesWithText("读取失败回退内置音").assertCountEquals(0)
    }

    @Test
    fun ringtone_fallback_hint_is_secondary_and_only_shown_for_custom_ringtone() {
        val existing = Alarm(
            id = "edit-custom-ringtone",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            ringtoneUri = "content://media/internal/audio/media/42",
        )
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = existing,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }

        composeRule.onNodeWithText("读取失败回退内置音").assertExists()
    }

    @Test
    fun snooze_max_label_drops_parentheses_explanation() {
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

        composeRule.onNodeWithText("贪睡次数上限").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("0 = 不显示按钮", substring = true).assertCountEquals(0)
    }

    @Test
    fun clickable_targets_meet_48dp() {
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
        val minTouch = 48f * density - 1f

        listOf("保存", "选择铃声", "每天", "高级设置（10 项）", "严格静音").forEach { label ->
            val bounds = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            assertTrue("$label 热区不足：$bounds", bounds.height >= minTouch && bounds.width >= minTouch)
        }
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)
        val lightWake = composeRule.onNodeWithContentDescription("开启光唤醒").fetchSemanticsNode().boundsInRoot
        assertTrue("光唤醒开关热区不足：$lightWake", lightWake.height >= minTouch && lightWake.width >= minTouch)
    }

    @Test
    fun light_wake_hint_is_one_compact_line() {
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

        composeRule.onNodeWithText("更耗电 · 屏幕需朝上").assertIsDisplayed()
        composeRule.onAllNodesWithText("烧屏", substring = true).assertCountEquals(0)
    }
}
