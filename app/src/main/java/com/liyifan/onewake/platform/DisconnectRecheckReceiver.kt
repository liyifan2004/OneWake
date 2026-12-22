// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/AlarmSchedule、RouteDetector、Vibrations、NotificationHelper、EventLog 与 appContainer()
// [OUTPUT]: 提供 DisconnectRecheckReceiver：防抖到期后复查窗口与路由，仍断开则用引擎 R4 判定并震动一次 + 通知 + 写事件
// [POS]: platform 包的断连提醒复查端点。由 AlarmScheduler.scheduleDisconnectRecheck 的显式 PendingIntent 触发。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.engine.EngineEffect
import com.liyifan.onewake.core.engine.EngineEvent
import com.liyifan.onewake.core.engine.SessionState
import com.liyifan.onewake.core.engine.reduce
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.StorageException

class DisconnectRecheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val container = context.appContainer()
        val alarm = try {
            container.alarmRepository.loadAll().firstOrNull { it.id == alarmId }
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", alarmId, error.message.orEmpty())
            return
        }
        if (alarm == null || !alarm.enabled || !alarm.disconnectAlertEnabled) {
            return
        }
        if (container.routeDetector.currentRoute() == RouteState.HEADPHONE) {
            return
        }
        if (!AlarmSchedule.isWithinDisconnectAlertWindow(alarm, System.currentTimeMillis())) {
            return
        }
        var state = SessionState()
        state = reduce(state, EngineEvent.Arm(alarm)).first
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        val (_, effects) = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        if (effects.contains(EngineEffect.DisconnectAlert)) {
            Vibrations.vibrateOnce(context)
            container.notifications.showDisconnectAlert(alarm)
            container.eventLog.record("DISCONNECT_ALERT", alarm.id)
        }
    }
}
