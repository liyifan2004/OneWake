// [INPUT]: 依赖 Compose Foundation/Material3、R.string、R.drawable 图标、core 包 Alarm/OutputChannel、TrialPhase 与 ui/components 的 OneWakeSecondaryButton、ui/theme 的 OneWakeTheme 语义色
// [OUTPUT]: 提供 TrialScreen 纯展示组件（倒计时环形进度 + 数字带「秒」单位与「10 秒后自动开始 / 结束后自动停止」两行说明 + 预测「将按：耳机响/只震动」、试跑中安全状态带图标、试跑中与倒计时均提供次按钮「取消」出口、试跑完成页「返回」为次按钮）；「试跑不会外放兜底」为文字次色小字说明；导出 TRIAL_STATUS_ICON_TAG 供实测
// [POS]: ui 包的试跑页。TrialRoute 驱动阶段变化；本文件只展示当前阶段与预测通道，不复述「试跑」文案；安全状态图标与响铃页共用同一套 ic_headphone/ic_vibrate/ic_speaker。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun TrialScreen(
    phase: TrialPhase,
    secondsLeft: Int,
    channel: OutputChannel,
    alarm: Alarm?,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    predictedChannel: OutputChannel = OutputChannel.VIBRATE,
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
                text = stringResource(trialTitleRes(phase)),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            if (alarm != null) {
                Text(
                    text = trialAlarmSummary(alarm),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            when (phase) {
                TrialPhase.COUNTDOWN -> CountdownContent(
                    secondsLeft = secondsLeft,
                    predictedChannel = predictedChannel,
                    onExit = onExit,
                )
                TrialPhase.SIMULATING -> SimulatingContent(channel = channel, onExit = onExit)
                TrialPhase.FINISHED -> FinishedContent(onExit = onExit)
            }
            Text(
                text = stringResource(R.string.trial_no_speaker_note),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun trialAlarmSummary(alarm: Alarm): String {
    val label = alarm.label.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default)
    return stringResource(
        R.string.trial_alarm_summary,
        formatAlarmTime(alarm.hour, alarm.minute),
        label,
    )
}

private fun trialTitleRes(phase: TrialPhase): Int = when (phase) {
    TrialPhase.COUNTDOWN -> R.string.trial_title
    TrialPhase.SIMULATING -> R.string.trial_simulating_title
    TrialPhase.FINISHED -> R.string.trial_finished_title
}

@Composable
private fun CountdownContent(
    secondsLeft: Int,
    predictedChannel: OutputChannel,
    onExit: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CountdownRing(secondsLeft = secondsLeft)
        val headphone = predictedChannel == OutputChannel.HEADPHONE
        Text(
            text = stringResource(
                if (headphone) R.string.trial_prediction_headphone else R.string.trial_prediction_vibrate,
            ),
            color = if (headphone) OneWakeTheme.colors.safe else OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.titleMedium,
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(R.string.trial_countdown_auto_start),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = stringResource(R.string.trial_countdown_auto_stop),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        OneWakeSecondaryButton(
            text = stringResource(R.string.trial_cancel),
            onClick = onExit,
        )
    }
}

@Composable
private fun CountdownRing(secondsLeft: Int) {
    val colors = OneWakeTheme.colors
    val progress = (secondsLeft.toFloat() / TRIAL_COUNTDOWN_SECONDS).coerceIn(0f, 1f)
    val countdownText = stringResource(R.string.trial_countdown_seconds, secondsLeft)
    val numberEnd = countdownText.indexOf(secondsLeft.toString()) + secondsLeft.toString().length
    val styledCountdown = buildAnnotatedString {
        append(countdownText)
        if (numberEnd in 1 until countdownText.length) {
            addStyle(SpanStyle(fontSize = COUNTDOWN_UNIT_FONT_SIZE), start = numberEnd, end = countdownText.length)
        }
    }
    Box(
        modifier = Modifier.size(COUNTDOWN_RING_SIZE),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = COUNTDOWN_RING_STROKE.toPx()
            val radius = size.minDimension / 2f - stroke / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                color = colors.surfaceBorder,
                radius = radius,
                center = center,
                style = Stroke(width = stroke),
            )
            if (progress > 0f) {
                drawArc(
                    color = colors.brand,
                    startAngle = START_ANGLE,
                    sweepAngle = FULL_CIRCLE_DEGREES * progress,
                    useCenter = false,
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = styledCountdown,
            color = colors.brand,
            fontSize = COUNTDOWN_FONT_SIZE,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SimulatingContent(channel: OutputChannel, onExit: () -> Unit) {
    val color = trialChannelColor(channel)
    val iconRes = trialChannelIconRes(channel)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(STATUS_ICON_SPACING),
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier
                        .size(STATUS_ICON_SIZE)
                        .testTag(TRIAL_STATUS_ICON_TAG),
                )
            }
            Text(
                text = stringResource(trialChannelRes(channel)),
                color = color,
                style = MaterialTheme.typography.titleLarge,
            )
        }
        OneWakeSecondaryButton(
            text = stringResource(R.string.trial_cancel),
            onClick = onExit,
        )
    }
}

@Composable
private fun FinishedContent(onExit: () -> Unit) {
    OneWakeSecondaryButton(
        text = stringResource(R.string.trial_back),
        onClick = onExit,
    )
}

@Composable
private fun trialChannelColor(channel: OutputChannel): Color = when (channel) {
    OutputChannel.HEADPHONE -> OneWakeTheme.colors.safe
    OutputChannel.VIBRATE, OutputChannel.NONE, OutputChannel.SPEAKER -> OneWakeTheme.colors.textSecondary
}

private fun trialChannelRes(channel: OutputChannel): Int = when (channel) {
    OutputChannel.HEADPHONE -> R.string.ring_text_headphone
    OutputChannel.VIBRATE -> R.string.ring_text_vibrate
    OutputChannel.SPEAKER, OutputChannel.NONE -> R.string.trial_channel_none
}

private fun trialChannelIconRes(channel: OutputChannel): Int? = when (channel) {
    OutputChannel.HEADPHONE -> R.drawable.ic_headphone
    OutputChannel.VIBRATE -> R.drawable.ic_vibrate
    OutputChannel.SPEAKER -> R.drawable.ic_speaker
    OutputChannel.NONE -> null
}

internal const val TRIAL_STATUS_ICON_TAG = "trial_status_icon"
private val COUNTDOWN_RING_SIZE = 180.dp
private val COUNTDOWN_RING_STROKE = 8.dp
private val COUNTDOWN_FONT_SIZE = 60.sp
private val COUNTDOWN_UNIT_FONT_SIZE = 22.sp
private val STATUS_ICON_SIZE = 24.dp
private val STATUS_ICON_SPACING = 8.dp
private const val START_ANGLE = -90f
private const val FULL_CIRCLE_DEGREES = 360f
