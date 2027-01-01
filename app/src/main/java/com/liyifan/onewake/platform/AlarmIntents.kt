// [INPUT]: 依赖 android.content.Intent/PendingIntent 与 android.net.Uri
// [OUTPUT]: 提供闹钟广播/服务/响铃页/光唤醒动作常量（含服务恢复 ACTION_SERVICE_RESUME、全部确认 ACTION_SERVICE_CONFIRM_ALL、响铃页最小化 ACTION_SERVICE_RING_MINIMIZED、闹钟数据变化 ACTION_ALARMS_CHANGED、停止光唤醒、光唤醒分钟刷新）、extra 键（含回到首页 EXTRA_NAVIGATE_HOME）与各类 Intent/PendingIntent 工厂（含分裂响铃服务 Intent 帮手 ringingServiceIntent、回到首页 homeActivityIntent、T_start − L 光唤醒广播入口与全屏/静默通知用 Activity 入口；停止与分钟刷新 PendingIntent 由 LightWakeControlIntents 提供）
// [POS]: platform 包的 Intent 契约中心。调度器、Receiver、服务与 Activity 共用这些名称，避免散落魔法字符串；光唤醒由 AlarmManager 广播到 AlarmTriggerReceiver 统一判定前台直拉或后台全屏通知。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.liyifan.onewake.MainActivity
import com.liyifan.onewake.RingActivity

object AlarmIntents {
    const val ACTION_ALARM_START = "com.liyifan.onewake.action.ALARM_START"
    const val ACTION_ALARM_DEADLINE = "com.liyifan.onewake.action.ALARM_DEADLINE"
    const val ACTION_DISCONNECT_RECHECK = "com.liyifan.onewake.action.DISCONNECT_RECHECK"

    const val ACTION_SERVICE_START = "com.liyifan.onewake.action.SERVICE_START"
    const val ACTION_SERVICE_DEADLINE = "com.liyifan.onewake.action.SERVICE_DEADLINE"
    const val ACTION_SERVICE_CONFIRM = "com.liyifan.onewake.action.SERVICE_CONFIRM"
    const val ACTION_SERVICE_DISARM = "com.liyifan.onewake.action.SERVICE_DISARM"
    const val ACTION_SERVICE_SNOOZE = "com.liyifan.onewake.action.SERVICE_SNOOZE"
    const val ACTION_SERVICE_RESUME = "com.liyifan.onewake.action.SERVICE_RESUME"
    const val ACTION_SERVICE_CONFIRM_ALL = "com.liyifan.onewake.action.SERVICE_CONFIRM_ALL"
    const val ACTION_SERVICE_RING_MINIMIZED = "com.liyifan.onewake.action.SERVICE_RING_MINIMIZED"

    const val ACTION_RING_STATE_CHANGED = "com.liyifan.onewake.action.RING_STATE_CHANGED"
    const val ACTION_ALARMS_CHANGED = "com.liyifan.onewake.action.ALARMS_CHANGED"
    const val ACTION_OPEN_RING = "com.liyifan.onewake.action.OPEN_RING"
    const val ACTION_OPEN_LIGHT_WAKE = "com.liyifan.onewake.action.OPEN_LIGHT_WAKE"
    const val ACTION_STOP_LIGHT_WAKE = "com.liyifan.onewake.action.STOP_LIGHT_WAKE"
    const val ACTION_LIGHT_WAKE_TICK = "com.liyifan.onewake.action.LIGHT_WAKE_TICK"

    const val EXTRA_ALARM_ID = "alarm_id"
    const val EXTRA_CHANNEL = "channel"
    const val EXTRA_RINGING = "ringing"
    const val EXTRA_RINGING_ALARM_IDS = "ringing_alarm_ids"
    const val EXTRA_LIGHT_START_MILLIS = "light_start_millis"
    const val EXTRA_LIGHT_TOTAL_MILLIS = "light_total_millis"
    const val EXTRA_NAVIGATE_HOME = "navigate_home"

    const val REQUEST_CODE_START = 0
    const val REQUEST_CODE_DEADLINE = 1
    const val REQUEST_CODE_RECHECK = 2
    const val REQUEST_CODE_RING_ACTIVITY = 3
    const val REQUEST_CODE_DISARM = 4
    const val REQUEST_CODE_LIGHT_WAKE = 5
    const val REQUEST_CODE_LIGHT_ACTIVITY = 6
    const val REQUEST_CODE_LIGHT_TICK = 7
    const val REQUEST_CODE_LIGHT_STOP = 8

    private const val SCHEME = "onewake"
    private const val HOST = "alarm"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun startPendingIntent(context: Context, alarmId: String): PendingIntent = broadcast(context, REQUEST_CODE_START, ACTION_ALARM_START, alarmId, "start")

    fun deadlinePendingIntent(context: Context, alarmId: String): PendingIntent = broadcast(context, REQUEST_CODE_DEADLINE, ACTION_ALARM_DEADLINE, alarmId, "deadline")

    fun recheckPendingIntent(context: Context, alarmId: String): PendingIntent {
        val intent = Intent(context, DisconnectRecheckReceiver::class.java).apply {
            action = ACTION_DISCONNECT_RECHECK
            data = alarmUri(alarmId, "recheck")
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_RECHECK, intent, FLAGS)
    }

    fun ringActivityIntent(context: Context, alarmId: String, channel: String): Intent = Intent(context, RingActivity::class.java).apply {
        action = ACTION_OPEN_RING
        putExtra(EXTRA_ALARM_ID, alarmId)
        putExtra(EXTRA_CHANNEL, channel)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    fun ringActivityPendingIntent(context: Context, alarmId: String, channel: String): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_CODE_RING_ACTIVITY,
        ringActivityIntent(context, alarmId, channel),
        FLAGS,
    )

    fun homeActivityIntent(context: Context): Intent = Intent(context, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        putExtra(EXTRA_NAVIGATE_HOME, true)
    }

    /** 光唤醒触发：AlarmManager 在 T_start − L 广播到 AlarmTriggerReceiver，统一判定前台直拉或后台全屏通知并记录事件。 */
    fun lightWakePendingIntent(
        context: Context,
        alarmId: String,
        lightStartMillis: Long,
        lightTotalMillis: Long,
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            action = ACTION_OPEN_LIGHT_WAKE
            data = alarmUri(alarmId, "light")
            putExtra(EXTRA_ALARM_ID, alarmId)
            putExtra(EXTRA_LIGHT_START_MILLIS, lightStartMillis)
            putExtra(EXTRA_LIGHT_TOTAL_MILLIS, lightTotalMillis)
        }
        return PendingIntent.getBroadcast(context, REQUEST_CODE_LIGHT_WAKE, intent, FLAGS)
    }

    fun lightWakeActivityIntent(
        context: Context,
        alarmId: String,
        lightStartMillis: Long,
        lightTotalMillis: Long,
    ): Intent = Intent(context, RingActivity::class.java).apply {
        action = ACTION_OPEN_LIGHT_WAKE
        data = alarmUri(alarmId, "light")
        putExtra(EXTRA_ALARM_ID, alarmId)
        putExtra(EXTRA_LIGHT_START_MILLIS, lightStartMillis)
        putExtra(EXTRA_LIGHT_TOTAL_MILLIS, lightTotalMillis)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    fun lightWakeActivityPendingIntent(
        context: Context,
        alarmId: String,
        lightStartMillis: Long,
        lightTotalMillis: Long,
    ): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_CODE_LIGHT_ACTIVITY,
        lightWakeActivityIntent(context, alarmId, lightStartMillis, lightTotalMillis),
        FLAGS,
    )

    fun ringingServicePendingIntent(context: Context, action: String, alarmId: String): PendingIntent {
        val intent = ringingServiceIntent(context, action, alarmId)
        return PendingIntent.getService(context, REQUEST_CODE_DISARM, intent, FLAGS)
    }

    fun ringingServiceIntent(context: Context, action: String, alarmId: String? = null): Intent = Intent(context, AlarmRingingService::class.java).apply {
        this.action = action
        if (alarmId != null) {
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
    }

    private fun broadcast(
        context: Context,
        requestCode: Int,
        action: String,
        alarmId: String,
        kind: String,
    ): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            this.action = action
            data = alarmUri(alarmId, kind)
            putExtra(EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, FLAGS)
    }

    private fun alarmUri(alarmId: String, kind: String): Uri = Uri.Builder().scheme(SCHEME).authority(HOST).appendPath(alarmId).appendPath(kind).build()
}
