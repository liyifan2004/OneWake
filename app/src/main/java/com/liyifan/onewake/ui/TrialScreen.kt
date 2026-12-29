// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/OutputChannel、AlarmFormatting 与 ui/theme 的 OneWakeTheme 语义色
// [OUTPUT]: 提供 TrialScreen 纯展示组件（倒计时、试跑中、试跑完成）；试跑通道状态按语义色分级，说明文案用文字次色
// [POS]: ui 包的试跑页。TrialRoute 驱动阶段变化；本文件只展示并明示「试跑不会外放兜底」。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun TrialScreen(
    phase: TrialPhase,
    secondsLeft: Int,
    channel: OutputChannel,
    alarm: Alarm?,
    onExit: () -> Unit,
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
                text = stringResource(R.string.trial_title),
                color = MaterialTheme.colorScheme.onBackground,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            if (alarm != null) {
                Text(
                    text = stringResource(
                        R.string.trial_alarm_summary,
                        formatAlarmTime(alarm.hour, alarm.minute),
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            when (phase) {
                TrialPhase.COUNTDOWN -> CountdownContent(secondsLeft = secondsLeft, onExit = onExit)
                TrialPhase.SIMULATING -> SimulatingContent(channel = channel, onExit = onExit)
                TrialPhase.FINISHED -> FinishedContent(onExit = onExit)
            }
            Text(
                text = stringResource(R.string.trial_no_speaker_note),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun CountdownContent(secondsLeft: Int, onExit: () -> Unit) {
    Text(
        text = stringResource(R.string.trial_countdown_seconds, secondsLeft),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 96.sp,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(R.string.trial_countdown_text),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.bodyLarge,
    )
    TextButton(onClick = onExit) {
        Text(text = stringResource(R.string.trial_cancel))
    }
}

@Composable
private fun SimulatingContent(channel: OutputChannel, onExit: () -> Unit) {
    Text(
        text = stringResource(R.string.trial_simulating_title),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Text(
        text = stringResource(trialChannelRes(channel)),
        color = trialChannelColor(channel),
        style = MaterialTheme.typography.titleMedium,
    )
    Button(onClick = onExit) {
        Text(text = stringResource(R.string.trial_finish_button))
    }
}

@Composable
private fun FinishedContent(onExit: () -> Unit) {
    Text(
        text = stringResource(R.string.trial_finished_title),
        color = MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
    )
    Button(onClick = onExit) {
        Text(text = stringResource(R.string.trial_back))
    }
}

@Composable
private fun trialChannelColor(channel: OutputChannel): androidx.compose.ui.graphics.Color = when (channel) {
    OutputChannel.HEADPHONE -> OneWakeTheme.colors.safe
    OutputChannel.VIBRATE, OutputChannel.NONE, OutputChannel.SPEAKER -> OneWakeTheme.colors.textSecondary
}

private fun trialChannelRes(channel: OutputChannel): Int = when (channel) {
    OutputChannel.HEADPHONE -> R.string.trial_channel_headphone
    OutputChannel.VIBRATE -> R.string.trial_channel_vibrate
    OutputChannel.SPEAKER, OutputChannel.NONE -> R.string.trial_channel_none
}
