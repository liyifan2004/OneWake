// [INPUT]: 依赖 android.app.AlarmManager、core 包 Alarm/AlarmSchedule 与 AlarmIntents
// [OUTPUT]: 提供 AlarmScheduler：schedule/cancel/cancelDeadline/scheduleAll/onSessionStarted/onDeadlineElapsed/scheduleDisconnectRecheck/cancelDisconnectRecheck 与 canScheduleExactAlarms；启用光唤醒且 T_start − L 仍在未来时登记亮屏入口；支持多闹钟同时响铃的 ringingAlarmIds 跳过集合；提供顶层 scheduleAlarmTrigger 供 LightWakeTickScheduler 复用
// [POS]: platform 包的调度器。T_start、T_deadline 与光唤醒入口分别登记；光唤醒触发时刻已过去时不再登记，避免每次刷新立即触发重复拉起；常规刷新跳过全部正在响铃的闹钟（R13）并保留贪睡顺延的触发时刻（不重复登记光唤醒）；无精确闹钟权限时降级为 setWindow 供 UI 提示。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.schedule.AlarmSchedule

class AlarmScheduler(
    private val context: Context,
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val ringingAlarmId: () -> String? = { null },
    private val snoozedStartMillis: (String) -> Long? = { null },
    private val ringingAlarmIds: () -> Set<String> = { setOfNotNull(ringingAlarmId()) },
) {
    fun canScheduleExactAlarms(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun isExactAlarmDegraded(): Boolean = !canScheduleExactAlarms()

    fun schedule(alarm: Alarm, nowMillis: Long = clock()) {
        if (alarm.id in ringingAlarmIds() && alarm.enabled) {
            scheduleNextStartAfter(alarm, nowMillis)
            return
        }
        cancel(alarm.id)
        if (!alarm.enabled) {
            return
        }
        val pendingSnooze = snoozedStartMillis(alarm.id)?.takeIf { it > nowMillis }
        if (pendingSnooze != null) {
            scheduleStart(alarm, pendingSnooze, nowMillis, scheduleLight = false)
            scheduleDeadlineIfAny(alarm, pendingSnooze)
            return
        }
        val nextStart = AlarmSchedule.nextTriggerMillis(alarm, nowMillis)
        scheduleStart(alarm, nextStart, nowMillis)
        scheduleDeadlineIfAny(alarm, nextStart)
    }

    fun cancel(alarmId: String) {
        cancelStart(alarmId)
        cancelDeadline(alarmId)
    }

    fun cancelDeadline(alarmId: String) {
        alarmManager.cancel(AlarmIntents.deadlinePendingIntent(context, alarmId))
    }

    fun scheduleAll(alarms: List<Alarm>) {
        val activeRingingIds = ringingAlarmIds()
        alarms.filter { it.id !in activeRingingIds }.forEach { schedule(it) }
    }

    /** R12/R13：Start 落地时登记下一次重复的 T_start，并确保当前响铃会话的 T_deadline 已登记。 */
    fun onSessionStarted(alarm: Alarm, startAtMillis: Long) {
        scheduleNextStartAfter(alarm, startAtMillis)
        if (alarm.enabled) {
            scheduleDeadlineIfAny(alarm, startAtMillis)
        }
    }

    /** R13：当前 deadline 已触发后，登记下一次重复的 T_start 与 T_deadline。 */
    fun onDeadlineElapsed(alarm: Alarm, nowMillis: Long) {
        scheduleNextStartAfter(alarm, nowMillis)
        if (alarm.enabled && alarm.days.isNotEmpty()) {
            scheduleDeadlineIfAny(alarm, AlarmSchedule.nextTriggerMillis(alarm, nowMillis))
        }
    }

    fun scheduleDisconnectRecheck(alarm: Alarm, recheckAtMillis: Long) {
        val pendingIntent = AlarmIntents.recheckPendingIntent(context, alarm.id)
        alarmManager.cancel(pendingIntent)
        scheduleTrigger(pendingIntent, recheckAtMillis)
    }

    fun cancelDisconnectRecheck(alarmId: String) {
        alarmManager.cancel(AlarmIntents.recheckPendingIntent(context, alarmId))
    }

    private fun cancelStart(alarmId: String) {
        alarmManager.cancel(AlarmIntents.startPendingIntent(context, alarmId))
        alarmManager.cancel(AlarmIntents.lightWakePendingIntent(context, alarmId, 0L, 0L))
    }

    private fun scheduleNextStartAfter(alarm: Alarm, afterMillis: Long) {
        cancelStart(alarm.id)
        if (!alarm.enabled || alarm.days.isEmpty()) {
            return
        }
        scheduleStart(alarm, AlarmSchedule.nextTriggerMillis(alarm, afterMillis), afterMillis)
    }

    private fun scheduleStart(alarm: Alarm, startAtMillis: Long, nowMillis: Long, scheduleLight: Boolean = true) {
        scheduleTrigger(AlarmIntents.startPendingIntent(context, alarm.id), startAtMillis)
        if (scheduleLight) {
            scheduleLightIfAny(alarm, startAtMillis, nowMillis)
        }
    }

    private fun scheduleLightIfAny(alarm: Alarm, startAtMillis: Long, nowMillis: Long) {
        val leadMinutes = alarm.effectiveLightWakeLeadMinutes()
        if (leadMinutes <= 0) {
            return
        }
        val leadMillis = leadMinutes * MILLIS_PER_MINUTE
        val lightAtMillis = startAtMillis - leadMillis
        if (lightAtMillis <= nowMillis) {
            return
        }
        scheduleTrigger(
            AlarmIntents.lightWakePendingIntent(context, alarm.id, lightAtMillis, leadMillis),
            lightAtMillis,
        )
    }

    private fun scheduleDeadlineIfAny(alarm: Alarm, startAtMillis: Long) {
        val deadlineAt = AlarmSchedule.deadlineMillisOrNull(alarm, startAtMillis) ?: return
        scheduleTrigger(AlarmIntents.deadlinePendingIntent(context, alarm.id), deadlineAt)
    }

    private fun scheduleTrigger(pendingIntent: android.app.PendingIntent, triggerAtMillis: Long) {
        scheduleAlarmTrigger(alarmManager, pendingIntent, triggerAtMillis, canScheduleExactAlarms())
    }

    companion object {
        const val DEGRADED_WINDOW_MILLIS = 60_000L
        private const val MILLIS_PER_MINUTE = 60_000L
    }
}

internal fun scheduleAlarmTrigger(
    alarmManager: AlarmManager,
    pendingIntent: android.app.PendingIntent,
    triggerAtMillis: Long,
    exactAllowed: Boolean,
) {
    if (exactAllowed) {
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    } else {
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            AlarmScheduler.DEGRADED_WINDOW_MILLIS,
            pendingIntent,
        )
    }
}
