// [INPUT]: 依赖 engine 包 reduce/SessionState/EngineEvent/EngineEffect、model 包与 testutil 夹具
// [OUTPUT]: 提供 R1、R2、R3、R6、R7、R9 的具名单元测试
// [POS]: engine 包规则测试。验证确认唯一终止、兜底升级、严格静音例外、确认门槛与确认取消兜底。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.engine

import com.liyifan.onewake.core.model.ConfirmMethod
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.testutil.alarm
import com.liyifan.onewake.core.testutil.startOutputChannels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeEngineTest {
    @Test
    fun r1_confirm_is_the_only_termination() {
        var state = SessionState()
        var effects: List<EngineEffect>
        state = reduce(state, EngineEvent.Arm(alarm(mode = Mode.FALLBACK))).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        val started = reduce(state, EngineEvent.Start)
        state = started.first
        assertEquals(SessionPhase.RINGING, state.phase)
        assertEquals(OutputChannel.HEADPHONE, state.activeChannel)

        val deadline = reduce(state, EngineEvent.Deadline)
        state = deadline.first
        assertEquals(SessionPhase.RINGING, state.phase)
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)

        val confirmed = reduce(state, EngineEvent.Confirm())
        state = confirmed.first
        effects = confirmed.second
        assertEquals(SessionPhase.CONFIRMED, state.phase)
        assertEquals(OutputChannel.NONE, state.activeChannel)
        assertTrue(effects.contains(EngineEffect.StopOutput))

        val afterConfirm = reduce(state, EngineEvent.Deadline)
        assertEquals(SessionPhase.CONFIRMED, afterConfirm.first.phase)
        assertTrue(afterConfirm.second.isEmpty())
    }

    @Test
    fun r1_only_confirm_ends_ringing_phase() {
        val ringing = ringingInHeadphone()
        val nonTerminatingEvents = listOf(
            EngineEvent.RouteChanged(RouteState.SPEAKER),
            EngineEvent.RouteChanged(RouteState.HEADPHONE),
            EngineEvent.Start,
            EngineEvent.Deadline,
            EngineEvent.AlertWindowOpened,
            EngineEvent.AlertWindowClosed,
            EngineEvent.DisconnectDebounceElapsed,
            EngineEvent.Confirm(method = ConfirmMethod.LONG_PRESS_1S, holdMillis = 500),
            EngineEvent.Confirm(method = ConfirmMethod.SHAKE, holdMillis = 5000),
        )

        nonTerminatingEvents.forEach { event ->
            val next = reduce(ringing, event).first
            assertEquals("事件不得终止响铃：$event", SessionPhase.RINGING, next.phase)
        }
        assertEquals(SessionPhase.CONFIRMED, reduce(ringing, EngineEvent.Confirm()).first.phase)
    }

    private fun ringingInHeadphone(): SessionState {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        return reduce(state, EngineEvent.Start).first
    }

    @Test
    fun r2_deadline_escalates_to_speaker_even_if_headphone_rang() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.FALLBACK))).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        assertEquals(OutputChannel.HEADPHONE, state.activeChannel)

        val deadline = reduce(state, EngineEvent.Deadline)
        state = deadline.first
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)
        assertEquals(listOf(OutputChannel.SPEAKER), deadline.second.startOutputChannels())
        assertTrue(deadline.second.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_ESCALATED)))
    }

    @Test
    fun r2_deadline_escalates_from_vibrate_when_no_headphone() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.FALLBACK))).first
        state = reduce(state, EngineEvent.Start).first
        assertEquals(OutputChannel.VIBRATE, state.activeChannel)

        val deadline = reduce(state, EngineEvent.Deadline)
        assertEquals(OutputChannel.SPEAKER, deadline.first.activeChannel)
        assertEquals(listOf(OutputChannel.SPEAKER), deadline.second.startOutputChannels())
    }

    @Test
    fun r2_custom_zero_deadline_never_escalates() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.CUSTOM, deadlineMinutes = 0))).first
        state = reduce(state, EngineEvent.Start).first

        val deadline = reduce(state, EngineEvent.Deadline)
        assertEquals(OutputChannel.VIBRATE, deadline.first.activeChannel)
        assertTrue(deadline.second.startOutputChannels().isEmpty())
        assertTrue(deadline.second.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_IGNORED)))
    }

    @Test
    fun r2_deadline_is_idempotent_once_speaker_is_active() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.FALLBACK))).first
        state = reduce(state, EngineEvent.Start).first
        state = reduce(state, EngineEvent.Deadline).first

        val second = reduce(state, EngineEvent.Deadline)
        assertEquals(state, second.first)
        assertTrue(second.second.isEmpty())
    }

    @Test
    fun r3_strict_silent_never_uses_speaker() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.STRICT_SILENT))).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first

        val deadline = reduce(state, EngineEvent.Deadline)
        assertEquals(OutputChannel.HEADPHONE, deadline.first.activeChannel)
        assertTrue(deadline.second.startOutputChannels().isEmpty())
        assertTrue(deadline.second.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_IGNORED)))
    }

    @Test
    fun r3_strict_silent_vibrate_only_never_uses_speaker() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.STRICT_SILENT))).first
        state = reduce(state, EngineEvent.Start).first
        assertEquals(OutputChannel.VIBRATE, state.activeChannel)

        val deadline = reduce(state, EngineEvent.Deadline)
        assertEquals(OutputChannel.VIBRATE, deadline.first.activeChannel)
        assertTrue(deadline.second.startOutputChannels().isEmpty())
    }

    @Test
    fun r6_confirm_defaults_to_long_press_one_second() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.Start).first

        val shortPress = reduce(state, EngineEvent.Confirm(holdMillis = 999))
        assertEquals(state, shortPress.first)
        assertTrue(shortPress.second.isEmpty())

        val otherMethod = reduce(state, EngineEvent.Confirm(method = ConfirmMethod.UNLOCK_SWIPE, holdMillis = 5000))
        assertEquals(state, otherMethod.first)
        assertTrue(otherMethod.second.isEmpty())

        val valid = reduce(state, EngineEvent.Confirm(holdMillis = 1000))
        assertEquals(SessionPhase.CONFIRMED, valid.first.phase)
        assertFalse(valid.second.isEmpty())
    }

    @Test
    fun r9_fallback_reconnect_switches_back_to_headphone_and_disconnect_returns_to_speaker() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.Deadline).first
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)
        assertTrue(state.fallbackActive)

        val reconnected = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE))
        assertEquals(SessionPhase.RINGING, reconnected.first.phase)
        assertEquals(OutputChannel.HEADPHONE, reconnected.first.activeChannel)
        assertTrue(reconnected.second.contains(EngineEffect.StopOutput))
        assertEquals(listOf(OutputChannel.HEADPHONE), reconnected.second.startOutputChannels())
        assertTrue(reconnected.second.contains(EngineEffect.Log(EngineLogEvent.HEADPHONE_RESUMED)))

        val disconnectedAgain = reduce(reconnected.first, EngineEvent.RouteChanged(RouteState.SPEAKER))
        assertEquals(SessionPhase.RINGING, disconnectedAgain.first.phase)
        assertEquals(OutputChannel.SPEAKER, disconnectedAgain.first.activeChannel)
        assertTrue(disconnectedAgain.second.contains(EngineEffect.StopOutput))
        assertEquals(listOf(OutputChannel.SPEAKER), disconnectedAgain.second.startOutputChannels())
        assertTrue(disconnectedAgain.second.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_ESCALATED)))

        val confirmed = reduce(disconnectedAgain.first, EngineEvent.Confirm())
        assertEquals(SessionPhase.CONFIRMED, confirmed.first.phase)
        assertEquals(OutputChannel.NONE, confirmed.first.activeChannel)
    }

    @Test
    fun r9_fallback_reconnect_switches_back_even_when_auto_resume_is_disabled() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(autoResumeHeadphone = false))).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.Deadline).first
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)

        val reconnected = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE))
        assertEquals(OutputChannel.HEADPHONE, reconnected.first.activeChannel)
        assertEquals(listOf(OutputChannel.HEADPHONE), reconnected.second.startOutputChannels())
    }

    @Test
    fun r7_confirm_stops_all_output_and_cancels_deadline() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first

        val confirmed = reduce(state, EngineEvent.Confirm())
        val effects = confirmed.second
        assertEquals(SessionPhase.CONFIRMED, confirmed.first.phase)
        assertEquals(OutputChannel.NONE, confirmed.first.activeChannel)
        assertTrue(effects.contains(EngineEffect.StopOutput))
        assertTrue(effects.contains(EngineEffect.CancelDeadline))
        assertTrue(effects.contains(EngineEffect.Log(EngineLogEvent.CONFIRMED)))

        val lateDeadline = reduce(confirmed.first, EngineEvent.Deadline)
        assertTrue(lateDeadline.second.isEmpty())
        assertEquals(OutputChannel.NONE, lateDeadline.first.activeChannel)
    }

    @Test
    fun r8_confirm_is_ignored_before_ringing() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first

        val confirmed = reduce(state, EngineEvent.Confirm())
        assertEquals(SessionPhase.ARMED, confirmed.first.phase)
        assertEquals(state, confirmed.first)
        assertTrue(confirmed.second.isEmpty())

        val started = reduce(confirmed.first, EngineEvent.Start)
        assertEquals(SessionPhase.RINGING, started.first.phase)
        assertEquals(OutputChannel.HEADPHONE, started.first.activeChannel)
    }
}
