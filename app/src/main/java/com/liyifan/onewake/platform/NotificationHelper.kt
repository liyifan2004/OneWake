// [INPUT]: 依赖 android.app.Notification/NotificationChannel/NotificationManager、androidx.core.app.NotificationCompat/ContextCompat、R.string、Alarm、OutputChannel 与 AlarmIntents
// [OUTPUT]: 提供 NotificationHelper：创建静音通知渠道（响铃、断连、软件更新）、构建/更新响铃全屏通知、占位前台通知、自动更新前台/进度通知（独立通知 ID）、POST_NOTIFICATIONS 检查与显示断连提醒通知
// [POS]: platform 包的通知封装。所有渠道关闭系统提示音与震动，避免通知本身从扬声器出声；实际输出只由 AlarmOutputController 控制；R14 由 canPostNotifications 决定是否直接拉起响铃页；软件更新通知 ID 独立于响铃与断连通知。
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
        manager.createNotificationChannels(listOf(ringing, disconnect, update))
    }

    fun canPostNotifications(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun buildPlaceholderRingingNotification(): Notification = NotificationCompat.Builder(context, CHANNEL_RINGING)
        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
        .setContentTitle(context.getString(R.string.ring_notification_title))
        .setContentText(context.getString(R.string.ring_text_none))
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setOngoing(true)
        .setAutoCancel(false)
        .build()

    fun buildRingingNotification(alarm: Alarm, channel: OutputChannel): Notification {
        val channelName = channel.name
        val ringIntent = AlarmIntents.ringActivityPendingIntent(context, alarm.id, channelName)
        val text = context.getString(channelTextRes(channel))
        return NotificationCompat.Builder(context, CHANNEL_RINGING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.getString(R.string.ring_notification_title))
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(ringIntent)
            .setFullScreenIntent(ringIntent, true)
            .addAction(0, context.getString(R.string.action_confirm), ringIntent)
            .build()
    }

    fun updateRingingNotification(alarm: Alarm, channel: OutputChannel) {
        manager.notify(RINGING_NOTIFICATION_ID, buildRingingNotification(alarm, channel))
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
            .setSmallIcon(android.R.drawable.stat_sys_warning)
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
            .setSmallIcon(android.R.drawable.stat_sys_download)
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
        const val CHANNEL_DISCONNECT = "onewake_disconnect_alert"
        const val CHANNEL_UPDATE = "onewake_update"
        const val RINGING_NOTIFICATION_ID = 1001
        const val DISCONNECT_NOTIFICATION_ID = 1002
        const val UPDATE_NOTIFICATION_ID = 1101
        private const val REQUEST_CODE_UPDATE_NOTIFICATION = 1101
        private const val PERCENT_MAX = 100
    }
}
