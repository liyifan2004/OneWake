// [INPUT]: 依赖 android.app.Notification/NotificationChannel/NotificationManager、androidx.core.app.NotificationCompat/ContextCompat、R.string、Alarm、OutputChannel、AlarmIntents 与 WakePresentationPolicy/WakePresentationMode
// [OUTPUT]: 提供 NotificationHelper：创建静音通知渠道（响铃、静默响铃状态、断连、软件更新）、按呈现模式构建/更新响铃通知（前台 ongoing 静默默认无动作，响铃页最小化后 includeConfirmAction 保留静默渠道并附加打开响铃页的「我醒了」动作；后台点亮保留 heads-up 兜底全屏通知；熄屏与锁屏全屏通知含「我醒了」动作）、占位前台通知（后台携带 full-screen intent）、自动更新前台/进度通知（独立通知 ID）、POST_NOTIFICATIONS 检查与显示断连提醒通知；全部通知小图标使用 ic_stat_onewake
// [POS]: platform 包的通知封装。所有渠道关闭系统提示音与震动，避免通知本身从扬声器出声；实际输出只由 AlarmOutputController 控制；前台点亮使用低重要度静默渠道避免 heads-up 遮挡页内响铃卡，后台点亮与锁屏保留 full-screen intent 与确认动作；软件更新通知 ID 独立于响铃与断连通知。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.liyifan.onewake.MainActivity
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel

class NotificationHelper(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }
        val ringing = NotificationChannel(
            CHANNEL_RINGING,
            context.getString(R.string.ringing_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val ringingSilent = NotificationChannel(
            CHANNEL_RINGING_SILENT,
            context.getString(R.string.ringing_silent_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val disconnect = NotificationChannel(
            CHANNEL_DISCONNECT,
            context.getString(R.string.disconnect_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val update = NotificationChannel(
            CHANNEL_UPDATE,
            context.getString(R.string.update_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannels(listOf(ringing, ringingSilent, disconnect, update))
    }

    fun canPostNotifications(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun buildPlaceholderRingingNotification(
        presentationMode: WakePresentationMode = WakePresentationMode.BACKGROUND_FULL_SCREEN,
        alarmId: String? = null,
    ): Notification {
        val foreground = WakePresentationPolicy.usesSilentNotification(presentationMode)
        val ringIntent = alarmId?.takeIf { it.isNotBlank() }?.let {
            AlarmIntents.ringActivityPendingIntent(context, it, OutputChannel.NONE.name)
        }
        val builder = NotificationCompat.Builder(context, if (foreground) CHANNEL_RINGING_SILENT else CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_stat_onewake)
            .setContentTitle(context.getString(R.string.ring_notification_title))
            .setContentText(context.getString(R.string.ring_text_none))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
        if (ringIntent != null) {
            builder.setContentIntent(ringIntent)
        }
        if (foreground) {
            builder.setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOnlyAlertOnce(true)
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_MAX)
            if (ringIntent != null) {
                builder.setFullScreenIntent(ringIntent, true)
            }
        }
        return builder.build()
    }

    fun buildRingingNotification(
        alarm: Alarm,
        channel: OutputChannel,
        presentationMode: WakePresentationMode = WakePresentationMode.BACKGROUND_FULL_SCREEN,
        includeConfirmAction: Boolean = false,
    ): Notification {
        val ringIntent = AlarmIntents.ringActivityPendingIntent(context, alarm.id, channel.name)
        val text = context.getString(channelTextRes(channel))
        val foreground = WakePresentationPolicy.usesSilentNotification(presentationMode)
        val builder = NotificationCompat.Builder(context, if (foreground) CHANNEL_RINGING_SILENT else CHANNEL_RINGING)
            .setSmallIcon(R.drawable.ic_stat_onewake)
            .setContentTitle(context.getString(R.string.ring_notification_title))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(ringIntent)
        if (foreground) {
            builder.setPriority(NotificationCompat.PRIORITY_LOW)
                .setSilent(true)
                .setOnlyAlertOnce(true)
            if (includeConfirmAction) {
                builder.addAction(0, context.getString(R.string.action_confirm), ringIntent)
            }
        } else {
            builder.setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(ringIntent, true)
                .addAction(0, context.getString(R.string.action_confirm), ringIntent)
        }
        return builder.build()
    }

    fun updateRingingNotification(
        alarm: Alarm,
        channel: OutputChannel,
        presentationMode: WakePresentationMode = WakePresentationMode.BACKGROUND_FULL_SCREEN,
        includeConfirmAction: Boolean = false,
    ) {
        manager.notify(
            RINGING_NOTIFICATION_ID,
            buildRingingNotification(alarm, channel, presentationMode, includeConfirmAction),
        )
    }

    fun cancelRingingNotification() {
        manager.cancel(RINGING_NOTIFICATION_ID)
    }

    fun showDisconnectAlert(alarm: Alarm) {
        val openIntent = PendingIntent.getActivity(
            context,
            AlarmIntents.REQUEST_CODE_RING_ACTIVITY,
            Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val time = formatTime(alarm.hour, alarm.minute)
        val notification = NotificationCompat.Builder(context, CHANNEL_DISCONNECT)
            .setSmallIcon(R.drawable.ic_stat_onewake)
            .setContentTitle(context.getString(R.string.disconnect_notification_title))
            .setContentText(context.getString(R.string.disconnect_notification_text, time))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        manager.notify(DISCONNECT_NOTIFICATION_ID, notification)
    }

    fun buildUpdateNotification(percent: Int?): Notification {
        val builder = NotificationCompat.Builder(context, CHANNEL_UPDATE)
            .setSmallIcon(R.drawable.ic_stat_onewake)
            .setContentTitle(context.getString(R.string.update_notification_title))
            .setContentText(updateNotificationText(percent))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openHomeIntent())
        if (percent == null) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(PERCENT_MAX, percent.coerceIn(0, PERCENT_MAX), false)
        }
        return builder.build()
    }

    fun updateUpdateNotification(percent: Int?) {
        manager.notify(UPDATE_NOTIFICATION_ID, buildUpdateNotification(percent))
    }

    fun cancelUpdateNotification() {
        manager.cancel(UPDATE_NOTIFICATION_ID)
    }

    private fun updateNotificationText(percent: Int?): String = if (percent == null) {
        context.getString(R.string.update_notification_text_indeterminate)
    } else {
        context.getString(R.string.update_notification_text_progress, percent)
    }

    private fun openHomeIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_CODE_UPDATE_NOTIFICATION,
        Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun channelTextRes(channel: OutputChannel): Int = when (channel) {
        OutputChannel.HEADPHONE -> R.string.ring_text_headphone
        OutputChannel.VIBRATE -> R.string.ring_text_vibrate
        OutputChannel.SPEAKER -> R.string.ring_text_speaker
        OutputChannel.NONE -> R.string.ring_text_none
    }

    private fun formatTime(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

    companion object {
        const val CHANNEL_RINGING = "onewake_ringing"
        const val CHANNEL_RINGING_SILENT = "onewake_ringing_status"
        const val CHANNEL_DISCONNECT = "onewake_disconnect_alert"
        const val CHANNEL_UPDATE = "onewake_update"
        const val RINGING_NOTIFICATION_ID = 1001
        const val DISCONNECT_NOTIFICATION_ID = 1002
        const val UPDATE_NOTIFICATION_ID = 1101
        private const val REQUEST_CODE_UPDATE_NOTIFICATION = 1101
        private const val PERCENT_MAX = 100
    }
}
