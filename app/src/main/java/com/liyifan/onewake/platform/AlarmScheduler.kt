// [INPUT]: 依赖 android.app.AlarmManager、core 包 Alarm/AlarmSchedule 与 AlarmIntents
// [OUTPUT]: 提供 AlarmScheduler：schedule/cancel/cancelDeadline/scheduleAll/scheduleDisconnectRecheck/cancelDisconnectRecheck 与 canScheduleExactAlarms
// [POS]: platform 包的调度器。T_start 与 T_deadline 分别登记；无精确闹钟权限时降级为 setWindow 供 UI 提示。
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
) {
    fun canScheduleExactAlarms(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun isExactAlarmDegraded(): Boolean = !canScheduleExactAlarms()

    fun schedule(alarm: Alarm, nowMillis: Long = clock()) {
        cancel(alarm.id)
        if (!alarm.enabled) {
            return
        }
        val startAt = AlarmSchedule.nextTriggerMillis(alarm, nowMillis)
        scheduleTrigger(AlarmIntents.startPendingIntent(context, alarm.id), startAt)
        val deadlineAt = AlarmSchedule.deadlineMillisOrNull(alarm, startAt)
        if (deadlineAt != null) {
            scheduleTrigger(AlarmIntents.deadlinePendingIntent(context, alarm.id), deadlineAt)
        }
    }

    fun cancel(alarmId: String) {
        alarmManager.cancel(AlarmIntents.startPendingIntent(context, alarmId))
        cancelDeadline(alarmId)
    }

    fun cancelDeadline(alarmId: String) {
        alarmManager.cancel(AlarmIntents.deadlinePendingIntent(context, alarmId))
    }

    fun scheduleAll(alarms: List<Alarm>) {
        alarms.forEach { schedule(it) }
    }

    fun scheduleDisconnectRecheck(alarm: Alarm, recheckAtMillis: Long) {
        val pendingIntent = AlarmIntents.recheckPendingIntent(context, alarm.id)
        alarmManager.cancel(pendingIntent)
        scheduleTrigger(pendingIntent, recheckAtMillis)
    }

    fun cancelDisconnectRecheck(alarmId: String) {
        alarmManager.cancel(AlarmIntents.recheckPendingIntent(context, alarmId))
    }

    private fun scheduleTrigger(pendingIntent: android.app.PendingIntent, triggerAtMillis: Long) {
        if (canScheduleExactAlarms()) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.setWindow(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                DEGRADED_WINDOW_MILLIS,
                pendingIntent,
            )
        }
    }

    companion object {
        const val DEGRADED_WINDOW_MILLIS = 60_000L
    }
}
