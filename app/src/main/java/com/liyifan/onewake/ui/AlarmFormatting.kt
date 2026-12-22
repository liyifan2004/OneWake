// [INPUT]: 依赖 core 包 Alarm/Mode 与 java.time.DayOfWeek
// [OUTPUT]: 提供 formatAlarmTime 与 formatDeadlineTime 纯格式化函数
// [POS]: ui 包的文本格式化帮手。列表与编辑页共用；不依赖 Android 资源。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Alarm
import java.time.DayOfWeek

fun formatAlarmTime(hour: Int, minute: Int): String = "%02d:%02d".format(hour, minute)

fun formatDeadlineTime(alarm: Alarm): String {
    val totalMinutes = alarm.hour * MINUTES_PER_HOUR + alarm.minute + alarm.effectiveDeadlineMinutes()
    val hour = (totalMinutes / MINUTES_PER_HOUR) % HOURS_PER_DAY
    val minute = totalMinutes % MINUTES_PER_HOUR
    return "%d:%02d".format(hour, minute)
}

fun orderedWeekdays(days: Set<DayOfWeek>): List<DayOfWeek> = days.sortedBy { it.value }

private const val MINUTES_PER_HOUR = 60
private const val HOURS_PER_DAY = 24
