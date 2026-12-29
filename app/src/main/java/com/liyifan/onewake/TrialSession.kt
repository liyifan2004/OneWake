// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/Alarm/Mode/RouteState、platform 包 AlarmOutput/AlarmOutputController、AppContainer、TrialPhase 与 Compose mutableStateOf
// [OUTPUT]: 提供 TrialSession：10 秒倒计时后的试跑引擎会话，严格静音模式保证绝不触发兜底扬声器，暴露当前路由对应的预测通道「耳机响/只震动」并随路由变化刷新；结束或进入后台时停止输出并恢复试跑调高的音量
// [POS]: app 模块的试跑状态持有者。TrialRoute 驱动其生命周期并按阶段渲染 TrialScreen；输出通过 AlarmOutput 接口注入以便测试。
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
import com.liyifan.onewake.platform.AlarmOutput
import com.liyifan.onewake.platform.AlarmOutputController
import com.liyifan.onewake.ui.TRIAL_COUNTDOWN_SECONDS
import com.liyifan.onewake.ui.TrialPhase
import com.liyifan.onewake.ui.trialPredictedChannel

class TrialSession(
    private val container: AppContainer,
    private val alarm: Alarm,
    context: Context,
    private val output: AlarmOutput = AlarmOutputController(context, container.eventLog, container.routeDetector),
) {
    var phase by mutableStateOf(TrialPhase.COUNTDOWN)
        private set
    var secondsLeft by mutableIntStateOf(TRIAL_COUNTDOWN_SECONDS)
        private set
    var channel by mutableStateOf(OutputChannel.NONE)
        private set
    var predictedChannel by mutableStateOf(OutputChannel.VIBRATE)
        private set

    private val trialAlarm = alarm.copy(mode = Mode.STRICT_SILENT)
    private var engineState = SessionState()

    init {
        predictedChannel = trialPredictedChannel(container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers))
    }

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
        dispatch(EngineEvent.RouteChanged(container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers)))
        dispatch(EngineEvent.Start)
        container.eventLog.record("TRIAL_STARTED", alarm.id)
        phase = TrialPhase.SIMULATING
    }

    fun onRouteChanged(route: RouteState) {
        predictedChannel = trialPredictedChannel(route)
        if (phase == TrialPhase.SIMULATING) {
            dispatch(EngineEvent.RouteChanged(route))
        }
    }

    fun finishSimulation() {
        if (phase != TrialPhase.SIMULATING) {
            return
        }
        stopOutput()
        container.eventLog.record("TRIAL_FINISHED", alarm.id)
        phase = TrialPhase.FINISHED
    }

    fun stopFromBackground() {
        if (phase == TrialPhase.FINISHED) {
            return
        }
        stopOutput()
        container.eventLog.record("TRIAL_STOPPED", alarm.id)
        phase = TrialPhase.FINISHED
    }

    fun cleanup() {
        stopOutput()
    }

    private fun stopOutput() {
        output.stopAll()
        output.restoreRaisedVolume()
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
                output.stopAll()
                channel = OutputChannel.NONE
            }
            is EngineEffect.Log -> container.eventLog.record("TRIAL_${effect.event.name}", alarm.id)
            EngineEffect.DisconnectAlert -> output.vibrateOnce()
            EngineEffect.CancelDeadline -> Unit
            is EngineEffect.ScheduleSnooze -> Unit
        }
    }

    private fun startOutput(output: OutputChannel) {
        if (output == OutputChannel.SPEAKER) {
            return
        }
        channel = output
        this.output.start(output, trialAlarm)
    }
}
