// [INPUT]: 依赖 NotificationPermissionPolicy/NotificationPermissionStatus 与 android.app.NotificationManager 渠道重要度常量
// [OUTPUT]: 提供通知权限状态判定测试：Android 13+ 运行时拒绝、Android 12 及以下放行、系统通知总开关关闭、闹钟响铃渠道关闭与渠道缺失视为可用
// [POS]: platform 包权限状态纯判定测试。覆盖 10-设计改版规格 §18.2 的权限状态真源。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.NotificationManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NotificationPermissionPolicyTest {
    @Test
    fun runtime_permission_denied_on_android_13_and_above_is_reported_first() {
        val status = NotificationPermissionPolicy.evaluate(
            sdkInt = 34,
            runtimeGranted = false,
            systemEnabled = true,
            ringingChannelImportance = NotificationManager.IMPORTANCE_HIGH,
        )

        assertEquals(NotificationPermissionStatus.RUNTIME_DENIED, status)
    }

    @Test
    fun android_12_and_below_treats_runtime_permission_as_granted() {
        val status = NotificationPermissionPolicy.evaluate(
            sdkInt = 32,
            runtimeGranted = false,
            systemEnabled = true,
            ringingChannelImportance = NotificationManager.IMPORTANCE_HIGH,
        )

        assertEquals(NotificationPermissionStatus.GRANTED, status)
    }

    @Test
    fun system_notification_switch_off_is_reported_as_system_disabled() {
        val status = NotificationPermissionPolicy.evaluate(
            sdkInt = 34,
            runtimeGranted = true,
            systemEnabled = false,
            ringingChannelImportance = NotificationManager.IMPORTANCE_HIGH,
        )

        assertEquals(NotificationPermissionStatus.SYSTEM_DISABLED, status)
    }

    @Test
    fun system_switch_off_on_android_12_and_below_is_also_reported() {
        val status = NotificationPermissionPolicy.evaluate(
            sdkInt = 30,
            runtimeGranted = true,
            systemEnabled = false,
            ringingChannelImportance = NotificationManager.IMPORTANCE_HIGH,
        )

        assertEquals(NotificationPermissionStatus.SYSTEM_DISABLED, status)
    }

    @Test
    fun disabled_ringing_channel_is_reported_even_when_master_switch_is_on() {
        val status = NotificationPermissionPolicy.evaluate(
            sdkInt = 34,
            runtimeGranted = true,
            systemEnabled = true,
            ringingChannelImportance = NotificationManager.IMPORTANCE_NONE,
        )

        assertEquals(NotificationPermissionStatus.RINGING_CHANNEL_DISABLED, status)
    }

    @Test
    fun missing_channel_or_enabled_channel_is_granted() {
        val missing = NotificationPermissionPolicy.evaluate(
            sdkInt = 34,
            runtimeGranted = true,
            systemEnabled = true,
            ringingChannelImportance = null,
        )
        val enabled = NotificationPermissionPolicy.evaluate(
            sdkInt = 34,
            runtimeGranted = true,
            systemEnabled = true,
            ringingChannelImportance = NotificationManager.IMPORTANCE_HIGH,
        )

        assertEquals(NotificationPermissionStatus.GRANTED, missing)
        assertEquals(NotificationPermissionStatus.GRANTED, enabled)
    }
}
