// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmEditScreen 与 core 包 Alarm
// [OUTPUT]: 提供进阶设置与光唤醒测试：「把蓝牙音频设备当作音箱」默认关闭，光唤醒默认关闭且提前量默认 10，切换与提前量选择随保存回传 Alarm
// [POS]: ui 组件测试。验证草稿字段默认值、开关交互与保存映射。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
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
}
