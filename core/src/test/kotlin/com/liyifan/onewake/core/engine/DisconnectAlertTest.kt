// [INPUT]: 依赖 engine 包 reducer、model 包与 testutil 夹具
// [OUTPUT]: 提供 R4 断连提醒与 E9 边界用例测试
// [POS]: engine 包断连提醒测试。验证窗口、防抖、仅一次与开关行为。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.engine

import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisconnectAlertTest {
    private fun armedWithHeadphone(disconnectAlertEnabled: Boolean = true): SessionState {
        var state = reduce(
            SessionState(),
            EngineEvent.Arm(alarm(disconnectAlertEnabled = disconnectAlertEnabled)),
        ).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        return state
    }

    @Test
    fun r4_disconnect_alert_fires_inside_window_after_debounce() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertTrue(state.disconnectAlertPending)

        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        state = elapsed.first
        assertEquals(SessionPhase.ARMED, state.phase)
        assertEquals(listOf(EngineEffect.DisconnectAlert), elapsed.second.filterNot { it is EngineEffect.Log })
        assertTrue(elapsed.second.contains(EngineEffect.Log(EngineLogEvent.DISCONNECT_ALERT)))
        assertEquals(1, elapsed.second.count { it is EngineEffect.Log && it.event == EngineLogEvent.DISCONNECT_ALERT })
        assertTrue(state.disconnectAlertSent)
        assertFalse(state.disconnectAlertPending)
    }

    @Test
    fun r4_disconnect_outside_window_does_not_alert() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertFalse(state.disconnectAlertPending)

        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertEquals(state, elapsed.first)
        assertTrue(elapsed.second.isEmpty())
    }

    @Test
    fun r4_reconnect_before_debounce_cancels_alert() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertTrue(state.disconnectAlertPending)

        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        assertFalse(state.disconnectAlertPending)

        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertEquals(state, elapsed.first)
        assertTrue(elapsed.second.isEmpty())
    }

    @Test
    fun r4_window_closed_cancels_pending_alert() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.AlertWindowClosed).first
        assertFalse(state.disconnectAlertPending)

        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertTrue(elapsed.second.isEmpty())
    }

    @Test
    fun r4_disconnect_alert_fires_only_once_per_session() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.DisconnectDebounceElapsed).first
        assertTrue(state.disconnectAlertSent)

        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertFalse(state.disconnectAlertPending)

        val second = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertEquals(state, second.first)
        assertTrue(second.second.isEmpty())
    }

    @Test
    fun r4_disconnect_alert_respects_disabled_switch() {
        var state = armedWithHeadphone(disconnectAlertEnabled = false)
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        assertFalse(state.disconnectAlertPending)

        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertTrue(elapsed.second.isEmpty())
    }

    @Test
    fun e9_removing_headphones_before_window_does_not_alert() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first

        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertFalse(elapsed.second.contains(EngineEffect.DisconnectAlert))
        assertFalse(elapsed.first.disconnectAlertSent)
    }

    @Test
    fun e9_brief_flap_inside_window_does_not_alert() {
        var state = armedWithHeadphone()
        state = reduce(state, EngineEvent.AlertWindowOpened).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.SPEAKER)).first
        state = reduce(state, EngineEvent.RouteChanged(RouteState.HEADPHONE)).first
        val elapsed = reduce(state, EngineEvent.DisconnectDebounceElapsed)
        assertFalse(elapsed.second.contains(EngineEffect.DisconnectAlert))
    }
}
