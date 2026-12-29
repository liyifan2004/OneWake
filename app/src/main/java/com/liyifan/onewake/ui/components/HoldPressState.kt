// [INPUT]: 依赖 Compose Foundation gestures/pointerInput、runtime 状态与 withFrameMillis、core 包 ConfirmPolicy
// [OUTPUT]: 提供 HoldPressState、rememberHoldPressState()、HoldPressTimerEffect(state, holdMillis, onCompleted) 与 Modifier.holdPressGesture(onPressStart, onPressEnd)
// [POS]: ui/components 的长按门槛基础。RingingScreen 的「我醒了」与 LightWakeScreen 的「停止光唤醒」共用同一条 1 秒长按时序，触摸手势与无障碍语义都不能绕过门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.liyifan.onewake.core.rules.ConfirmPolicy

class HoldPressState internal constructor() {
    var pressed by mutableStateOf(false)
        private set
    var holdSession by mutableIntStateOf(0)
        private set
    var progress by mutableFloatStateOf(0f)
        internal set

    fun begin() {
        if (!pressed) {
            progress = 0f
            pressed = true
            holdSession++
        }
    }

    fun cancel() {
        pressed = false
        progress = 0f
    }
}

@Composable
fun rememberHoldPressState(): HoldPressState = remember { HoldPressState() }

@Composable
fun HoldPressTimerEffect(
    state: HoldPressState,
    holdMillis: Long = ConfirmPolicy.REQUIRED_HOLD_MILLIS,
    onCompleted: () -> Unit,
) {
    val currentOnCompleted by rememberUpdatedState(onCompleted)
    LaunchedEffect(state.holdSession) {
        if (state.holdSession == 0) {
            return@LaunchedEffect
        }
        var startFrameMillis = -1L
        var completed = false
        while (state.pressed) {
            withFrameMillis { frameMillis ->
                if (startFrameMillis < 0) {
                    startFrameMillis = frameMillis
                }
                val elapsed = (frameMillis - startFrameMillis).coerceAtLeast(0L)
                state.progress = (elapsed.toFloat() / holdMillis).coerceIn(0f, 1f)
                if (elapsed >= holdMillis) {
                    completed = true
                    state.progress = 1f
                    state.cancel()
                }
            }
        }
        if (completed) {
            currentOnCompleted()
        }
    }
}

fun Modifier.holdPressGesture(
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        onPressStart()
        waitForUpOrCancellation()
        onPressEnd()
    }
}
