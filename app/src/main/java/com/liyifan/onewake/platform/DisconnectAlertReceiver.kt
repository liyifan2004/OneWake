// [INPUT]: 依赖 Intent.ACTION_HEADSET_PLUG/BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED、appContainer()、AlarmSchedule.isWithinDisconnectAlertWindow、RouteDetector、AlarmScheduler 与 StorageException
// [OUTPUT]: 提供 DisconnectAlertReceiver：仅处理耳机插拔与 A2DP 连接状态广播，按窗口与防抖为匹配闹钟排期复查；已连接耳机的闹钟取消复查
// [POS]: platform 包的断连提醒入口。以实际路由判定是否连接（E1，含蓝牙作音箱开关），只在 [T_start − 窗口, T_start] 内排期复查。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.bluetooth.BluetoothA2dp
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.StorageException

class DisconnectAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in SUPPORTED_ACTIONS) {
            return
        }
        val container = context.appContainer()
        val alarms = try {
            container.alarmRepository.loadAll()
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", detail = error.message.orEmpty())
            return
        }
        val nowMillis = System.currentTimeMillis()
        alarms.forEach { alarm ->
            if (container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers) == RouteState.HEADPHONE) {
                container.scheduler.cancelDisconnectRecheck(alarm.id)
                return@forEach
            }
            if (!alarm.enabled || !alarm.disconnectAlertEnabled) {
                return@forEach
            }
            if (AlarmSchedule.isWithinDisconnectAlertWindow(alarm, nowMillis)) {
                val recheckAt = nowMillis + alarm.disconnectAlertDebounceSeconds * MILLIS_PER_SECOND
                container.scheduler.scheduleDisconnectRecheck(alarm, recheckAt)
                container.eventLog.record("DISCONNECT_DETECTED", alarm.id)
            }
        }
    }

    companion object {
        const val MILLIS_PER_SECOND = 1000L

        val SUPPORTED_ACTIONS: Set<String> = setOf(
            Intent.ACTION_HEADSET_PLUG,
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
        )
    }
}
