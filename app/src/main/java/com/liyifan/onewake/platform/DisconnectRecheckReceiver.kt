// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/DisconnectAlertPolicy/AlarmSchedule、WakeSessionStore、RouteDetector、Vibrations、NotificationHelper、EventLog、AlarmScheduler、AppContainer 与 appContainer()
// [OUTPUT]: 提供 DisconnectRecheckReceiver：防抖到期后复查窗口与路由，按持久化标记保证同一周期只提醒一次（R4）；开启间隔重复时，到 N 分钟后重新允许提醒直到 T_start 或耳机重连
// [POS]: platform 包的断连提醒复查端点。由 AlarmScheduler.scheduleDisconnectRecheck 的显式 PendingIntent 触发；已提醒时间戳写入 WakeSessionStore，周期到点后才重置。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.liyifan.onewake.AppContainer
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.engine.EngineEffect
import com.liyifan.onewake.core.engine.EngineEvent
import com.liyifan.onewake.core.engine.SessionState
import com.liyifan.onewake.core.engine.reduce
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.rules.DisconnectAlertPolicy
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.StorageException

class DisconnectRecheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val container = context.appContainer()
        val alarm = loadAlarm(container, alarmId) ?: return
        val nowMillis = System.currentTimeMillis()
        if (!canAlertNow(container, alarm, nowMillis)) {
            return
        }
        val lastAlertAtMillis = container.sessionStore.lastDisconnectAlertAt(alarm.id)
        if (DisconnectAlertPolicy.isSuppressed(lastAlertAtMillis, alarm, nowMillis)) {
            scheduleNextRepeat(container, alarm, lastAlertAtMillis, nowMillis)
            return
        }
        val effects = evaluateEngine(alarm)
        if (!effects.contains(EngineEffect.DisconnectAlert)) {
            return
        }
        container.sessionStore.recordDisconnectAlert(alarmId, nowMillis)
        for (effect in effects) {
            when (effect) {
                EngineEffect.DisconnectAlert -> {
                    Vibrations.vibrateOnce(context)
                    container.notifications.showDisconnectAlert(alarm)
                }
                is EngineEffect.Log -> container.eventLog.record(effect.event.name, alarm.id)
                else -> Unit
            }
        }
        scheduleRepeatAfterAlert(container, alarm, nowMillis)
    }

    private fun loadAlarm(container: AppContainer, alarmId: String): Alarm? = try {
        container.alarmRepository.loadAll().firstOrNull { it.id == alarmId }
    } catch (error: StorageException) {
        container.eventLog.record("STORAGE_ERROR", alarmId, error.message.orEmpty())
        null
    }

    private fun canAlertNow(container: AppContainer, alarm: Alarm, nowMillis: Long): Boolean {
        if (!alarm.enabled || !alarm.disconnectAlertEnabled) {
            return false
        }
        if (container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers) == RouteState.HEADPHONE) {
            return false
        }
        return AlarmSchedule.isWithinDisconnectAlertWindow(alarm, nowMillis)
    }

    private fun scheduleNextRepeat(
        container: AppContainer,
        alarm: Alarm,
        lastAlertAtMillis: Long?,
        nowMillis: Long,
    ) {
        val lastAlert = lastAlertAtMillis ?: return
        val nextAllowed = DisconnectAlertPolicy.nextAllowedAlertMillis(lastAlert, alarm) ?: return
        val nextStart = AlarmSchedule.nextTriggerMillis(alarm, nowMillis)
        if (nextAllowed < nextStart) {
            container.scheduler.scheduleDisconnectRecheck(alarm, nextAllowed)
        }
    }

    private fun scheduleRepeatAfterAlert(container: AppContainer, alarm: Alarm, nowMillis: Long) {
        val nextAllowed = DisconnectAlertPolicy.nextAllowedAlertMillis(nowMillis, alarm) ?: return
        val nextStart = AlarmSchedule.nextTriggerMillis(alarm, nowMillis)
        if (nextAllowed < nextStart) {
            container.scheduler.scheduleDisconnectRecheck(alarm, nextAllowed)
        }
    }

    private fun evaluateEngine(alarm: Alarm): List<EngineEffect> {
        var state = SessionState()
        state = reduce(state, EngineEvent.Arm(alarm)).first
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        return reduce(state, EngineEvent.DisconnectDebounceElapsed).second
    }
}
