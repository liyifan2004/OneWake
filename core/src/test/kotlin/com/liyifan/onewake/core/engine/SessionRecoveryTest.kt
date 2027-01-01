// [INPUT]: 依赖 engine 包 SessionRecovery/reduce/SessionState/EngineEvent/EngineEffect、model 包与 testutil 夹具
// [OUTPUT]: 提供 R12 进程被杀后收到 Deadline 的恢复判定与兜底输出测试，以及会话时效 expiryReason/isExpired（兜底宽限 5 分钟、无兜底最长 60 分钟、缺失/停用立即过期）与恢复通道测试
// [POS]: engine 包会话恢复测试。验证恢复出的 RINGING 状态经 Deadline 按闹钟模式升级扬声器或忽略，并锁定会话过期边界。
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

    @Test
    fun r12_fallback_session_expires_only_after_deadline_plus_grace() {
        val start = 1_000_000L
        val fallback = alarm(mode = Mode.FALLBACK)
        val expiresAt = start + (10 + SessionRecovery.FALLBACK_GRACE_MINUTES) * 60_000L
        assertEquals(null, SessionRecovery.expiryReason(fallback, start, expiresAt))
        assertFalse(SessionRecovery.isExpired(fallback, start, expiresAt))
        assertEquals(SessionRecovery.EXPIRED_FALLBACK_PASSED, SessionRecovery.expiryReason(fallback, start, expiresAt + 1L))
        assertTrue(SessionRecovery.isExpired(fallback, start, expiresAt + 1L))
    }

    @Test
    fun r12_no_deadline_session_expires_after_max_duration() {
        val start = 1_000_000L
        val strict = alarm(mode = Mode.STRICT_SILENT)
        val zeroCustom = alarm(mode = Mode.CUSTOM, deadlineMinutes = 0)
        val expiresAt = start + SessionRecovery.NO_DEADLINE_MAX_MINUTES * 60_000L
        assertFalse(SessionRecovery.isExpired(strict, start, expiresAt))
        assertFalse(SessionRecovery.isExpired(zeroCustom, start, expiresAt))
        assertEquals(SessionRecovery.EXPIRED_MAX_DURATION, SessionRecovery.expiryReason(strict, start, expiresAt + 1L))
        assertEquals(SessionRecovery.EXPIRED_MAX_DURATION, SessionRecovery.expiryReason(zeroCustom, start, expiresAt + 1L))
    }

    @Test
    fun r12_missing_or_disabled_alarm_is_expired_immediately() {
        val start = 1_000_000L
        assertEquals(SessionRecovery.EXPIRED_ALARM_MISSING, SessionRecovery.expiryReason(null, start, start))
        assertEquals(
            SessionRecovery.EXPIRED_ALARM_DISABLED,
            SessionRecovery.expiryReason(alarm(mode = Mode.FALLBACK).copy(enabled = false), start, start),
        )
    }

    @Test
    fun restore_supports_speaker_fallback_and_headphone_channels() {
        val speaker = SessionRecovery.restoreRingingState(
            alarm(mode = Mode.FALLBACK),
            RouteState.SPEAKER,
            activeChannel = OutputChannel.SPEAKER,
            fallbackActive = true,
        )
        assertEquals(SessionPhase.RINGING, speaker.phase)
        assertEquals(OutputChannel.SPEAKER, speaker.activeChannel)
        assertTrue(speaker.fallbackActive)

        val headphone = SessionRecovery.restoreRingingState(
            alarm(mode = Mode.FALLBACK),
            RouteState.HEADPHONE,
            activeChannel = OutputChannel.HEADPHONE,
        )
        assertEquals(OutputChannel.HEADPHONE, headphone.activeChannel)
        assertFalse(headphone.fallbackActive)
    }
}
