// [INPUT]: 依赖 android.app.Notification/NotificationChannel/NotificationManager、androidx.core.app.NotificationCompat、R.string、Alarm、AlarmIntents、NotificationHelper 与 WakePresentationPolicy/WakePresentationMode
// [OUTPUT]: 提供 LightWakeNotifier.showLightWakeNotification(alarm, lightStartMillis, lightTotalMillis, presentationMode)：前台写 ongoing 静默无动作通知，后台点亮与熄屏/锁屏写带 full-screen intent 的完整通知
// [POS]: platform 包的光唤醒通知器。与响铃通知共用 RINGING_NOTIFICATION_ID（到达 T_start 由响铃服务接管），由 AlarmTriggerReceiver 在光唤醒触发时调用；后台点亮时与广播入口直拉并存为 heads-up 兜底。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm

class LightWakeNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun showLightWakeNotification(
        alarm: Alarm,
        lightStartMillis: Long,
        lightTotalMillis: Long,
        presentationMode: WakePresentationMode,
    ) {
        manager.notify(
            NotificationHelper.RINGING_NOTIFICATION_ID,
            buildLightWakeNotification(alarm, lightStartMillis, lightTotalMillis, presentationMode),
        )
    }

    private fun buildLightWakeNotification(
        alarm: Alarm,
        lightStartMillis: Long,
        lightTotalMillis: Long,
        presentationMode: WakePresentationMode,
    ): Notification {
        val lightIntent = AlarmIntents.lightWakeActivityPendingIntent(
            context,
            alarm.id,
            lightStartMillis,
            lightTotalMillis,
        )
        val foreground = WakePresentationPolicy.usesSilentNotification(presentationMode)
        val channelId = if (foreground) {
            NotificationHelper.CHANNEL_RINGING_SILENT
        } else {
            NotificationHelper.CHANNEL_RINGING
        }
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_onewake)
            .setContentTitle(context.getString(R.string.light_wake_notification_title))
            .setContentText(context.getString(R.string.light_wake_place_hint))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(lightIntent)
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
}
