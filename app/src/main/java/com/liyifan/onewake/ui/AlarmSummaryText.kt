// [INPUT]: 依赖 R.string、core 包 Alarm/Mode 与 java.time.DayOfWeek
// [OUTPUT]: 提供 repeatSummary（仅一次/每天/工作日/周一三五紧凑写法）、alarmListSummary（重复 · 规则短句）、alarmStatusRuleChip（永不外放/无兜底/兜底 7:40）三个 @Composable 文案函数
// [POS]: ui 包的闹钟摘要文案唯一来源。AlarmListScreen 与 BedtimeStatusCard 共用，避免卡片与状态卡各写一套重复与兜底判断。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import java.time.DayOfWeek

@Composable
fun repeatSummary(alarm: Alarm): String {
    val weekdays = setOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )
    return when {
        alarm.days.isEmpty() -> stringResource(R.string.repeat_once)
        alarm.days.size == ALL_DAYS_COUNT -> stringResource(R.string.repeat_everyday)
        alarm.days == weekdays -> stringResource(R.string.repeat_weekdays)
        else -> {
            val chars = orderedWeekdays(alarm.days).map { day -> weekdayCompactChar(day) }.joinToString("")
            stringResource(R.string.repeat_custom_compact, chars)
        }
    }
}

@Composable
fun alarmListSummary(alarm: Alarm): String = stringResource(
    R.string.alarm_list_summary,
    repeatSummary(alarm),
    listRuleShort(alarm),
)

@Composable
fun alarmStatusRuleChip(alarm: Alarm): String = when {
    alarm.mode == Mode.STRICT_SILENT -> stringResource(R.string.alarm_rule_strict)
    alarm.effectiveDeadlineMinutes() <= 0 -> stringResource(R.string.alarm_rule_no_fallback)
    else -> stringResource(R.string.status_chip_fallback, formatDeadlineTime(alarm))
}

@Composable
private fun listRuleShort(alarm: Alarm): String = when {
    alarm.mode == Mode.STRICT_SILENT -> stringResource(R.string.alarm_rule_strict)
    alarm.effectiveDeadlineMinutes() <= 0 -> stringResource(R.string.alarm_rule_no_fallback)
    else -> stringResource(R.string.alarm_rule_fallback, formatDeadlineTime(alarm))
}

@Composable
private fun weekdayCompactChar(day: DayOfWeek): String = stringResource(
    when (day) {
        DayOfWeek.MONDAY -> R.string.weekday_char_mon
        DayOfWeek.TUESDAY -> R.string.weekday_char_tue
        DayOfWeek.WEDNESDAY -> R.string.weekday_char_wed
        DayOfWeek.THURSDAY -> R.string.weekday_char_thu
        DayOfWeek.FRIDAY -> R.string.weekday_char_fri
        DayOfWeek.SATURDAY -> R.string.weekday_char_sat
        DayOfWeek.SUNDAY -> R.string.weekday_char_sun
    },
)

private const val ALL_DAYS_COUNT = 7
