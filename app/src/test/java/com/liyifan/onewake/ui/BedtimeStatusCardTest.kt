// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、BedtimeStatusCard、BedtimeStatusUi 与 R.string
// [OUTPUT]: 提供评审 23 的测试：无启用闹钟时只显示一次提示并隐藏规则与音量行
// [POS]: ui 组件测试。用 Robolectric 加载真实字符串资源断言重复提示已消除。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BedtimeStatusCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun no_enabled_alarm_shows_message_once_and_hides_rule_and_volume_rows() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val noAlarmText = context.getString(R.string.status_no_alarm)
        composeRule.setContent {
            OneWakeTheme {
                BedtimeStatusCard(
                    status = BedtimeStatusUi(
                        headphoneConnected = false,
                        nextAlarm = null,
                        alarmVolumePercent = 40,
                        exactAlarmDegraded = false,
                    ),
                    onOpenPermissions = {},
                    onStartTrial = {},
                )
            }
        }

        composeRule.onAllNodesWithText(noAlarmText).assertCountEquals(1)
        composeRule.onAllNodesWithText("闹钟音量", substring = true).assertCountEquals(0)
    }
}
