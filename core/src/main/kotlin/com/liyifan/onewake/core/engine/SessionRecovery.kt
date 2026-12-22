// [INPUT]: 依赖 engine 包的 SessionState、SessionPhase 与 model 包的 Alarm、Mode、OutputChannel、RouteState
// [OUTPUT]: 提供 SessionRecovery.canEscalateAtDeadline 与 restoreRingingState：R12 进程被杀后收到 Deadline 的恢复判定与初始状态
// [POS]: engine 包的会话恢复纯规则。AlarmRingingService 在无活动会话时用它重建 RINGING 状态再交给 reduce 处理 Deadline。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.engine

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState

object SessionRecovery {
    fun canEscalateAtDeadline(alarm: Alarm): Boolean = alarm.mode != Mode.STRICT_SILENT && alarm.effectiveDeadlineMinutes() > 0

    fun restoreRingingState(alarm: Alarm, route: RouteState): SessionState = SessionState(
        phase = SessionPhase.RINGING,
        alarm = alarm,
        route = route,
        activeChannel = OutputChannel.VIBRATE,
    )
}
