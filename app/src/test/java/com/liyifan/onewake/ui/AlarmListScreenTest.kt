// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmListScreen、AlarmListActions 与 BedtimeStatusUi
// [OUTPUT]: 提供损坏恢复测试：存储错误时显示「重置数据」入口并回调 onResetStorage
// [POS]: ui 组件测试。验证评审 13 的存储重置入口可点击。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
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
}
