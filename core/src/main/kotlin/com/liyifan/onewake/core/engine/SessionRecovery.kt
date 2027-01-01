// [INPUT]: 依赖 engine 包的 SessionState、SessionPhase 与 model 包的 Alarm、Mode、OutputChannel、RouteState
// [OUTPUT]: 提供 SessionRecovery.canEscalateAtDeadline、restoreRingingState（可指定恢复通道与兜底阶段）、expiryReason 与 isExpired：R12 进程被杀后按闹钟时效校验持久化会话并在时效内重建 RINGING 初始状态
// [POS]: engine 包的会话恢复与时效纯规则。AlarmRingingService 在无活动会话时用它重建 RINGING 状态再交给 reduce 处理 Deadline，RingingSessionRecovery 在应用启动恢复时用它丢弃过期会话；不读系统时间，时间由调用方传入。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.engine

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState

object SessionRecovery {
    const val EVENT_SESSION_EXPIRED = "SESSION_EXPIRED"
    const val EXPIRED_ALARM_MISSING = "闹钟已删除"
    const val EXPIRED_ALARM_DISABLED = "闹钟未启用"
    const val EXPIRED_FALLBACK_PASSED = "超过兜底截止时间"
    const val EXPIRED_MAX_DURATION = "超过最长响铃时长"

    const val FALLBACK_GRACE_MINUTES = 5L
    const val NO_DEADLINE_MAX_MINUTES = 60L
    private const val MILLIS_PER_MINUTE = 60_000L

    fun canEscalateAtDeadline(alarm: Alarm): Boolean = alarm.mode != Mode.STRICT_SILENT && alarm.effectiveDeadlineMinutes() > 0

    fun restoreRingingState(
        alarm: Alarm,
        route: RouteState,
        activeChannel: OutputChannel = OutputChannel.VIBRATE,
        fallbackActive: Boolean = false,
    ): SessionState = SessionState(
        phase = SessionPhase.RINGING,
        alarm = alarm,
        route = route,
        activeChannel = activeChannel,
        fallbackActive = fallbackActive,
    )

    /** 返回 null 表示会话仍在时效内；否则返回写入 SESSION_EXPIRED 事件的过期原因。 */
    fun expiryReason(alarm: Alarm?, startAtMillis: Long, nowMillis: Long): String? {
        if (alarm == null) {
            return EXPIRED_ALARM_MISSING
        }
        if (!alarm.enabled) {
            return EXPIRED_ALARM_DISABLED
        }
        val deadlineMinutes = alarm.effectiveDeadlineMinutes()
        if (deadlineMinutes > 0) {
            val expiresAt = startAtMillis + (deadlineMinutes + FALLBACK_GRACE_MINUTES) * MILLIS_PER_MINUTE
            return if (nowMillis > expiresAt) EXPIRED_FALLBACK_PASSED else null
        }
        val expiresAt = startAtMillis + NO_DEADLINE_MAX_MINUTES * MILLIS_PER_MINUTE
        return if (nowMillis > expiresAt) EXPIRED_MAX_DURATION else null
    }

    fun isExpired(alarm: Alarm?, startAtMillis: Long, nowMillis: Long): Boolean =
        expiryReason(alarm, startAtMillis, nowMillis) != null
}
