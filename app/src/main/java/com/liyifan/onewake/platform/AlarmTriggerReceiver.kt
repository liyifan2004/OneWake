// [INPUT]: 依赖 AlarmIntents、appContainer()、AlarmRingingService、WakePresentationPolicy、LightWakeEvents、LightRamp、NotificationHelper、OutputChannel 与 StorageException
// [OUTPUT]: 提供 AlarmTriggerReceiver：收到 T_start / T_deadline 广播后结束同闹钟光唤醒会话并启动响铃前台服务，后台点亮时在广播临时白名单内 best-effort 直接拉起全屏页；收到光唤醒广播后校验时段与闹钟状态、经 LightWakeController 写 LIGHT_WAKE_STARTED 或 LIGHT_WAKE_SKIPPED 事件，同一闹钟同一开始时刻重复广播不重复拉起，按前台点亮直拉 / 后台点亮直拉加横幅兜底 / 熄屏或锁屏全屏通知分支呈现光唤醒；处理通知「停止光唤醒」动作与分钟刷新广播，并在宽限期终点广播兜底写 END_TIMEOUT 超时结束（已响铃写 END_RINGING）
// [POS]: platform 包的闹钟触发入口。由 AlarmScheduler 的显式 PendingIntent 触发，exported=false；光唤醒触发、分钟刷新、宽限超时兜底、通知停止动作与响铃后台点亮直拉由广播进入本入口统一判定；光唤醒页面离开后不再经此入口自动拉起。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.liyifan.onewake.AppContainer
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.storage.StorageException

class AlarmTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AlarmIntents.ACTION_OPEN_LIGHT_WAKE -> handleLightWake(context, intent)
            AlarmIntents.ACTION_STOP_LIGHT_WAKE -> handleStopLightWake(context, intent)
            AlarmIntents.ACTION_LIGHT_WAKE_TICK -> handleLightWakeTick(context)
            else -> handleAlarmTrigger(context, intent)
        }
    }

    private fun handleAlarmTrigger(context: Context, intent: Intent) {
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
        container.lightWake.endForRinging(alarmId)
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = serviceAction
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
        val presentationMode = currentPresentationMode(context, container)
        if (WakePresentationPolicy.attemptsBackgroundDirectLaunch(presentationMode)) {
            context.startActivityBestEffort(
                AlarmIntents.ringActivityIntent(context, alarmId, OutputChannel.NONE.name),
            )
        }
    }

    private fun handleLightWake(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val container = context.appContainer()
        val alarm = loadAlarm(context, alarmId)
        val nowMillis = System.currentTimeMillis()
        val leadMinutes = alarm?.effectiveLightWakeLeadMinutes() ?: 0
        val totalMillis = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 0L)
            .takeIf { it > 0L } ?: (leadMinutes * MILLIS_PER_MINUTE)
        val lightStartMillis = intent.getLongExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, 0L)
            .takeIf { it > 0L } ?: nowMillis
        val skipReason = lightSkipReason(container, alarm, lightStartMillis, totalMillis, nowMillis)
        if (skipReason != null) {
            container.eventLog.record(LightWakeEvents.SKIPPED, alarmId, skipReason)
            return
        }
        val validAlarm = alarm ?: return
        val existing = container.lightWake.activeSession()
        if (existing != null && existing.alarmId == validAlarm.id && existing.lightStartMillis == lightStartMillis) {
            container.lightWake.updateNotification(validAlarm)
            return
        }
        val presentationMode = currentPresentationMode(context, container)
        container.lightWake.start(validAlarm, lightStartMillis, totalMillis)
        val activityIntent = AlarmIntents.lightWakeActivityIntent(
            context,
            validAlarm.id,
            lightStartMillis,
            totalMillis,
        )
        val canPostNotifications = container.notifications.canPostNotifications()
        if (WakePresentationPolicy.attemptsDirectLaunch(presentationMode) || !canPostNotifications) {
            context.startActivityBestEffort(activityIntent)
        }
    }

    private fun lightSkipReason(
        container: AppContainer,
        alarm: Alarm?,
        lightStartMillis: Long,
        totalMillis: Long,
        nowMillis: Long,
    ): String? = when {
        alarm == null || !alarm.enabled -> LightWakeEvents.SKIP_ALARM_DISABLED
        alarm.effectiveLightWakeLeadMinutes() <= 0 -> LightWakeEvents.SKIP_LIGHT_OFF
        nowMillis >= lightStartMillis + totalMillis -> LightWakeEvents.SKIP_WINDOW_PASSED
        container.sessionStore.activeRingingSessions().isNotEmpty() -> LightWakeEvents.SKIP_ALREADY_RINGING
        else -> null
    }

    private fun handleStopLightWake(context: Context, intent: Intent) {
        val container = context.appContainer()
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID)
        container.lightWake.stop(alarmId, LightWakeEvents.END_STOPPED)
    }

    private fun handleLightWakeTick(context: Context) {
        val container = context.appContainer()
        val session = container.lightWake.activeSession() ?: return
        val alarm = loadAlarm(context, session.alarmId)
        if (alarm == null || !alarm.enabled || alarm.effectiveLightWakeLeadMinutes() <= 0) {
            container.lightWake.stop(session.alarmId, LightWakeEvents.END_ALARM_DISABLED)
            return
        }
        val nowMillis = System.currentTimeMillis()
        if (container.sessionStore.activeRingingSessions().any { it.alarmId == session.alarmId }) {
            container.lightWake.stop(session.alarmId, LightWakeEvents.END_RINGING, cancelNotification = false)
            return
        }
        if (LightRamp.isRingTimedOut(nowMillis, session.lightStartMillis, session.lightTotalMillis)) {
            container.lightWake.stop(session.alarmId, LightWakeEvents.END_TIMEOUT)
            return
        }
        container.lightWake.updateNotification(alarm)
    }

    private fun currentPresentationMode(
        context: Context,
        container: AppContainer,
    ): WakePresentationMode = WakePresentationPolicy.decide(
        appInForeground = container.foregroundTracker.isAppInForeground(),
        screenInteractive = context.isScreenInteractive(),
        keyguardLocked = context.isKeyguardLocked(),
    )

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
