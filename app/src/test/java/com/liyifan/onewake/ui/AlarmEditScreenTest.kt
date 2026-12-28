// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmEditScreen 与 core 包 Alarm
// [OUTPUT]: 提供进阶设置、光唤醒（含一行小字提示）、贪睡、断连提醒间隔重复与自定义铃声测试：默认值、开关交互与保存映射
// [POS]: ui 组件测试。验证草稿字段默认值、开关交互与保存映射。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
