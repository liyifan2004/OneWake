// [INPUT]: 依赖 Compose UI Test（createAndroidComposeRule<MainActivity>）、Robolectric、Settings 与 OneWakeApplication
// [OUTPUT]: 提供测试：经设置图标进入权限引导与事件记录、五项权限标题与一行短说明、全屏通知与后台运行分别跳转到对应系统设置页、设置页直达权限与事件且返回回到设置页、GitHub 来源用系统浏览器 ACTION_VIEW 打开
// [POS]: app 测试的权限与设置导航流程测试。验证首页设置入口、设置页直达权限引导与事件记录、系统设置 Intent 与返回栈回到设置页。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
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
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("权限引导").performClick()
        composeRule.waitForIdle()
        val titles = listOf("精确闹钟", "通知", "全屏通知", "蓝牙耳机", "后台运行（电池优化）")
        titles.forEach { title ->
            composeRule.onNodeWithText(title).assertExists()
        }
        listOf("准点响铃", "响铃与提醒", "未授予时锁屏不弹窗", "识别耳机", "允许后台运行，闹钟不被中断").forEach { description ->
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

    @Test
    fun settings_entries_open_events_and_permissions_and_back_returns_to_settings() {
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("诊断").assertExists()
        composeRule.onNodeWithText("事件记录").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("暂无事件记录").assertExists()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("诊断").assertExists()

        composeRule.onNodeWithText("权限引导").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("还差", substring = true).assertExists()

        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertExists()
    }

    @Test
    fun settings_github_source_opens_browser_intent() {
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("GitHub").performScrollTo().performClick()
        val intent = Shadows.shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://github.com/liyifan2004/OneWake", intent.dataString)
    }

    companion object {
        private const val PERMISSION_INDEX_FULLSCREEN = 2
        private const val PERMISSION_INDEX_BATTERY = 3
    }
}
