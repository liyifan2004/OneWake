// [INPUT]: 依赖 Compose Material3、foundation/gestures、ui.semantics、R.string、core 包 Alarm/OutputChannel/ConfirmPolicy
// [OUTPUT]: 提供 RingingScreen 与 WakeConfirmButton（触摸与无障碍语义都需保持长按 1 秒才确认）
// [POS]: ui 包的响铃页纯展示组件。RingActivity 渲染它；通道提示随引擎当前输出通道变化并在耳机通道显示设备名；语义 onClick 与触摸共用同一长按时序，不能绕过 R6。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.ConfirmPolicy

@Composable
fun RingingScreen(
    alarm: Alarm?,
    channel: OutputChannel,
    onConfirmed: () -> Unit,
    onDisarm: () -> Unit,
    modifier: Modifier = Modifier,
    headphoneDeviceName: String? = null,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = formatAlarmTime(alarm),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 88.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                text = alarm?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = channelText(channel, headphoneDeviceName),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Box(modifier = Modifier.padding(top = 24.dp)) {
                WakeConfirmButton(onConfirmed = onConfirmed)
            }
            Text(
                text = stringResource(R.string.ring_confirm_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
            TextButton(onClick = onDisarm) {
                Text(
                    text = stringResource(R.string.action_disarm_and_disable),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun WakeConfirmButton(
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
    holdMillis: Long = ConfirmPolicy.REQUIRED_HOLD_MILLIS,
) {
    val holdState = remember { ConfirmHoldState() }
    val currentOnConfirmed by rememberUpdatedState(onConfirmed)
    val confirmLabel = stringResource(R.string.action_confirm)

    HoldTimerEffect(
        state = holdState,
        holdMillis = holdMillis,
        onCompleted = { currentOnConfirmed() },
    )

    Box(
        modifier = modifier
            .size(CONFIRM_BUTTON_SIZE)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = confirmLabel
                onClick(label = confirmLabel) {
                    holdState.begin()
                    true
                }
            }
            .confirmHoldGesture(
                onPressStart = holdState::begin,
                onPressEnd = holdState::cancel,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ConfirmButtonVisual(progress = holdState.progress, label = confirmLabel)
    }
}

private class ConfirmHoldState {
    var pressed by mutableStateOf(false)
    var holdSession by mutableIntStateOf(0)
    var progress by mutableFloatStateOf(0f)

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
private fun HoldTimerEffect(
    state: ConfirmHoldState,
    holdMillis: Long,
    onCompleted: () -> Unit,
) {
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
            onCompleted()
        }
    }
}

private fun Modifier.confirmHoldGesture(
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

@Composable
private fun ConfirmButtonVisual(progress: Float, label: String) {
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceVariant
    val textColor = MaterialTheme.colorScheme.onSurface
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(color = track)
            val strokeWidth = RING_STROKE_WIDTH.toPx()
            if (progress > 0f) {
                drawArc(
                    color = primary,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                    size = androidx.compose.ui.geometry.Size(
                        size.width - strokeWidth,
                        size.height - strokeWidth,
                    ),
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = label,
            color = textColor,
            fontSize = 28.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun channelText(channel: OutputChannel, headphoneDeviceName: String?): String {
    val name = headphoneDeviceName?.takeIf { it.isNotBlank() }
    return if (channel == OutputChannel.HEADPHONE && name != null) {
        stringResource(R.string.ring_text_headphone_named, name)
    } else {
        stringResource(channelTextRes(channel))
    }
}

private fun channelTextRes(channel: OutputChannel): Int = when (channel) {
    OutputChannel.HEADPHONE -> R.string.ring_text_headphone
    OutputChannel.VIBRATE -> R.string.ring_text_vibrate
    OutputChannel.SPEAKER -> R.string.ring_text_speaker
    OutputChannel.NONE -> R.string.ring_text_none
}

private fun formatAlarmTime(alarm: Alarm?): String {
    if (alarm == null) {
        return "--:--"
    }
    return "%02d:%02d".format(alarm.hour, alarm.minute)
}

private val CONFIRM_BUTTON_SIZE = 200.dp
private val RING_STROKE_WIDTH = 10.dp
