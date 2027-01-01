// [INPUT]: 依赖 core 包 Alarm/AlarmRepository/WakeSessionStore/RingingSession/SessionRecovery/EventLog/StorageException 与 AlarmScheduler
// [OUTPUT]: 提供 RingingSessionRecovery.reconcile：按闹钟时效校验持久化响铃会话，丢弃过期/闹钟缺失或停用的会话并写 SESSION_EXPIRED 事件，仅一次闹钟同步停用并取消调度，返回仍在时效内的会话列表
// [POS]: platform 包的响铃会话恢复守卫。MainActivity 启动与 onResume、BootCompletedReceiver 重排前调用；先于首页渲染丢弃幻影会话，再由调用方对时效内会话发送 ACTION_SERVICE_RESUME 真正恢复响铃；不读写界面状态。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import com.liyifan.onewake.core.engine.SessionRecovery
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.storage.AlarmRepository
import com.liyifan.onewake.core.storage.EventLog
import com.liyifan.onewake.core.storage.RingingSession
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.core.storage.WakeSessionStore

class RingingSessionRecovery(
    private val sessionStore: WakeSessionStore,
    private val alarmRepository: AlarmRepository,
    private val scheduler: AlarmScheduler,
    private val eventLog: EventLog,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    data class Result(
        val activeSessions: List<RingingSession>,
        val expiredAlarmIds: List<String>,
    )

    fun reconcile(): Result {
        val nowMillis = clock()
        val alarms = try {
            alarmRepository.loadAll()
        } catch (error: StorageException) {
            eventLog.record("STORAGE_ERROR", detail = error.message.orEmpty())
            return Result(sessionStore.activeRingingSessions(), emptyList())
        }
        val alarmsById = alarms.associateBy { it.id }
        val active = mutableListOf<RingingSession>()
        val expiredAlarmIds = mutableListOf<String>()
        val disabledOneTimeIds = mutableSetOf<String>()
        for (session in sessionStore.activeRingingSessions()) {
            val alarm = alarmsById[session.alarmId]
            val reason = SessionRecovery.expiryReason(alarm, session.startAtMillis, nowMillis)
            if (reason == null) {
                active += session
                continue
            }
            sessionStore.clearRingingSession(session.alarmId)
            sessionStore.clearSnooze(session.alarmId)
            eventLog.record(SessionRecovery.EVENT_SESSION_EXPIRED, session.alarmId, reason)
            expiredAlarmIds += session.alarmId
            if (alarm != null && alarm.days.isEmpty()) {
                disabledOneTimeIds += alarm.id
            }
        }
        disableExpiredOneTimeAlarms(alarms, disabledOneTimeIds)
        return Result(activeSessions = active, expiredAlarmIds = expiredAlarmIds)
    }

    private fun disableExpiredOneTimeAlarms(alarms: List<Alarm>, disabledIds: Set<String>) {
        if (disabledIds.isEmpty()) {
            return
        }
        val updated = alarms.map { alarm ->
            if (alarm.id in disabledIds) alarm.copy(enabled = false) else alarm
        }
        try {
            alarmRepository.saveAll(updated)
        } catch (error: StorageException) {
            eventLog.record("STORAGE_ERROR", detail = error.message.orEmpty())
        }
        disabledIds.forEach { alarmId -> scheduler.cancel(alarmId) }
    }
}
