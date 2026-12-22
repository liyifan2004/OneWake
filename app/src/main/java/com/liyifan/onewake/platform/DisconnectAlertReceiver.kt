// [INPUT]: 依赖 appContainer()、AlarmSchedule.isWithinDisconnectAlertWindow、RouteDetector、AlarmScheduler 与 StorageException
// [OUTPUT]: 提供 DisconnectAlertReceiver：收到耳机断开广播后按窗口与防抖为匹配闹钟排期 10 秒复查；恢复连接时取消复查
// [POS]: platform 包的断连提醒入口。以实际路由判定是否连接（E1），只在 [T_start − 窗口, T_start] 内排期复查。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.StorageException

class DisconnectAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = context.appContainer()
        val alarms = try {
            container.alarmRepository.loadAll()
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", detail = error.message.orEmpty())
            return
        }
        if (container.routeDetector.currentRoute() == RouteState.HEADPHONE) {
            alarms.forEach { container.scheduler.cancelDisconnectRecheck(it.id) }
            return
        }
        val nowMillis = System.currentTimeMillis()
        alarms.filter { it.enabled && it.disconnectAlertEnabled }.forEach { alarm ->
            if (AlarmSchedule.isWithinDisconnectAlertWindow(alarm, nowMillis)) {
                val recheckAt = nowMillis + alarm.disconnectAlertDebounceSeconds * MILLIS_PER_SECOND
                container.scheduler.scheduleDisconnectRecheck(alarm, recheckAt)
                container.eventLog.record("DISCONNECT_DETECTED", alarm.id)
            }
        }
    }

    companion object {
        private const val MILLIS_PER_SECOND = 1000L
    }
}
