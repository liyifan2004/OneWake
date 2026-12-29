// [INPUT]: 依赖 engine 包 reducer、model 包与 testutil 夹具
// [OUTPUT]: 提供边界用例 E1、E2、E3、E10、E11、E13（含 R9 兜底重连与再断开）、E14 与 R15 的具名测试
// [POS]: engine 包边界测试。验证实际路由优先、断开立即转震动、重连策略与确认门槛。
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

class EdgeCasesTest {
    @Test
    fun e1_actual_route_wins_over_connection_state() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        // 蓝牙显示“已连接”，但实际出声路由仍是扬声器：平台喂入 RouteState.SPEAKER。
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first

        val started = reduce(state, EngineEvent.Start)
        assertEquals(OutputChannel.VIBRATE, started.first.activeChannel)
        assertEquals(listOf(OutputChannel.VIBRATE), started.second.startOutputChannels())
        assertFalse(started.second.startOutputChannels().contains(OutputChannel.HEADPHONE))
    }

    @Test
    fun e2_bluetooth_disconnect_mid_ring_stops_sound_and_vibrates() {
        val ringing = ringingInHeadphone()
        val changed = reduce(ringing, EngineEvent.RouteChanged(RouteState.SPEAKER))

        assertEquals(OutputChannel.VIBRATE, changed.first.activeChannel)
        assertEquals(SessionPhase.RINGING, changed.first.phase)
        val audioEffects = changed.second.filterNot { it is EngineEffect.Log }
        assertEquals(listOf(EngineEffect.StopOutput, EngineEffect.StartOutput(OutputChannel.VIBRATE)), audioEffects)
        assertTrue(changed.second.contains(EngineEffect.Log(EngineLogEvent.ROUTE_OUTPUT_STOPPED)))
    }

    @Test
    fun e3_wired_headphone_unplug_in_strict_silent_stops_sound_and_keeps_vibrate_only() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.STRICT_SILENT))).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        val changed = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER))

        assertEquals(SessionPhase.RINGING, changed.first.phase)
        assertEquals(OutputChannel.VIBRATE, changed.first.activeChannel)
        val audioEffects = changed.second.filterNot { it is EngineEffect.Log }
        assertEquals(listOf(EngineEffect.StopOutput, EngineEffect.StartOutput(OutputChannel.VIBRATE)), audioEffects)
        val deadline = reduce(changed.first, EngineEvent.Deadline)
        assertTrue(deadline.second.startOutputChannels().isEmpty())
        assertTrue(deadline.second.contains(EngineEffect.Log(EngineLogEvent.DEADLINE_IGNORED)))
    }

    @Test
    fun e10_reconnect_mid_ring_resumes_headphone_when_enabled() {
        var state = ringingInHeadphone()
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertEquals(OutputChannel.VIBRATE, state.activeChannel)

        val reconnected = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE))
        assertEquals(OutputChannel.HEADPHONE, reconnected.first.activeChannel)
        assertEquals(listOf(OutputChannel.HEADPHONE), reconnected.second.startOutputChannels())
        assertTrue(reconnected.second.contains(EngineEffect.Log(EngineLogEvent.HEADPHONE_RESUMED)))
    }

    @Test
    fun e10_reconnect_mid_ring_stays_vibrate_when_disabled() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(autoResumeHeadphone = false))).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertEquals(OutputChannel.VIBRATE, state.activeChannel)

        val reconnected = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE))
        assertEquals(OutputChannel.VIBRATE, reconnected.first.activeChannel)
        assertTrue(reconnected.second.startOutputChannels().isEmpty())
    }

    @Test
    fun e10_reconnect_after_speaker_escalation_switches_back_to_headphone_per_r9() {
        var state = ringingInHeadphone()
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        val escalated = reduce(state, EngineEvent.Deadline)
        state = escalated.first
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)

        val reconnected = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE))
        assertEquals(OutputChannel.HEADPHONE, reconnected.first.activeChannel)
        assertTrue(reconnected.second.contains(EngineEffect.StopOutput))
        assertEquals(listOf(OutputChannel.HEADPHONE), reconnected.second.startOutputChannels())
    }

    @Test
    fun e11_accidental_touch_below_threshold_does_not_confirm() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first

        val accidental = reduce(state, EngineEvent.Confirm(method = ConfirmMethod.LONG_PRESS_1S, holdMillis = 300))
        assertEquals(state, accidental.first)
        assertTrue(accidental.second.isEmpty())
        assertEquals(SessionPhase.RINGING, accidental.first.phase)

        val wrongMethod = reduce(state, EngineEvent.Confirm(method = ConfirmMethod.SHAKE, holdMillis = 5000))
        assertEquals(state, wrongMethod.first)
        assertTrue(wrongMethod.second.isEmpty())
    }

    @Test
    fun e13_reconnect_after_fallback_triggered_switches_back_to_headphone() {
        var state = ringingInHeadphone()
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.Deadline).first
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)

        val reconnected = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE))
        assertEquals(SessionPhase.RINGING, reconnected.first.phase)
        assertEquals(OutputChannel.HEADPHONE, reconnected.first.activeChannel)
        assertTrue(reconnected.second.contains(EngineEffect.StopOutput))
        assertEquals(listOf(OutputChannel.HEADPHONE), reconnected.second.startOutputChannels())
        assertTrue(reconnected.second.contains(EngineEffect.Log(EngineLogEvent.HEADPHONE_RESUMED)))
    }

    @Test
    fun e13_headphone_disconnect_after_fallback_reconnect_returns_to_speaker() {
        var state = ringingInHeadphone()
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.Deadline).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        assertEquals(OutputChannel.HEADPHONE, state.activeChannel)

        val disconnected = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER))
        assertEquals(OutputChannel.SPEAKER, disconnected.first.activeChannel)
        assertTrue(disconnected.second.contains(EngineEffect.StopOutput))
        assertEquals(listOf(OutputChannel.SPEAKER), disconnected.second.startOutputChannels())
    }

    @Test
    fun r15_speaker_fallback_ignores_route_changed_to_speaker() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        state = reduce(state, EngineEvent.Deadline).first
        assertEquals(OutputChannel.SPEAKER, state.activeChannel)

        val noisy = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER))

        assertEquals(OutputChannel.SPEAKER, noisy.first.activeChannel)
        assertTrue(noisy.second.filterNot { it is EngineEffect.Log }.isEmpty())
    }

    @Test
    fun e14_accidental_confirm_before_ringing_is_ignored() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first

        val earlyConfirm = reduce(state, EngineEvent.Confirm(method = ConfirmMethod.LONG_PRESS_1S, holdMillis = 1000))
        assertEquals(SessionPhase.ARMED, earlyConfirm.first.phase)
        assertEquals(state, earlyConfirm.first)
        assertTrue(earlyConfirm.second.isEmpty())
    }

    private fun ringingInHeadphone(): SessionState {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm())).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.Start).first
        return state
    }
}
