// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/Mode/VolumePolicy、AlarmFormatting 与 AlarmSummaryText
// [OUTPUT]: 提供 BedtimeStatusCard 睡前状态卡（标题、07:30 起床与重复小字两行摘要、芯片行：耳机/未连耳机 · 只震动、兜底/永不外放/无兜底、音量增量或 ✓，降级提示，试跑按钮）；无启用闹钟时只显示一次提示并隐藏摘要与芯片行
// [POS]: ui 包的首页顶部状态卡。实时路由与音量由 MainActivity 计算后传入；本文件只负责展示与回调。重复与规则短文案来自 AlarmSummaryText。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.rules.VolumePolicy

@Composable
fun BedtimeStatusCard(
    status: BedtimeStatusUi,
    onOpenPermissions: () -> Unit,
    onStartTrial: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.status_card_title),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            val nextAlarm = status.nextAlarm
            NextAlarmLine(alarm = nextAlarm)
            if (nextAlarm != null) {
                Text(
                    text = repeatSummary(nextAlarm),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
                StatusChipRow(
                    connected = status.headphoneConnected,
                    deviceName = status.headphoneDeviceName,
                    alarm = nextAlarm,
                    alarmVolumePercent = status.alarmVolumePercent,
                )
            }
            if (status.exactAlarmDegraded) {
                DegradedLine(onOpenPermissions = onOpenPermissions)
            }
            Button(
                onClick = onStartTrial,
                enabled = status.nextAlarm != null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = stringResource(R.string.status_trial_button), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NextAlarmLine(alarm: Alarm?) {
    val text = if (alarm == null) {
        stringResource(R.string.status_no_alarm)
    } else if (alarm.label.isBlank()) {
        stringResource(R.string.status_next_alarm_no_label, formatAlarmTime(alarm.hour, alarm.minute))
    } else {
        stringResource(R.string.status_next_alarm, formatAlarmTime(alarm.hour, alarm.minute), alarm.label)
    }
    Text(
        text = text,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatusChipRow(
    connected: Boolean,
    deviceName: String?,
    alarm: Alarm,
    alarmVolumePercent: Int,
) {
    val name = deviceName?.takeIf { it.isNotBlank() }
    val connectionChip = when {
        connected && name != null -> stringResource(R.string.status_chip_headphone_named, name)
        connected -> stringResource(R.string.status_chip_headphone)
        else -> stringResource(R.string.status_chip_no_headphone)
    }
    val ruleChip = alarmStatusRuleChip(alarm)
    val volumeChip = volumeChipText(percent = alarmVolumePercent, autoVolume = alarm.autoVolume)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(connectionChip, ruleChip, volumeChip).forEach { chip ->
            StatusChip(text = chip)
        }
    }
}

@Composable
private fun StatusChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun DegradedLine(onOpenPermissions: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.home_exact_alarm_degraded),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onOpenPermissions) {
            Text(text = stringResource(R.string.home_exact_alarm_degraded_action))
        }
    }
}

@Composable
private fun volumeChipText(percent: Int, autoVolume: Boolean): String {
    val safe = VolumePolicy.SAFE_ALARM_VOLUME_PERCENT
    return when {
        autoVolume && percent < safe -> stringResource(R.string.status_chip_volume_raise, percent, safe)
        percent >= safe -> stringResource(R.string.status_chip_volume_ok, percent)
        else -> stringResource(R.string.status_chip_volume_plain, percent)
    }
}
