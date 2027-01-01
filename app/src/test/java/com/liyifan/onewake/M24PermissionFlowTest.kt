// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、onAllNodesWithText、onNodeWithText、onNodeWithTag）、Robolectric（AndroidJUnit4、@Config、Shadows）、ActivityScenario、MainActivity、appContainer()、NotificationPermissionStatus/readNotificationPermissionStatus/PermissionRequestMemory、NotificationHelper.CHANNEL_RINGING、BedtimeStatusCard.NOTIFICATION_FIX_ACTION_TAG 与 core 包 Alarm/Mode
// [OUTPUT]: 提供 M24 F-05 测试：系统通知总开关关闭与闹钟响铃渠道关闭时权限页显示未授予与「系统通知已关闭」；永久拒绝时「去设置」直达应用通知设置；运行时请求被拒回调立即打开通知设置；蓝牙永久拒绝回退应用详情；关键渠道关闭时首页显示可见告警且修复入口直达通知设置
// [POS]: app 测试的 M24 权限路径与状态真源回归契约。覆盖 10-设计改版规格 §18.2 的通知/蓝牙权限回退与首页告警。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.platform.NotificationHelper
import com.liyifan.onewake.platform.NotificationPermissionStatus
import com.liyifan.onewake.platform.PermissionRequestMemory
import com.liyifan.onewake.platform.readNotificationPermissionStatus
import com.liyifan.onewake.ui.NOTIFICATION_FIX_ACTION_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M24PermissionFlowTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val notificationManager: NotificationManager = application.getSystemService(NotificationManager::class.java)

    private fun disableRingingChannel() {
        notificationManager.deleteNotificationChannel(NotificationHelper.CHANNEL_RINGING)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                NotificationHelper.CHANNEL_RINGING,
                "闹钟响铃",
                NotificationManager.IMPORTANCE_NONE,
            ),
        )
    }

    private fun openPermissionsFromHome() {
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("权限引导").performClick()
        composeRule.waitForIdle()
    }

    private fun assertPermissionPageShowsSystemNotificationsOff() {
        composeRule.onNodeWithText("系统通知已关闭").assertIsDisplayed()
        val notGranted = composeRule.onAllNodesWithText("未授予").fetchSemanticsNodes()
        assertTrue("通知应显示为未授予", notGranted.isNotEmpty())
        val actions = composeRule.onAllNodesWithText("去设置").fetchSemanticsNodes()
        assertTrue("未授予的通知应提供去设置入口", actions.isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("还差", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun system_notification_switch_off_marks_notification_not_granted_on_permission_page() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(notificationManager).setNotificationsEnabled(false)
        assertEquals(
            NotificationPermissionStatus.SYSTEM_DISABLED,
            readNotificationPermissionStatus(application),
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        openPermissionsFromHome()
        assertPermissionPageShowsSystemNotificationsOff()
        scenario.close()
    }

    @Test
    fun ringing_channel_off_marks_notification_not_granted_on_permission_page() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        disableRingingChannel()
        assertEquals(
            NotificationPermissionStatus.RINGING_CHANNEL_DISABLED,
            readNotificationPermissionStatus(application),
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        openPermissionsFromHome()
        assertPermissionPageShowsSystemNotificationsOff()
        scenario.close()
    }

    @Test
    fun permanently_denied_notification_settings_action_opens_app_notification_settings() {
        PermissionRequestMemory(application).markRequested(Manifest.permission.POST_NOTIFICATIONS)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        openPermissionsFromHome()

        composeRule.onAllNodesWithText("去设置")[PERMISSION_INDEX_NOTIFICATION].performScrollTo().performClick()
        scenario.onActivity { activity ->
            val intent = Shadows.shadowOf(activity).nextStartedActivity
            assertNotNull("永久拒绝后点去设置必须跳转系统设置", intent)
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
            assertEquals(activity.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        }
        scenario.close()
    }

    @Test
    fun first_notification_settings_click_requests_runtime_permission_instead_of_jumping() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        openPermissionsFromHome()

        composeRule.onAllNodesWithText("去设置")[PERMISSION_INDEX_NOTIFICATION].performScrollTo().performClick()
        scenario.onActivity { activity ->
            val request = Shadows.shadowOf(activity).lastRequestedPermission
            assertNotNull("首次点击应发起运行时请求", request)
            assertTrue(request.requestedPermissions.contains(Manifest.permission.POST_NOTIFICATIONS))
        }
        scenario.close()
    }

    @Test
    fun denied_runtime_notification_result_immediately_opens_notification_settings() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        scenario.onActivity { activity ->
            @Suppress("DEPRECATION")
            activity.onRequestPermissionsResult(
                MainActivity.REQUEST_CODE_NOTIFICATIONS,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                intArrayOf(PackageManager.PERMISSION_DENIED),
            )
        }
        scenario.onActivity { activity ->
            val intent = Shadows.shadowOf(activity).nextStartedActivity
            assertNotNull("运行时请求被拒后必须立即给出系统设置入口", intent)
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
            assertEquals(activity.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        }
        scenario.close()
    }

    @Test
    fun permanently_denied_bluetooth_falls_back_to_app_details() {
        PermissionRequestMemory(application).markRequested(Manifest.permission.BLUETOOTH_CONNECT)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        openPermissionsFromHome()

        composeRule.onAllNodesWithText("去设置")[PERMISSION_INDEX_BLUETOOTH].performScrollTo().performClick()
        scenario.onActivity { activity ->
            val intent = Shadows.shadowOf(activity).nextStartedActivity
            assertNotNull("蓝牙永久拒绝后必须回退应用详情页", intent)
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
            assertEquals("package:${activity.packageName}", intent.dataString)
        }
        scenario.close()
    }

    @Test
    fun ringing_channel_off_shows_home_warning_with_fix_entry_to_notification_settings() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        disableRingingChannel()
        container.alarmRepository.saveAll(
            listOf(
                Alarm(
                    id = "m24-notify",
                    hour = 7,
                    minute = 30,
                    days = emptySet(),
                    enabled = true,
                    label = "起床",
                    mode = Mode.FALLBACK,
                ),
            ),
        )

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("系统通知已关闭 · 锁屏失效").assertIsDisplayed()
        composeRule.onNodeWithTag(NOTIFICATION_FIX_ACTION_TAG).performClick()
        scenario.onActivity { activity ->
            val intent = Shadows.shadowOf(activity).nextStartedActivity
            assertNotNull("首页修复入口必须跳转通知设置", intent)
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
            assertEquals(activity.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
        }
        scenario.close()
    }

    private companion object {
        const val PERMISSION_INDEX_NOTIFICATION = 1
        const val PERMISSION_INDEX_BLUETOOTH = 4
    }
}
