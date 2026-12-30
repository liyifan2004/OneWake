// [INPUT]: 依赖 AlarmIntents、appContainer()、AlarmRingingService、WakePresentationPolicy、LightWakeEvents、NotificationHelper 与 StorageException
// [OUTPUT]: 提供 AlarmTriggerReceiver：收到 T_start / T_deadline 广播后启动响铃前台服务；收到光唤醒广播后校验时段与闹钟状态、写 LIGHT_WAKE_STARTED 或 LIGHT_WAKE_SKIPPED 事件，并按前台直拉 / 后台锁屏全屏通知分支呈现光唤醒
// [POS]: platform 包的闹钟触发入口。由 AlarmScheduler 的显式 PendingIntent 触发，exported=false；光唤醒触发由广播进入本入口统一判定，避免后台 Activity 启动限制。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.storage.StorageException

class AlarmTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AlarmIntents.ACTION_OPEN_LIGHT_WAKE) {
            handleLightWake(context, intent)
            return
        }
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val container = context.appContainer()
        val alarm = loadAlarm(context, alarmId) ?: return
        if (!alarm.enabled) {
            return
        }
        val serviceAction = when (intent.action) {
            AlarmIntents.ACTION_ALARM_START -> AlarmIntents.ACTION_SERVICE_START
            AlarmIntents.ACTION_ALARM_DEADLINE -> AlarmIntents.ACTION_SERVICE_DEADLINE
            else -> return
        }
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = serviceAction
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    private fun handleLightWake(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val container = context.appContainer()
        val alarm = loadAlarm(context, alarmId)
        if (alarm == null || !alarm.enabled) {
            container.eventLog.record(LightWakeEvents.SKIPPED, alarmId, LightWakeEvents.SKIP_ALARM_DISABLED)
            return
        }
        val leadMinutes = alarm.effectiveLightWakeLeadMinutes()
        if (leadMinutes <= 0) {
            container.eventLog.record(LightWakeEvents.SKIPPED, alarm.id, LightWakeEvents.SKIP_LIGHT_OFF)
            return
        }
        val nowMillis = System.currentTimeMillis()
        val totalMillis = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 0L)
            .takeIf { it > 0L } ?: (leadMinutes * MILLIS_PER_MINUTE)
        val lightStartMillis = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, 0L)
            .takeIf { it > 0L } ?: nowMillis
        if (nowMillis >= lightStartMillis + totalMillis) {
            container.eventLog.record(LightWakeEvents.SKIPPED, alarm.id, LightWakeEvents.SKIP_WINDOW_PASSED)
            return
        }
        if (container.sessionStore.activeRingingSession() != null) {
            container.eventLog.record(LightWakeEvents.SKIPPED, alarm.id, LightWakeEvents.SKIP_ALREADY_RINGING)
            return
        }
        val presentationMode = WakePresentationPolicy.decide(
            appInForeground = container.foregroundTracker.isAppInForeground(),
            keyguardLocked = context.isKeyguardLocked(),
        )
        container.eventLog.record(LightWakeEvents.STARTED, alarm.id, LightWakeEvents.startedDetail(leadMinutes))
        val activityIntent = AlarmIntents.lightWakeActivityIntent(
            context,
            alarm.id,
            lightStartMillis,
            totalMillis,
        )
        when {
            presentationMode == WakePresentationMode.FOREGROUND_DIRECT -> {
                container.lightWakeNotifier.showLightWakeNotification(
                    alarm,
                    lightStartMillis,
                    totalMillis,
                    presentationMode,
                )
                context.startActivity(activityIntent)
            }
            container.notifications.canPostNotifications() -> container.lightWakeNotifier.showLightWakeNotification(
                alarm,
                lightStartMillis,
                totalMillis,
                presentationMode,
            )
            else -> context.startActivity(activityIntent)
        }
    }

    private fun loadAlarm(context: Context, alarmId: String): Alarm? {
        val container = context.appContainer()
        return try {
            container.alarmRepository.loadAll().firstOrNull { it.id == alarmId }
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", alarmId, error.message.orEmpty())
            null
        }
    }

    companion object {
        private const val MILLIS_PER_MINUTE = 60_000L
    }
}
