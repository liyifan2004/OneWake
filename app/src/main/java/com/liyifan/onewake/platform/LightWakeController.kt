// [INPUT]: 依赖 android.content.Context、core 包 Alarm/AlarmSchedule/LightRamp/LightWakeSession/LightWakeSessionStore/WakeSessionStore/EventLog/StorageException、LightWakeNotifier、LightWakeTickScheduler、AppForegroundTracker 与 WakePresentationPolicy、kotlinx.coroutines.flow StateFlow
// [OUTPUT]: 提供 LightWakeController：光唤醒后台会话真源（session: StateFlow<LightWakeSession?>），start 触发并写 LIGHT_WAKE_STARTED（同一闹钟同一开始时刻重复触发返回 false 不重复拉起）、stop/endForRinging 清会话写 LIGHT_WAKE_ENDED、onAlarmSaved 在关闭闹钟/关闭光唤醒时立即停止并在改时间时按新时间重算、onAlarmRemoved、reconcile 与分钟刷新通知；分钟刷新在 T_start 后改排宽限期终点兜底广播，reconcile 在宽限期满仍未响铃时写 END_TIMEOUT 超时结束
// [POS]: platform 包的光唤醒会话协调器。AlarmTriggerReceiver、AlarmRingingService、MainActivity 与 RingActivity 共用；会话独立落盘于 LightWakeSessionStore，唤醒页面离开或销毁不结束会话，光唤醒在后台继续并按剩余时间更新通知与首页状态；任何结束都只经此处写一次事件；宽限期终点广播是 Activity 不在时的服务侧兜底。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.EventLog
import com.liyifan.onewake.core.storage.LightWakeSession
import com.liyifan.onewake.core.storage.LightWakeSessionStore
import com.liyifan.onewake.core.storage.StorageException
import com.liyifan.onewake.core.storage.WakeSessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LightWakeController(
    private val context: Context,
    private val sessionStore: WakeSessionStore,
    private val lightWakeStore: LightWakeSessionStore,
    private val eventLog: EventLog,
    private val lightWakeNotifier: LightWakeNotifier,
    private val foregroundTracker: AppForegroundTracker,
) {
    private val tickScheduler = LightWakeTickScheduler(context)
    private val mutableSession = MutableStateFlow(lightWakeStore.activeSession())
    val session: StateFlow<LightWakeSession?> = mutableSession.asStateFlow()

    @Synchronized
    fun refreshFromStore() {
        mutableSession.value = lightWakeStore.activeSession()
    }

    @Synchronized
    fun activeSession(): LightWakeSession? = lightWakeStore.activeSession().also { mutableSession.value = it }

    /** 返回 true 表示新建了会话；同一闹钟同一开始时刻的重复触发返回 false，不重复记录事件也不应再次拉起页面。 */
    @Synchronized
    fun start(alarm: Alarm, lightStartMillis: Long, lightTotalMillis: Long): Boolean {
        val existing = lightWakeStore.activeSession()
        if (existing != null && existing.alarmId == alarm.id && existing.lightStartMillis == lightStartMillis) {
            mutableSession.value = existing
            return false
        }
        if (existing != null) {
            clearSession(existing, LightWakeEvents.END_RESCHEDULED)
        }
        val session = LightWakeSession(
            alarmId = alarm.id,
            lightStartMillis = lightStartMillis,
            lightTotalMillis = lightTotalMillis,
        )
        lightWakeStore.start(alarm.id, lightStartMillis, lightTotalMillis)
        mutableSession.value = session
        recordEvent(LightWakeEvents.STARTED, alarm.id, LightWakeEvents.startedDetail(alarm.effectiveLightWakeLeadMinutes()))
        val now = System.currentTimeMillis()
        showNotification(alarm, session, now)
        scheduleNextTick(session, now)
        return true
    }

    @Synchronized
    fun updateNotification(alarm: Alarm) {
        val current = lightWakeStore.activeSession() ?: return
        if (current.alarmId != alarm.id) {
            return
        }
        val now = System.currentTimeMillis()
        showNotification(alarm, current, now)
        scheduleNextTick(current, now)
    }

    @Synchronized
    fun stop(alarmId: String?, reason: String, cancelNotification: Boolean = true): Boolean {
        val current = lightWakeStore.activeSession() ?: mutableSession.value ?: return false
        if (alarmId != null && current.alarmId != alarmId) {
            return false
        }
        clearSession(current, reason)
        if (cancelNotification) {
            lightWakeNotifier.cancelNotification()
        }
        return true
    }

    /** 到达响铃：只结束光唤醒会话并写 LIGHT_WAKE_ENDED，通知由响铃服务接管。 */
    @Synchronized
    fun endForRinging(alarmId: String): Boolean = stop(alarmId, LightWakeEvents.END_RINGING, cancelNotification = false)

    @Synchronized
    fun onAlarmSaved(alarm: Alarm, nowMillis: Long = System.currentTimeMillis()) {
        val current = lightWakeStore.activeSession() ?: return
        if (current.alarmId != alarm.id) {
            return
        }
        val leadMinutes = alarm.effectiveLightWakeLeadMinutes()
        if (!alarm.enabled || leadMinutes <= 0) {
            stop(alarm.id, if (!alarm.enabled) LightWakeEvents.END_ALARM_DISABLED else LightWakeEvents.END_LIGHT_OFF)
            return
        }
        val nextStart = try {
            AlarmSchedule.nextTriggerMillis(alarm, nowMillis)
        } catch (_: IllegalStateException) {
            stop(alarm.id, LightWakeEvents.END_ALARM_DISABLED)
            return
        }
        val newTotal = leadMinutes * MILLIS_PER_MINUTE
        val newStart = nextStart - newTotal
        if (newStart == current.lightStartMillis && newTotal == current.lightTotalMillis) {
            return
        }
        stop(alarm.id, LightWakeEvents.END_RESCHEDULED)
        if (newStart <= nowMillis && nowMillis < nextStart) {
            start(alarm, newStart, newTotal)
        }
    }

    @Synchronized
    fun onAlarmRemoved(alarmId: String) {
        stop(alarmId, LightWakeEvents.END_ALARM_REMOVED)
    }

    @Synchronized
    fun reconcile(alarms: List<Alarm>, nowMillis: Long = System.currentTimeMillis()) {
        val current = lightWakeStore.activeSession() ?: return
        val alarm = alarms.firstOrNull { it.id == current.alarmId }
        if (alarm == null || !alarm.enabled || alarm.effectiveLightWakeLeadMinutes() <= 0) {
            stop(current.alarmId, LightWakeEvents.END_ALARM_DISABLED)
            return
        }
        if (nowMillis >= current.lightStartMillis + current.lightTotalMillis) {
            val ringingSameAlarm = sessionStore.activeRingingSessions().any { it.alarmId == current.alarmId }
            if (ringingSameAlarm) {
                stop(current.alarmId, LightWakeEvents.END_RINGING, cancelNotification = false)
                return
            }
            if (LightRamp.isRingTimedOut(nowMillis, current.lightStartMillis, current.lightTotalMillis)) {
                stop(current.alarmId, LightWakeEvents.END_TIMEOUT)
            }
        }
    }

    private fun clearSession(session: LightWakeSession, reason: String) {
        lightWakeStore.clear(session.alarmId)
        mutableSession.value = null
        tickScheduler.cancel(session.alarmId)
        recordEvent(LightWakeEvents.ENDED, session.alarmId, reason)
    }

    private fun showNotification(alarm: Alarm, session: LightWakeSession, nowMillis: Long) {
        if (!lightWakeNotifier.canPostNotifications()) {
            return
        }
        val mode = WakePresentationPolicy.decide(
            appInForeground = foregroundTracker.isAppInForeground(),
            screenInteractive = context.isScreenInteractive(),
            keyguardLocked = context.isKeyguardLocked(),
        )
        lightWakeNotifier.showLightWakeNotification(
            alarm = alarm,
            lightStartMillis = session.lightStartMillis,
            lightTotalMillis = session.lightTotalMillis,
            presentationMode = mode,
            nowMillis = nowMillis,
        )
    }

    private fun scheduleNextTick(session: LightWakeSession, nowMillis: Long) {
        val elapsed = (nowMillis - session.lightStartMillis).coerceAtLeast(0L)
        val nextTickAt = session.lightStartMillis + (elapsed / MILLIS_PER_MINUTE + 1L) * MILLIS_PER_MINUTE
        val endAt = session.lightStartMillis + session.lightTotalMillis
        val timeoutAt = LightRamp.ringTimeoutAtMillis(session.lightStartMillis, session.lightTotalMillis)
        if (nextTickAt < endAt) {
            tickScheduler.schedule(session.alarmId, nextTickAt)
        } else {
            tickScheduler.schedule(session.alarmId, timeoutAt)
        }
    }

    private fun recordEvent(type: String, alarmId: String, detail: String? = null) {
        try {
            if (detail == null) {
                eventLog.record(type, alarmId)
            } else {
                eventLog.record(type, alarmId, detail)
            }
        } catch (_: StorageException) {
            // 事件记录失败不阻塞光唤醒会话生命周期。
        }
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
