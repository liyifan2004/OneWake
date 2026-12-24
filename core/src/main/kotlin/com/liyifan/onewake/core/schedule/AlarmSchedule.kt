// [INPUT]: 依赖 model 包的 Alarm 与 java.time 的 ZoneId、Instant、LocalTime、ZonedDateTime
// [OUTPUT]: 提供 AlarmSchedule.nextTriggerMillis、deadlineMillisOrNull、lightWakeTriggerMillisOrNull、isWithinDisconnectAlertWindow 与 isWithinDisconnectAlertWindowForStart
// [POS]: schedule 包的纯时间计算。平台调度器与断连提醒共用；不读系统时钟，时间由调用方传入。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.schedule

import com.liyifan.onewake.core.model.Alarm
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

object AlarmSchedule {
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MAX_WEEK_DAYS = 7

    fun nextTriggerMillis(
        alarm: Alarm,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long {
        val nowInstant = Instant.ofEpochMilli(nowMillis)
        val today = nowInstant.atZone(zoneId).toLocalDate()
        val time = LocalTime.of(alarm.hour, alarm.minute)
        val maxOffsetDays = if (alarm.days.isEmpty()) 1 else MAX_WEEK_DAYS
        for (offset in 0..maxOffsetDays) {
            val date = today.plusDays(offset.toLong())
            if (alarm.days.isNotEmpty() && date.dayOfWeek !in alarm.days) {
                continue
            }
            val candidate = date.atTime(time).atZone(zoneId).toInstant()
            if (candidate.isAfter(nowInstant)) {
                return candidate.toEpochMilli()
            }
        }
        error("无法计算下一次触发时间：id=${alarm.id}")
    }

    fun deadlineMillisOrNull(alarm: Alarm, startMillis: Long): Long? {
        val minutes = alarm.effectiveDeadlineMinutes()
        if (minutes <= 0) {
            return null
        }
        return startMillis + minutes * MILLIS_PER_MINUTE
    }

    /** 光唤醒在 T_start − L 触发；未开启或 L=0 时返回 null。 */
    fun lightWakeTriggerMillisOrNull(alarm: Alarm, startMillis: Long): Long? {
        val minutes = alarm.effectiveLightWakeLeadMinutes()
        if (minutes <= 0) {
            return null
        }
        return startMillis - minutes * MILLIS_PER_MINUTE
    }

    fun isWithinDisconnectAlertWindow(
        alarm: Alarm,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val nextStart = nextTriggerMillis(alarm, nowMillis, zoneId)
        return isWithinDisconnectAlertWindowForStart(alarm, nextStart, nowMillis)
    }

    /** 贪睡顺延后按新的 T_start 重算断连提醒窗口。 */
    fun isWithinDisconnectAlertWindowForStart(
        alarm: Alarm,
        startMillis: Long,
        nowMillis: Long,
    ): Boolean {
        val windowMillis = alarm.disconnectAlertWindowMinutes * MILLIS_PER_MINUTE
        return startMillis - nowMillis in 0..windowMillis
    }
}
