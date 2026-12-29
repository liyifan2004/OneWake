// [INPUT]: 依赖 core 包 reduce/SessionState/EngineEvent/EngineEffect/Alarm/Mode/RouteState、AlarmOutputController、appContainer()、TrialScreen、系统路由广播与 Lifecycle
// [OUTPUT]: 提供 TrialRoute 可组合函数：驱动 TrialSession 的 10 秒倒计时、试跑预测通道刷新、10 秒自动结束与清理；ON_STOP 进入后台即停止试跑并返回
// [POS]: app 模块的试跑界面宿主。倒计时与试跑阶段监听路由广播以刷新预测通道并转交 TrialSession，10 秒试跑后自动结束，返回或进入后台时清理输出并恢复音量，按阶段渲染 TrialScreen。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.bluetooth.BluetoothA2dp
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.RouteState
import com.liyifan.onewake.ui.TrialPhase
import com.liyifan.onewake.ui.TrialScreen
import kotlinx.coroutines.delay

@Composable
fun TrialRoute(alarm: Alarm, onExit: () -> Unit) {
    val context = LocalContext.current
    val container = remember { context.appContainer() }
    val session = remember(alarm.id) { TrialSession(container, alarm, context) }
    val currentOnExit by rememberUpdatedState(onExit)

    StopTrialOnBackground(session = session, onStopped = currentOnExit)

    DisposableEffect(session, session.phase) {
        if (session.phase == TrialPhase.FINISHED) {
            return@DisposableEffect onDispose { }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context, intent: Intent) {
                val route = if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    RouteState.SPEAKER
                } else {
                    container.routeDetector.currentRoute(alarm.bluetoothDevicesAreSpeakers)
                }
                session.onRouteChanged(route)
            }
        }
        val filter = trialRouteFilter(context)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    DisposableEffect(session) {
        onDispose { session.cleanup() }
    }

    LaunchedEffect(session.phase) {
        when (session.phase) {
            TrialPhase.COUNTDOWN -> {
                while (session.phase == TrialPhase.COUNTDOWN && session.secondsLeft > 0) {
                    delay(MILLIS_PER_SECOND)
                    session.tickCountdown()
                }
                if (session.phase == TrialPhase.COUNTDOWN) {
                    session.startSimulation()
                }
            }
            TrialPhase.SIMULATING -> {
                delay(TRIAL_SIMULATION_MILLIS)
                session.finishSimulation()
            }
            TrialPhase.FINISHED -> Unit
        }
    }

    BackHandler {
        session.cleanup()
        currentOnExit()
    }

    TrialScreen(
        phase = session.phase,
        secondsLeft = session.secondsLeft,
        channel = session.channel,
        alarm = alarm,
        onExit = {
            session.cleanup()
            currentOnExit()
        },
        predictedChannel = session.predictedChannel,
    )
}

@Composable
private fun StopTrialOnBackground(session: TrialSession, onStopped: () -> Unit) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, session) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                session.stopFromBackground()
                onStopped()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}

private fun trialRouteFilter(context: Context): IntentFilter {
    val filter = IntentFilter().apply {
        addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        addAction(Intent.ACTION_HEADSET_PLUG)
    }
    val canReceiveBluetooth = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    if (canReceiveBluetooth) {
        filter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
    }
    return filter
}

private const val MILLIS_PER_SECOND = 1000L
private const val TRIAL_SIMULATION_MILLIS = 10_000L
