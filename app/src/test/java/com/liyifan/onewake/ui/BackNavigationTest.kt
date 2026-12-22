// [INPUT]: 依赖 Compose UI Test（createAndroidComposeRule、ComponentActivity）、Robolectric、OneWakeTheme、AlarmEditScreen 与 PermissionGuideScreen
// [OUTPUT]: 提供评审 14 的测试：编辑页与权限引导页系统返回键回到首页
// [POS]: ui 导航测试。通过 Activity 的 onBackPressedDispatcher 触发系统返回，验证 BackHandler 已接管。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BackNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun system_back_on_alarm_edit_returns_home() {
        var backCount = 0
        composeRule.setContent {
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = { backCount++ },
                    onSave = {},
                    onDelete = {},
                )
            }
        }

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(1, backCount)
    }

    @Test
    fun system_back_on_permission_guide_returns_home() {
        var backCount = 0
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(
                    items = emptyList(),
                    onBack = { backCount++ },
                    onAction = {},
                )
            }
        }

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        assertEquals(1, backCount)
    }
}
