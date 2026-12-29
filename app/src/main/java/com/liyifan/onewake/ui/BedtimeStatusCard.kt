// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/Mode/VolumePolicy、AlarmFormatting、AlarmSummaryText 与 ui/components 的 OneWakeCard/OneWakeSecondaryButton/OneWakeTextButton/OneWakeStatusChip
// [OUTPUT]: 提供 BedtimeStatusCard 睡前状态卡（单行主信息：下一个闹钟时间 + 备注；芯片行：耳机/未连耳机 · 只震动、永不外放/兜底、音量增量或 ✓；降级提示；次按钮「试跑」），无启用闹钟时只显示一条提示并隐藏芯片行与禁用试跑
// [POS]: ui 包的首页顶部状态卡。实时路由与音量由 MainActivity 计算后传入；本文件只负责展示与回调；主信息为琥珀唯一主信息，状态芯片按安全/警戒/文字层级分色。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.rules.VolumePolicy
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.OneWakeStatusChip
import com.liyifan.onewake.ui.components.OneWakeTextButton
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun BedtimeStatusCard(
    status: BedtimeStatusUi,
    onOpenPermissions: () -> Unit,
    onStartTrial: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OneWakeCard(modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        val nextAlarm = status.nextAlarm
        NextAlarmLine(alarm = nextAlarm)
        if (nextAlarm != null) {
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
        OneWakeSecondaryButton(
            text = stringResource(R.string.status_trial_button),
            onClick = onStartTrial,
            enabled = nextAlarm != null,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}

@Composable
private fun NextAlarmLine(alarm: Alarm?) {
    if (alarm == null) {
        Text(
            text = stringResource(R.string.status_no_alarm),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    val text = if (alarm.label.isBlank()) {
        stringResource(R.string.status_next_alarm_no_label, formatAlarmTime(alarm.hour, alarm.minute))
    } else {
        stringResource(R.string.status_next_alarm, formatAlarmTime(alarm.hour, alarm.minute), alarm.label)
    }
    Text(
        text = text,
        color = OneWakeTheme.colors.brand,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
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
    val colors = OneWakeTheme.colors
    val name = deviceName?.takeIf { it.isNotBlank() }
    val connectionChip = when {
        connected && name != null -> stringResource(R.string.status_chip_headphone_named, name)
        connected -> stringResource(R.string.status_chip_headphone)
        else -> stringResource(R.string.status_chip_no_headphone)
    }
    val ruleChip = alarmStatusRuleChip(alarm)
    val ruleColor = if (alarmNeverExternal(alarm)) colors.safe else colors.warning
    val volumeChip = volumeChipText(percent = alarmVolumePercent, autoVolume = alarm.autoVolume)
    val volumeOk = alarmVolumePercent >= VolumePolicy.SAFE_ALARM_VOLUME_PERCENT
    val volumeColor = if (volumeOk) colors.safe else colors.textSecondary
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OneWakeStatusChip(
            text = connectionChip,
            color = if (connected) colors.safe else colors.textSecondary,
        )
        OneWakeStatusChip(text = ruleChip, color = ruleColor)
        OneWakeStatusChip(text = volumeChip, color = volumeColor)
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
            color = OneWakeTheme.colors.warning,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        OneWakeTextButton(
            text = stringResource(R.string.home_exact_alarm_degraded_action),
            onClick = onOpenPermissions,
        )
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
