// [INPUT]: 依赖 Compose Material3、foundation/gestures、ui.semantics、R.string、core 包 Alarm/OutputChannel/ConfirmPolicy
// [OUTPUT]: 提供 RingingScreen 与 WakeConfirmButton（长按 1 秒确认）
// [POS]: ui 包的响铃页纯展示组件。RingActivity 渲染它；通道提示随引擎当前输出通道变化。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import android.os.SystemClock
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlinx.coroutines.withTimeoutOrNull

@Composable
fun RingingScreen(
    alarm: Alarm?,
    channel: OutputChannel,
    onConfirmed: () -> Unit,
    onDisarm: () -> Unit,
    modifier: Modifier = Modifier,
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
                text = stringResource(channelTextRes(channel)),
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
    var pressed by remember { mutableStateOf(false) }
    var pressStartMillis by remember { mutableLongStateOf(0L) }
    var progress by remember { mutableFloatStateOf(0f) }
    val confirmLabel = stringResource(R.string.action_confirm)

    LaunchedEffect(pressed, pressStartMillis) {
        if (!pressed) {
            progress = 0f
            return@LaunchedEffect
        }
        while (pressed) {
            val elapsed = SystemClock.uptimeMillis() - pressStartMillis
            progress = (elapsed.toFloat() / holdMillis).coerceIn(0f, 1f)
            withFrameMillis { }
        }
    }

    Box(
        modifier = modifier
            .size(CONFIRM_BUTTON_SIZE)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = confirmLabel
                onClick(label = confirmLabel) {
                    onConfirmed()
                    true
                }
            }
            .confirmHoldGesture(
                holdMillis = holdMillis,
                onPressStart = {
                    pressStartMillis = SystemClock.uptimeMillis()
                    pressed = true
                },
                onPressEnd = {
                    pressed = false
                    progress = 0f
                },
                onConfirmed = onConfirmed,
            ),
        contentAlignment = Alignment.Center,
    ) {
        ConfirmButtonVisual(progress = progress, label = confirmLabel)
    }
}

private fun Modifier.confirmHoldGesture(
    holdMillis: Long,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    onConfirmed: () -> Unit,
): Modifier = pointerInput(holdMillis) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        onPressStart()
        var endedBeforeTimeout = false
        withTimeoutOrNull(holdMillis) {
            waitForUpOrCancellation()
            endedBeforeTimeout = true
        }
        onPressEnd()
        if (!endedBeforeTimeout) {
            onConfirmed()
        }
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
