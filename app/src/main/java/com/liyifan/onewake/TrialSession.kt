// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/Alarm/Mode/RouteState、AlarmOutputController、AppContainer、TrialPhase 与 Compose mutableStateOf
// [OUTPUT]: 提供 TrialSession：10 秒倒计时后的试跑引擎会话，严格静音模式保证绝不触发兜底扬声器
// [POS]: app 模块的试跑状态持有者。TrialRoute 驱动其生命周期并按阶段渲染 TrialScreen。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.liyifan.onewake.core.engine.EngineEffect
import com.liyifan.onewake.core.engine.EngineEvent
import com.liyifan.onewake.core.engine.SessionState
import com.liyifan.onewake.core.engine.reduce
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.platform.AlarmOutputController
import com.liyifan.onewake.ui.TrialPhase

class TrialSession(
    private val container: AppContainer,
    private val alarm: Alarm,
    context: Context,
) {
    var phase by mutableStateOf(TrialPhase.COUNTDOWN)
        private set
    var secondsLeft by mutableIntStateOf(TRIAL_COUNTDOWN_SECONDS)
        private set
    var channel by mutableStateOf(OutputChannel.NONE)
        private set

    private val outputController = AlarmOutputController(context, container.eventLog, container.routeDetector)
    private val trialAlarm = alarm.copy(mode = Mode.STRICT_SILENT)
    private var engineState = SessionState()

    fun tickCountdown() {
        if (phase == TrialPhase.COUNTDOWN) {
            secondsLeft = (secondsLeft - 1).coerceAtLeast(0)
        }
    }

    fun startSimulation() {
        if (phase != TrialPhase.COUNTDOWN) {
            return
        }
        engineState = SessionState()
        dispatch(EngineEvent.Arm(trialAlarm))
        dispatch(EngineEvent.RouteChanged(container.routeDetector.currentRoute()))
        dispatch(EngineEvent.Start)
        container.eventLog.record("TRIAL_STARTED", alarm.id)
        phase = TrialPhase.SIMULATING
    }

    fun onRouteChanged(route: RouteState) {
        if (phase == TrialPhase.SIMULATING) {
            dispatch(EngineEvent.RouteChanged(route))
        }
    }

    fun finishSimulation() {
        if (phase != TrialPhase.SIMULATING) {
            return
        }
        outputController.stopAll()
        channel = OutputChannel.NONE
        container.eventLog.record("TRIAL_FINISHED", alarm.id)
        phase = TrialPhase.FINISHED
    }

    fun cleanup() {
        outputController.stopAll()
        channel = OutputChannel.NONE
    }

    private fun dispatch(event: EngineEvent) {
        val (nextState, effects) = reduce(engineState, event)
        engineState = nextState
        effects.forEach { effect -> applyEffect(effect) }
    }

    private fun applyEffect(effect: EngineEffect) {
        when (effect) {
            is EngineEffect.StartOutput -> startOutput(effect.channel)
            EngineEffect.StopOutput -> {
                outputController.stopAll()
                channel = OutputChannel.NONE
            }
            is EngineEffect.Log -> container.eventLog.record("TRIAL_${effect.event.name}", alarm.id)
            EngineEffect.DisconnectAlert -> outputController.vibrateOnce()
            EngineEffect.CancelDeadline -> Unit
        }
    }

    private fun startOutput(output: OutputChannel) {
        if (output == OutputChannel.SPEAKER) {
            return
        }
        channel = output
        outputController.start(output, trialAlarm)
    }

    companion object {
        private const val TRIAL_COUNTDOWN_SECONDS = 10
    }
}
