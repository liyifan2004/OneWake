// [INPUT]: 依赖 Compose Material3、R.string、core 包 Alarm/Mode/VolumePolicy 与 AlarmFormatting
// [OUTPUT]: 提供 BedtimeStatusCard 睡前状态卡（实时路由与耳机设备名、将如何响、音量状态、降级提示、试跑按钮）；无启用闹钟时只显示一次提示并隐藏规则与音量行
// [POS]: ui 包的首页顶部状态卡。实时路由与音量由 MainActivity 计算后传入；本文件只负责展示与回调。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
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
import com.liyifan.onewake.core.model.Mode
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
                    text = ringPlanText(
                        connected = status.headphoneConnected,
                        deviceName = status.headphoneDeviceName,
                        alarm = nextAlarm,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = volumeText(
                        percent = status.alarmVolumePercent,
                        autoVolume = nextAlarm.autoVolume,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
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
private fun ringPlanText(connected: Boolean, deviceName: String?, alarm: Alarm): String {
    val name = deviceName?.takeIf { it.isNotBlank() }
    return if (connected && name != null) {
        namedRingPlanText(name = name, alarm = alarm)
    } else {
        ringPlanText(connected = connected, alarm = alarm)
    }
}

@Composable
private fun namedRingPlanText(name: String, alarm: Alarm): String {
    val strict = alarm.mode == Mode.STRICT_SILENT
    val hasFallback = !strict && alarm.effectiveDeadlineMinutes() > 0
    return when {
        hasFallback -> stringResource(
            R.string.status_ring_headphone_fallback_named,
            name,
            formatDeadlineTime(alarm),
        )
        strict -> stringResource(R.string.status_ring_headphone_strict_named, name)
        else -> stringResource(R.string.status_ring_headphone_no_fallback_named, name)
    }
}

@Composable
private fun ringPlanText(connected: Boolean, alarm: Alarm): String {
    val strict = alarm.mode == Mode.STRICT_SILENT
    val hasFallback = !strict && alarm.effectiveDeadlineMinutes() > 0
    return when {
        connected && hasFallback -> stringResource(
            R.string.status_ring_headphone_fallback,
            formatDeadlineTime(alarm),
        )
        connected && strict -> stringResource(R.string.status_ring_headphone_strict)
        connected -> stringResource(R.string.status_ring_headphone_no_fallback)
        hasFallback -> stringResource(
            R.string.status_ring_no_headphone_fallback,
            formatDeadlineTime(alarm),
        )
        strict -> stringResource(R.string.status_ring_no_headphone_strict)
        else -> stringResource(R.string.status_ring_no_headphone_fallback)
    }
}

@Composable
private fun volumeText(percent: Int, autoVolume: Boolean): String {
    val safe = VolumePolicy.SAFE_ALARM_VOLUME_PERCENT
    return when {
        autoVolume && percent < safe -> stringResource(R.string.status_volume_raise, percent, safe)
        percent >= safe -> stringResource(R.string.status_volume_ok, percent)
        else -> stringResource(R.string.status_volume_plain, percent)
    }
}
