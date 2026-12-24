// [INPUT]: 依赖 model 包 Alarm 与 schedule 包 AlarmSchedule
// [OUTPUT]: 提供 SnoozePlan 与 SnoozePolicy.canSnooze/plan：贪睡顺延、上限与 T_deadline 重算
// [POS]: rules 包的贪睡纯规则。延后型确认：立即终止本次输出并取消兜底，T_start 从当前时刻顺延 N 分钟，T_deadline 相对新 T_start 按闹钟模式重算；严格静音同样可贪睡但无 deadline。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.schedule.AlarmSchedule

data class SnoozePlan(
    val snoozeCount: Int,
    val nextStartMillis: Long,
    val nextDeadlineMillis: Long?,
)

object SnoozePolicy {
    private const val MILLIS_PER_MINUTE = 60_000L

    /** 还能不能贪睡：上限为 0 时不显示按钮；达到上限后返回 false。 */
    fun canSnooze(alarm: Alarm, snoozeCount: Int): Boolean = snoozeCount >= 0 && alarm.snoozeMaxCount > 0 && snoozeCount < alarm.snoozeMaxCount

    /**
     * 计算下一次贪睡计划：nextStart = nowMillis + N 分钟（N 收窄到 1..20），
     * nextDeadline 按该闹钟的兜底分钟相对新 T_start 重算（严格静音或 0 兜底为 null）。
     * 达到上限返回 null。
     */
    fun plan(alarm: Alarm, nowMillis: Long, snoozeCount: Int): SnoozePlan? {
        if (!canSnooze(alarm, snoozeCount)) {
            return null
        }
        val minutes = alarm.snoozeMinutes.coerceIn(Alarm.MIN_SNOOZE_MINUTES, Alarm.MAX_SNOOZE_MINUTES)
        val nextStart = nowMillis + minutes * MILLIS_PER_MINUTE
        return SnoozePlan(
            snoozeCount = snoozeCount + 1,
            nextStartMillis = nextStart,
            nextDeadlineMillis = AlarmSchedule.deadlineMillisOrNull(alarm, nextStart),
        )
    }
}
