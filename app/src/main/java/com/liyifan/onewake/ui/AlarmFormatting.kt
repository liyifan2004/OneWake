// [INPUT]: 依赖 core 包 Alarm/Mode 与 java.time.DayOfWeek
// [OUTPUT]: 提供 formatAlarmTime、formatAlarmTimeOrPlaceholder、formatDeadlineTime、orderedWeekdays 与 nextEnabledAlarm(alarms, nowMillis, zoneId) 纯函数
// [POS]: ui 包的文本格式化帮手。列表与编辑页共用；不依赖 Android 资源。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.schedule.AlarmSchedule
import java.time.DayOfWeek
import java.time.ZoneId

fun formatAlarmTime(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

fun formatAlarmTimeOrPlaceholder(alarm: Alarm?): String = if (alarm == null) "--:--" else formatAlarmTime(alarm.hour, alarm.minute)

fun formatDeadlineTime(alarm: Alarm): String {
    val totalMinutes = alarm.hour * MINUTES_PER_HOUR + alarm.minute + alarm.effectiveDeadlineMinutes()
    val hour = (totalMinutes / MINUTES_PER_HOUR) % HOURS_PER_DAY
    val minute = totalMinutes % MINUTES_PER_HOUR
    return "%d:%02d".format(hour, minute)
}

fun orderedWeekdays(days: Set<DayOfWeek>): List<DayOfWeek> = days.sortedBy { it.value }

fun nextEnabledAlarm(
    alarms: List<Alarm>,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): Alarm? = alarms.asSequence()
    .filter { it.enabled }
    .map { alarm -> alarm to AlarmSchedule.nextTriggerMillis(alarm, nowMillis, zoneId) }
    .minByOrNull { (_, triggerAt) -> triggerAt }
    ?.first

private const val MINUTES_PER_HOUR = 60
private const val HOURS_PER_DAY = 24
