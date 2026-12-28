// [INPUT]: 依赖 Compose UI Test（createAndroidComposeRule<MainActivity>）、Robolectric、Settings 与 OneWakeApplication
// [OUTPUT]: 提供评审 16 的测试：权限引导五项标题与一行短说明、全屏通知与后台运行分别跳转到对应系统设置页
// [POS]: app 测试的权限引导流程测试。验证五项权限条目、电池申请 Intent 带包名、全屏通知设置跳转。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.provider.Settings
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PermissionGuideFlowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun permission_guide_lists_five_items_and_launches_requested_settings() {
        composeRule.onNodeWithText("权限").performClick()
        composeRule.waitForIdle()
        val titles = listOf("精确闹钟", "通知", "全屏通知", "蓝牙耳机", "后台运行（电池优化）")
        titles.forEach { title ->
            composeRule.onNodeWithText(title).assertExists()
        }
        listOf("准点响铃", "响铃与提醒", "锁屏弹窗 · 未授予不弹", "识别耳机", "不被系统杀掉").forEach { description ->
            composeRule.onNodeWithText(description).assertExists()
        }
        val actionButtons = composeRule.onAllNodesWithText("去设置")

        actionButtons[PERMISSION_INDEX_BATTERY].performScrollTo().performClick()
        val batteryIntent = Shadows.shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, batteryIntent.action)
        assertEquals("package:${composeRule.activity.packageName}", batteryIntent.dataString)

        actionButtons[PERMISSION_INDEX_FULLSCREEN].performScrollTo().performClick()
        val fullScreenIntent = Shadows.shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, fullScreenIntent.action)
        assertEquals("package:${composeRule.activity.packageName}", fullScreenIntent.dataString)
    }

    companion object {
        private const val PERMISSION_INDEX_FULLSCREEN = 2
        private const val PERMISSION_INDEX_BATTERY = 4
    }
}
