// [INPUT]: 依赖 model 包的 Alarm 与 schedule 包的 AlarmSchedule
// [OUTPUT]: 提供 DisconnectAlertPolicy.isSuppressed 与 nextAllowedAlertMillis：判定同一提醒窗口内是否已提醒过（R4 只震一次；开启间隔重复时到周期才重置）
// [POS]: rules 包的断连提醒去重纯规则。DisconnectRecheckReceiver 把持久化的已提醒时间戳交给它判定，并按重复周期排期下一次复查。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.schedule.AlarmSchedule
import java.time.ZoneId

object DisconnectAlertPolicy {
    private const val MILLIS_PER_MINUTE = 60_000L

    fun isSuppressed(
        lastAlertAtMillis: Long?,
        alarm: Alarm,
        nowMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (lastAlertAtMillis == null) {
            return false
        }
        val nextStart = AlarmSchedule.nextTriggerMillis(alarm, nowMillis, zoneId)
        val windowStart = nextStart - alarm.disconnectAlertWindowMinutes * MILLIS_PER_MINUTE
        if (lastAlertAtMillis !in windowStart..nextStart) {
            return false
        }
        if (!alarm.disconnectAlertRepeatEnabled) {
            return true
        }
        return nowMillis - lastAlertAtMillis < alarm.disconnectAlertRepeatMinutes * MILLIS_PER_MINUTE
    }

    /** 开启间隔重复时，下一次允许提醒的时刻 = 上次提醒 + N 分钟；未开启返回 null。 */
    fun nextAllowedAlertMillis(lastAlertAtMillis: Long, alarm: Alarm): Long? {
        if (!alarm.disconnectAlertRepeatEnabled) {
            return null
        }
        return lastAlertAtMillis + alarm.disconnectAlertRepeatMinutes * MILLIS_PER_MINUTE
    }
}
