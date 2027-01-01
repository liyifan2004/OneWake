// [INPUT]: 依赖 android.Manifest、android.app.NotificationManager、android.content.Context/Intent/SharedPreferences、android.content.pm.PackageManager、android.net.Uri、android.os.Build、android.provider.Settings、androidx.core.content.ContextCompat 与 NotificationHelper.CHANNEL_RINGING
// [OUTPUT]: 提供 NotificationPermissionStatus（GRANTED / RUNTIME_DENIED / SYSTEM_DISABLED / RINGING_CHANNEL_DISABLED）、NotificationPermissionPolicy.evaluate 纯判定、readNotificationPermissionStatus(context)、PermissionRequestMemory（记录运行时权限是否曾请求）与 notificationSettingsIntent/appDetailsIntent 意图工厂
// [POS]: platform 包的通知与蓝牙权限状态单一真源。MainActivity 的权限页、首页告警与「去设置」回退统一读取，UI 只消费状态不做系统查询。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

enum class NotificationPermissionStatus {
    GRANTED,
    RUNTIME_DENIED,
    SYSTEM_DISABLED,
    RINGING_CHANNEL_DISABLED,
}

object NotificationPermissionPolicy {
    fun evaluate(
        sdkInt: Int,
        runtimeGranted: Boolean,
        systemEnabled: Boolean,
        ringingChannelImportance: Int?,
    ): NotificationPermissionStatus {
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU && !runtimeGranted) {
            return NotificationPermissionStatus.RUNTIME_DENIED
        }
        if (!systemEnabled) {
            return NotificationPermissionStatus.SYSTEM_DISABLED
        }
        if (ringingChannelImportance != null && ringingChannelImportance == NotificationManager.IMPORTANCE_NONE) {
            return NotificationPermissionStatus.RINGING_CHANNEL_DISABLED
        }
        return NotificationPermissionStatus.GRANTED
    }
}

fun readNotificationPermissionStatus(context: Context): NotificationPermissionStatus {
    val appContext = context.applicationContext
    val runtimeGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    val manager = appContext.getSystemService(NotificationManager::class.java)
    val systemEnabled = manager?.areNotificationsEnabled() ?: true
    val ringingImportance = manager?.getNotificationChannel(NotificationHelper.CHANNEL_RINGING)?.importance
    return NotificationPermissionPolicy.evaluate(
        sdkInt = Build.VERSION.SDK_INT,
        runtimeGranted = runtimeGranted,
        systemEnabled = systemEnabled,
        ringingChannelImportance = ringingImportance,
    )
}

class PermissionRequestMemory(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun hasRequested(permission: String): Boolean = preferences.getBoolean(permission, false)

    fun markRequested(permission: String) {
        preferences.edit().putBoolean(permission, true).apply()
    }

    fun clear() {
        preferences.edit().clear().apply()
    }

    companion object {
        const val PREFERENCES_NAME = "onewake_permission_requests"
    }
}

fun notificationSettingsIntent(context: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

fun appDetailsIntent(context: Context): Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
