// [INPUT]: 依赖 android.Manifest、android.app.Notification/NotificationChannel/NotificationManager、androidx.core.app.NotificationCompat/ContextCompat、R.string、core 包 Alarm 与 LightRamp、AlarmIntents、LightWakeControlIntents 与 WakePresentationPolicy/WakePresentationMode
// [OUTPUT]: 提供 LightWakeNotifier.showLightWakeNotification(alarm, lightStartMillis, lightTotalMillis, presentationMode, nowMillis) 与 buildLightWakeNotification、canPostNotifications()、cancelNotification()：前台写 ongoing 静默无 heads-up 通知，后台点亮与熄屏/锁屏写带 full-screen intent 的完整通知；通知正文显示「光唤醒中 · 还有 N 分钟响铃」或「光唤醒中 · 即将响铃」，并携带「停止光唤醒」动作与回到光唤醒页的内容入口
// [POS]: platform 包的光唤醒通知器。与响铃通知共用 RINGING_NOTIFICATION_ID（到达 T_start 由响铃服务接管），由 LightWakeController 在触发、分钟刷新时调用；前台静默通知仍带停止动作以便从通知栏停止光唤醒。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.rules.LightRamp

class LightWakeNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun canPostNotifications(): Boolean = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun cancelNotification() {
        manager.cancel(NotificationHelper.RINGING_NOTIFICATION_ID)
    }

    fun showLightWakeNotification(
        alarm: Alarm,
        lightStartMillis: Long,
        lightTotalMillis: Long,
        presentationMode: WakePresentationMode,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        manager.notify(
            NotificationHelper.RINGING_NOTIFICATION_ID,
            buildLightWakeNotification(alarm, lightStartMillis, lightTotalMillis, presentationMode, nowMillis),
        )
    }

    fun buildLightWakeNotification(
        alarm: Alarm,
        lightStartMillis: Long,
        lightTotalMillis: Long,
        presentationMode: WakePresentationMode,
        nowMillis: Long = System.currentTimeMillis(),
    ): Notification {
        val lightIntent = AlarmIntents.lightWakeActivityPendingIntent(
            context,
            alarm.id,
            lightStartMillis,
            lightTotalMillis,
        )
        val stopIntent = LightWakeControlIntents.stopPendingIntent(context, alarm.id)
        val foreground = WakePresentationPolicy.usesSilentNotification(presentationMode)
        val channelId = if (foreground) {
            NotificationHelper.CHANNEL_RINGING_SILENT
        } else {
            NotificationHelper.CHANNEL_RINGING
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_onewake)
            .setContentTitle(context.getString(R.string.light_wake_notification_title))
            .setContentText(lightWakeStatusText(context, lightStartMillis, lightTotalMillis, nowMillis))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(lightIntent)
            .addAction(0, context.getString(R.string.light_wake_stop), stopIntent)
        if (foreground) {
            builder.setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOnlyAlertOnce(true)
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(lightIntent, true)
        }
        return builder.build()
    }

    private fun lightWakeStatusText(
        context: Context,
        lightStartMillis: Long,
        lightTotalMillis: Long,
        nowMillis: Long,
    ): String {
        val remaining = lightStartMillis + lightTotalMillis - nowMillis
        val progress = LightRamp.progress((nowMillis - lightStartMillis).coerceAtLeast(0L), lightTotalMillis)
        return if (progress >= 1f || remaining <= 0L) {
            context.getString(R.string.light_wake_active_imminent)
        } else {
            context.getString(R.string.light_wake_active_remaining, LightRamp.remainingMinutes(remaining))
        }
    }
}
