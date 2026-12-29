// [INPUT]: 依赖 model 包的 Alarm、Mode、OutputChannel、RouteState、ConfirmMethod 与 rules 包的 ConfirmPolicy、SnoozePolicy/SnoozePlan
// [OUTPUT]: 提供 SessionPhase、SessionState、EngineEvent（含 Snooze）、EngineEffect（含 ScheduleSnooze）、EngineLogEvent 与纯函数 reduce(state, event)
// [POS]: engine 包的唯一状态机。规则 R1–R4、R6、R7、R9 与贪睡终止（停止全部输出、取消兜底、产出顺延计划）在此落地；兜底阶段耳机重连切回耳机、再次断开回外放；不读系统时间、不读音频状态，一切由事件喂入。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.engine

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.ConfirmMethod
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.core.rules.ConfirmPolicy
import com.liyifan.onewake.core.rules.SnoozePlan
import com.liyifan.onewake.core.rules.SnoozePolicy

enum class SessionPhase { IDLE, ARMED, RINGING, CONFIRMED }

enum class EngineLogEvent {
    ARMED,
    DISARMED,
    ROUTE_CHANGED,
    STARTED,
    ROUTE_OUTPUT_STOPPED,
    HEADPHONE_RESUMED,
    DEADLINE_ESCALATED,
    DEADLINE_IGNORED,
    DISCONNECT_ALERT,
    CONFIRMED,
    SNOOZED,
}

data class SessionState(
    val phase: SessionPhase = SessionPhase.IDLE,
    val alarm: Alarm? = null,
    val route: RouteState = RouteState.SPEAKER,
    val activeChannel: OutputChannel = OutputChannel.NONE,
    val alertWindowOpen: Boolean = false,
    val disconnectAlertPending: Boolean = false,
    val disconnectAlertSent: Boolean = false,
    val snoozeCount: Int = 0,
    val fallbackActive: Boolean = false,
)

sealed interface EngineEvent {
    data class Arm(val alarm: Alarm, val snoozeCount: Int = 0) : EngineEvent

    data object Disarm : EngineEvent

    data class RouteChanged(val route: RouteState) : EngineEvent

    data object Start : EngineEvent

    data object Deadline : EngineEvent

    data class Confirm(
        val method: ConfirmMethod = ConfirmMethod.LONG_PRESS_1S,
        val holdMillis: Long = ConfirmPolicy.REQUIRED_HOLD_MILLIS,
    ) : EngineEvent

    data object AlertWindowOpened : EngineEvent

    data object AlertWindowClosed : EngineEvent

    data object DisconnectDebounceElapsed : EngineEvent

    data class Snooze(val nowMillis: Long) : EngineEvent
}

sealed interface EngineEffect {
    data class StartOutput(val channel: OutputChannel) : EngineEffect

    data object StopOutput : EngineEffect

    data object DisconnectAlert : EngineEffect

    data class Log(val event: EngineLogEvent) : EngineEffect

    data object CancelDeadline : EngineEffect

    data class ScheduleSnooze(val plan: SnoozePlan) : EngineEffect
}

fun reduce(state: SessionState, event: EngineEvent): Pair<SessionState, List<EngineEffect>> = when (event) {
    is EngineEvent.Arm -> handleArm(state, event)
    EngineEvent.Disarm -> handleDisarm(state)
    is EngineEvent.RouteChanged -> handleRouteChanged(state, event.route)
    EngineEvent.Start -> handleStart(state)
    EngineEvent.Deadline -> handleDeadline(state)
    is EngineEvent.Confirm -> handleConfirm(state, event)
    EngineEvent.AlertWindowOpened -> handleAlertWindowOpened(state)
    EngineEvent.AlertWindowClosed -> handleAlertWindowClosed(state)
    EngineEvent.DisconnectDebounceElapsed -> handleDisconnectDebounceElapsed(state)
    is EngineEvent.Snooze -> handleSnooze(state, event)
}

private fun handleArm(state: SessionState, event: EngineEvent.Arm): Pair<SessionState, List<EngineEffect>> {
    val next = state.copy(
        phase = SessionPhase.ARMED,
        alarm = event.alarm,
        activeChannel = OutputChannel.NONE,
        alertWindowOpen = false,
        disconnectAlertPending = false,
        disconnectAlertSent = false,
        snoozeCount = event.snoozeCount,
        fallbackActive = false,
    )
    return next to listOf(EngineEffect.Log(EngineLogEvent.ARMED))
}

private fun handleDisarm(state: SessionState): Pair<SessionState, List<EngineEffect>> {
    if (state.phase == SessionPhase.IDLE || state.phase == SessionPhase.CONFIRMED) {
        return state to emptyList()
    }
    val effects = mutableListOf<EngineEffect>()
    if (state.phase == SessionPhase.RINGING) {
        effects += EngineEffect.StopOutput
        effects += EngineEffect.CancelDeadline
    }
    effects += EngineEffect.Log(EngineLogEvent.DISARMED)
    val next = state.copy(
        phase = SessionPhase.IDLE,
        activeChannel = OutputChannel.NONE,
        alertWindowOpen = false,
        disconnectAlertPending = false,
        fallbackActive = false,
    )
    return next to effects
}

private fun handleRouteChanged(state: SessionState, route: RouteState): Pair<SessionState, List<EngineEffect>> {
    if (route == state.route) {
        return state to emptyList()
    }
    val effects = mutableListOf<EngineEffect>()
    effects += EngineEffect.Log(EngineLogEvent.ROUTE_CHANGED)

    var next = state.copy(route = route)

    if (state.phase == SessionPhase.RINGING && state.alarm != null) {
        next = applyRingRouteChange(next, effects)
    }

    if (state.phase == SessionPhase.ARMED) {
        val shouldAlert = next.alertWindowOpen && next.alarm?.disconnectAlertEnabled == true && !next.disconnectAlertSent
        next = when (route) {
            RouteState.SPEAKER -> if (shouldAlert) next.copy(disconnectAlertPending = true) else next
            RouteState.HEADPHONE -> next.copy(disconnectAlertPending = false)
        }
    }

    return next to effects
}

private fun applyRingRouteChange(state: SessionState, effects: MutableList<EngineEffect>): SessionState {
    val alarm = state.alarm ?: return state
    return when (state.route) {
        RouteState.SPEAKER -> applyRouteToSpeaker(state, effects)
        RouteState.HEADPHONE -> applyRouteToHeadphone(state, alarm, effects)
    }
}

private fun applyRouteToSpeaker(state: SessionState, effects: MutableList<EngineEffect>): SessionState {
    if (state.fallbackActive) {
        if (state.activeChannel == OutputChannel.SPEAKER) {
            return state
        }
        if (state.activeChannel != OutputChannel.NONE) {
            effects += EngineEffect.StopOutput
        }
        effects += EngineEffect.StartOutput(OutputChannel.SPEAKER)
        effects += EngineEffect.Log(EngineLogEvent.DEADLINE_ESCALATED)
        return state.copy(activeChannel = OutputChannel.SPEAKER)
    }
    if (state.activeChannel != OutputChannel.HEADPHONE) {
        return state
    }
    effects += EngineEffect.StopOutput
    effects += EngineEffect.StartOutput(OutputChannel.VIBRATE)
    effects += EngineEffect.Log(EngineLogEvent.ROUTE_OUTPUT_STOPPED)
    return state.copy(activeChannel = OutputChannel.VIBRATE)
}

private fun applyRouteToHeadphone(
    state: SessionState,
    alarm: Alarm,
    effects: MutableList<EngineEffect>,
): SessionState = when (state.activeChannel) {
    OutputChannel.SPEAKER -> {
        effects += EngineEffect.StopOutput
        effects += EngineEffect.StartOutput(OutputChannel.HEADPHONE)
        effects += EngineEffect.Log(EngineLogEvent.HEADPHONE_RESUMED)
        state.copy(activeChannel = OutputChannel.HEADPHONE)
    }
    OutputChannel.VIBRATE -> if (alarm.autoResumeHeadphone || state.fallbackActive) {
        effects += EngineEffect.StartOutput(OutputChannel.HEADPHONE)
        effects += EngineEffect.Log(EngineLogEvent.HEADPHONE_RESUMED)
        state.copy(activeChannel = OutputChannel.HEADPHONE)
    } else {
        state
    }
    else -> state
}

private fun handleStart(state: SessionState): Pair<SessionState, List<EngineEffect>> {
    if (state.phase != SessionPhase.ARMED || state.alarm == null) {
        return state to emptyList()
    }
    val channel = if (state.route == RouteState.HEADPHONE) OutputChannel.HEADPHONE else OutputChannel.VIBRATE
    val next = state.copy(
        phase = SessionPhase.RINGING,
        activeChannel = channel,
        alertWindowOpen = false,
        disconnectAlertPending = false,
    )
    return next to listOf(
        EngineEffect.StartOutput(channel),
        EngineEffect.Log(EngineLogEvent.STARTED),
    )
}

private fun handleDeadline(state: SessionState): Pair<SessionState, List<EngineEffect>> {
    val alarm = state.alarm ?: return state to emptyList()
    if (state.phase != SessionPhase.RINGING) {
        return state to emptyList()
    }
    if (state.activeChannel == OutputChannel.SPEAKER) {
        return state to emptyList()
    }
    val neverSpeaker = alarm.mode == Mode.STRICT_SILENT || alarm.effectiveDeadlineMinutes() <= 0
    if (neverSpeaker) {
        return state to listOf(EngineEffect.Log(EngineLogEvent.DEADLINE_IGNORED))
    }
    val next = state.copy(
        activeChannel = OutputChannel.SPEAKER,
        fallbackActive = true,
    )
    return next to listOf(
        EngineEffect.StartOutput(OutputChannel.SPEAKER),
        EngineEffect.Log(EngineLogEvent.DEADLINE_ESCALATED),
    )
}

private fun handleConfirm(state: SessionState, event: EngineEvent.Confirm): Pair<SessionState, List<EngineEffect>> {
    if (!ConfirmPolicy.isValid(event.method, event.holdMillis)) {
        return state to emptyList()
    }
    // R8：Confirm 只在 RINGING 阶段生效；ARMED 阶段必须用 Disarm 取消。
    if (state.phase != SessionPhase.RINGING) {
        return state to emptyList()
    }
    val effects = mutableListOf<EngineEffect>()
    if (state.activeChannel != OutputChannel.NONE) {
        effects += EngineEffect.StopOutput
    }
    effects += EngineEffect.CancelDeadline
    effects += EngineEffect.Log(EngineLogEvent.CONFIRMED)
    val next = state.copy(
        phase = SessionPhase.CONFIRMED,
        activeChannel = OutputChannel.NONE,
        alertWindowOpen = false,
        disconnectAlertPending = false,
        fallbackActive = false,
    )
    return next to effects
}

private fun handleSnooze(state: SessionState, event: EngineEvent.Snooze): Pair<SessionState, List<EngineEffect>> {
    val alarm = state.alarm ?: return state to emptyList()
    if (state.phase != SessionPhase.RINGING) {
        return state to emptyList()
    }
    val plan = SnoozePolicy.plan(alarm, event.nowMillis, state.snoozeCount) ?: return state to emptyList()
    val effects = mutableListOf<EngineEffect>()
    if (state.activeChannel != OutputChannel.NONE) {
        effects += EngineEffect.StopOutput
    }
    effects += EngineEffect.CancelDeadline
    effects += EngineEffect.ScheduleSnooze(plan)
    val next = state.copy(
        phase = SessionPhase.CONFIRMED,
        activeChannel = OutputChannel.NONE,
        alertWindowOpen = false,
        disconnectAlertPending = false,
        snoozeCount = plan.snoozeCount,
        fallbackActive = false,
    )
    return next to effects
}

private fun handleAlertWindowOpened(state: SessionState): Pair<SessionState, List<EngineEffect>> {
    if (state.phase != SessionPhase.ARMED || state.alarm == null) {
        return state to emptyList()
    }
    val shouldPending = state.route == RouteState.SPEAKER &&
        state.alarm.disconnectAlertEnabled &&
        !state.disconnectAlertSent
    val next = state.copy(
        alertWindowOpen = true,
        disconnectAlertPending = shouldPending,
    )
    return next to emptyList()
}

private fun handleAlertWindowClosed(state: SessionState): Pair<SessionState, List<EngineEffect>> {
    if (state.phase != SessionPhase.ARMED) {
        return state to emptyList()
    }
    val next = state.copy(
        alertWindowOpen = false,
        disconnectAlertPending = false,
    )
    return next to emptyList()
}

private fun handleDisconnectDebounceElapsed(state: SessionState): Pair<SessionState, List<EngineEffect>> {
    val alarm = state.alarm ?: return state to emptyList()
    val canAlert = state.phase == SessionPhase.ARMED &&
        state.alertWindowOpen &&
        state.disconnectAlertPending &&
        state.route == RouteState.SPEAKER &&
        !state.disconnectAlertSent &&
        alarm.disconnectAlertEnabled
    if (!canAlert) {
        return state to emptyList()
    }
    val next = state.copy(
        disconnectAlertPending = false,
        disconnectAlertSent = true,
    )
    return next to listOf(
        EngineEffect.DisconnectAlert,
        EngineEffect.Log(EngineLogEvent.DISCONNECT_ALERT),
    )
}
