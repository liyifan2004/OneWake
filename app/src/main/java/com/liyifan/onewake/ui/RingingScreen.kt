// [INPUT]: 依赖 Compose Material3、foundation/gestures、ui.semantics、ui.graphics.Color、R.string、core 包 Alarm/OutputChannel/ConfirmPolicy、LightWakeScreen 的配色函数与 ui/theme 的 OneWakeTheme 语义色
// [OUTPUT]: 提供 RingingScreen（通道状态按语义色分级：耳机安全色、只震动文字次色、兜底外放警戒色）与 WakeConfirmButton（触摸与无障碍语义都需保持长按 1 秒才确认，可指定按钮尺寸供首页响铃卡复用），支持光唤醒暖色背景下的配色覆盖与「再睡 N 分钟」次要按钮（canSnooze 为 true 时显示，单击即可）
// [POS]: ui 包的响铃页纯展示组件。RingActivity 渲染它；通道提示随引擎当前输出通道变化并在耳机通道显示设备名；语义 onClick 与触摸共用同一长按时序，不能绕过 R6；光唤醒开启时以 lightProgress 延续渐变背景与深色内容，避免屏幕突然变黑；贪睡按钮与「关闭并停用此闹钟」明确区分，达上限时隐藏。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.ConfirmPolicy
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun RingingScreen(
    alarm: Alarm?,
    channel: OutputChannel,
    onConfirmed: () -> Unit,
    onDisarm: () -> Unit,
    modifier: Modifier = Modifier,
    headphoneDeviceName: String? = null,
    lightProgress: Float? = null,
    snoozeMinutes: Int = 0,
    canSnooze: Boolean = false,
    onSnooze: (() -> Unit)? = null,
) {
    val palette = ringingPalette(lightProgress)
    val channelColor = ringingChannelColor(channel, palette)
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = formatAlarmTimeOrPlaceholder(alarm),
                color = palette.onBackground,
                fontSize = 88.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            )
            Text(
                text = alarm?.label?.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default),
                color = palette.secondary,
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                text = channelText(channel, headphoneDeviceName),
                color = channelColor,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Box(modifier = Modifier.padding(top = 24.dp)) {
                WakeConfirmButton(
                    onConfirmed = onConfirmed,
                    trackColor = palette.confirmTrack,
                    textColor = palette.confirmText,
                    accentColor = palette.accent,
                )
            }
            Text(
                text = stringResource(R.string.ring_confirm_hint),
                color = palette.secondary,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (canSnooze && onSnooze != null && snoozeMinutes > 0) {
                SnoozeButton(minutes = snoozeMinutes, accent = palette.accent, onClick = onSnooze)
            }
            TextButton(onClick = onDisarm) {
                Text(
                    text = stringResource(R.string.action_disarm_and_disable),
                    color = palette.secondary,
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
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    buttonSize: Dp = CONFIRM_BUTTON_SIZE,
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
            .size(buttonSize)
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
        ConfirmButtonVisual(
            progress = holdState.progress,
            label = confirmLabel,
            trackColor = trackColor,
            textColor = textColor,
            accentColor = accentColor,
        )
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
private fun ConfirmButtonVisual(
    progress: Float,
    label: String,
    trackColor: Color,
    textColor: Color,
    accentColor: Color,
) {
    val primary = accentColor
    val track = trackColor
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
private fun SnoozeButton(minutes: Int, accent: Color, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = accent),
        border = BorderStroke(1.dp, accent.copy(alpha = SNOOZE_BORDER_ALPHA)),
    ) {
        Text(
            text = stringResource(R.string.ring_snooze_button, minutes),
            style = MaterialTheme.typography.titleMedium,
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

private data class RingingPalette(
    val background: Color,
    val onBackground: Color,
    val secondary: Color,
    val accent: Color,
    val confirmTrack: Color,
    val confirmText: Color,
    val channelText: Color,
)

@Composable
private fun ringingChannelColor(channel: OutputChannel, palette: RingingPalette): Color {
    if (palette.channelText != Color.Unspecified) {
        return palette.channelText
    }
    return when (channel) {
        OutputChannel.HEADPHONE -> OneWakeTheme.colors.safe
        OutputChannel.SPEAKER -> OneWakeTheme.colors.warning
        OutputChannel.VIBRATE, OutputChannel.NONE -> OneWakeTheme.colors.textSecondary
    }
}

@Composable
private fun ringingPalette(lightProgress: Float?): RingingPalette {
    if (lightProgress == null) {
        return RingingPalette(
            background = MaterialTheme.colorScheme.background,
            onBackground = MaterialTheme.colorScheme.onBackground,
            secondary = MaterialTheme.colorScheme.onSurfaceVariant,
            accent = MaterialTheme.colorScheme.primary,
            confirmTrack = MaterialTheme.colorScheme.surfaceVariant,
            confirmText = MaterialTheme.colorScheme.onSurface,
            channelText = Color.Unspecified,
        )
    }
    val content = lightContentColor(lightProgress)
    return RingingPalette(
        background = lightBackgroundColor(lightProgress),
        onBackground = content,
        secondary = content.copy(alpha = SECONDARY_ALPHA),
        accent = content,
        confirmTrack = content.copy(alpha = CONFIRM_TRACK_ALPHA),
        confirmText = content,
        channelText = content,
    )
}

private val CONFIRM_BUTTON_SIZE = 200.dp
private val RING_STROKE_WIDTH = 10.dp
private const val SECONDARY_ALPHA = 0.78f
private const val CONFIRM_TRACK_ALPHA = 0.14f
private const val SNOOZE_BORDER_ALPHA = 0.55f
