// [INPUT]: 依赖 engine 包 SessionRecovery/reduce/SessionState/EngineEvent/EngineEffect、model 包与 testutil 夹具
// [OUTPUT]: 提供 R12 进程被杀后收到 Deadline 的恢复判定与兜底输出测试
// [POS]: engine 包会话恢复测试。验证恢复出的 RINGING 状态经 Deadline 按闹钟模式升级扬声器或忽略。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.engine

import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.testutil.alarm
import com.liyifan.onewake.core.testutil.startOutputChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRecoveryTest {
    @Test
    fun r12_recovered_fallback_alarm_escalates_to_speaker_on_deadline() {
        val alarm = alarm(mode = Mode.FALLBACK)
        val restored = SessionRecovery.restoreRingingState(alarm, RouteState.HEADPHONE)
        assertEquals(SessionPhase.RINGING, restored.phase)
        assertEquals(alarm, restored.alarm)

        val (nextState, effects) = reduce(restored, EngineEvent.Deadline)

        assertEquals(OutputChannel.SPEAKER, nextState.activeChannel)
        assertEquals(listOf(OutputChannel.SPEAKER), effects.startOutputChannels())
        assertTrue(effects.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_ESCALATED)))
    }

    @Test
    fun r12_strict_silent_or_zero_deadline_cannot_escalate() {
        val strict = alarm(mode = Mode.STRICT_SILENT)
        val zeroCustom = alarm(mode = Mode.CUSTOM, deadlineMinutes = 0)
        val custom = alarm(mode = Mode.CUSTOM, deadlineMinutes = 5)

        assertFalse(SessionRecovery.canEscalateAtDeadline(strict))
        assertFalse(SessionRecovery.canEscalateAtDeadline(zeroCustom))
        assertTrue(SessionRecovery.canEscalateAtDeadline(alarm(mode = Mode.FALLBACK)))
        assertTrue(SessionRecovery.canEscalateAtDeadline(custom))

        val (_, strictEffects) = reduce(SessionRecovery.restoreRingingState(strict, RouteState.SPEAKER), EngineEvent.Deadline)
        assertTrue(strictEffects.startOutputChannels().isEmpty())
        assertTrue(strictEffects.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_IGNORED)))
    }
}
