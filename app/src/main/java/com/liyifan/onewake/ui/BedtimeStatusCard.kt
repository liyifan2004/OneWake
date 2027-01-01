// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm/Mode/VolumePolicy、AlarmFormatting、AlarmSummaryText、LightWakeStatusBar 的 lightWakeActiveText 与 ui/components 的 OneWakeCard/OneWakeChipRow/OneWakeSecondaryButton/OneWakeStatusChip
// [OUTPUT]: 提供 BedtimeStatusCard 睡前状态卡（时间琥珀 40sp + 备注文字主色；光唤醒进行中时显示「光唤醒中 · 还有 N 分钟响铃」/「光唤醒中 · 即将响铃」+ 次按钮「回到光唤醒」与「停止光唤醒」；单行可横向滚动芯片行只放实时状态：耳机/未连耳机 · 只震动、永不外放/兜底时刻（文字次色）、音量（无对勾）、光唤醒布防；精确闹钟降级提示 + 次按钮「去开启」；通知缺失/系统通知关闭告警 + 次按钮「去开启」（NOTIFICATION_FIX_ACTION_TAG）；次按钮「试跑」），无启用闹钟时只显示一条提示并隐藏芯片行与禁用试跑
// [POS]: ui 包的首页顶部状态卡。实时路由、音量与通知状态由 MainActivity 计算后传入；本文件只负责展示与回调；状态芯片按安全/警戒/文字层级分色，预约兜底用文字次色，警戒色只留给真正兜底外放。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.rules.VolumePolicy
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeChipRow
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.OneWakeStatusChip
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun BedtimeStatusCard(
    status: BedtimeStatusUi,
    onOpenPermissions: () -> Unit,
    onStartTrial: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLightWake: () -> Unit = {},
    onStopLightWake: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
) {
    OneWakeCard(modifier = modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        val nextAlarm = status.nextAlarm
        val lightWakeActive = status.lightWakeActive
        NextAlarmBlock(alarm = nextAlarm)
        if (lightWakeActive != null) {
            LightWakeActiveBlock(
                active = lightWakeActive,
                onOpenLightWake = onOpenLightWake,
                onStopLightWake = onStopLightWake,
            )
        }
        if (nextAlarm != null) {
            StatusChipRow(
                connected = status.headphoneConnected,
                deviceName = status.headphoneDeviceName,
                alarm = nextAlarm,
                alarmVolumePercent = status.alarmVolumePercent,
                lightWakeActive = lightWakeActive != null,
            )
        }
        if (status.exactAlarmDegraded) {
            DegradedBlock(onOpenPermissions = onOpenPermissions)
        }
        NotificationBlockedBlock(
            blocked = status.notificationBlocked,
            onOpenNotificationSettings = onOpenNotificationSettings,
        )
        OneWakeSecondaryButton(
            text = stringResource(R.string.status_trial_button),
            onClick = onStartTrial,
            enabled = nextAlarm != null,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}

@Composable
private fun NextAlarmBlock(alarm: Alarm?) {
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
    Column(verticalArrangement = Arrangement.spacedBy(STATUS_TIME_LABEL_SPACING)) {
        Text(
            text = formatAlarmTime(alarm.hour, alarm.minute),
            color = OneWakeTheme.colors.brand,
            fontSize = STATUS_TIME_FONT_SIZE,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (alarm.label.isNotBlank()) {
            Text(
                text = alarm.label,
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LightWakeActiveBlock(
    active: LightWakeActiveUi,
    onOpenLightWake: () -> Unit,
    onStopLightWake: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(LIGHT_WAKE_ACTION_SPACING)) {
        Text(
            text = lightWakeActiveText(active),
            color = OneWakeTheme.colors.textPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        OneWakeSecondaryButton(
            text = stringResource(R.string.light_wake_open),
            onClick = onOpenLightWake,
            modifier = Modifier.align(Alignment.Start),
        )
        OneWakeSecondaryButton(
            text = stringResource(R.string.light_wake_stop),
            onClick = onStopLightWake,
            modifier = Modifier.align(Alignment.Start),
        )
    }
}

@Composable
private fun StatusChipRow(
    connected: Boolean,
    deviceName: String?,
    alarm: Alarm,
    alarmVolumePercent: Int,
    lightWakeActive: Boolean,
) {
    val colors = OneWakeTheme.colors
    val name = deviceName?.takeIf { it.isNotBlank() }
    val connectionChip = when {
        connected && name != null -> stringResource(R.string.status_chip_headphone_named, name)
        connected -> stringResource(R.string.status_chip_headphone)
        else -> stringResource(R.string.status_chip_no_headphone)
    }
    val ruleChip = alarmStatusRuleChip(alarm)
    val ruleColor = if (alarmNeverExternal(alarm)) colors.safe else colors.textSecondary
    val volumeChip = volumeChipText(percent = alarmVolumePercent, autoVolume = alarm.autoVolume)
    val volumeOk = alarmVolumePercent >= VolumePolicy.SAFE_ALARM_VOLUME_PERCENT
    val volumeColor = if (volumeOk) colors.safe else colors.textSecondary
    OneWakeChipRow(
        modifier = Modifier.fillMaxWidth(),
        fadeColor = colors.surfaceCard,
    ) {
        OneWakeStatusChip(
            text = connectionChip,
            color = if (connected) colors.safe else colors.textSecondary,
        )
        OneWakeStatusChip(text = ruleChip, color = ruleColor)
        OneWakeStatusChip(text = volumeChip, color = volumeColor)
        if (alarm.lightWakeEnabled && !lightWakeActive) {
            OneWakeStatusChip(
                text = stringResource(R.string.status_chip_light_wake),
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
private fun DegradedBlock(onOpenPermissions: () -> Unit) {
    WarningBlock(
        text = stringResource(R.string.home_exact_alarm_degraded),
        actionText = stringResource(R.string.home_exact_alarm_degraded_action),
        onAction = onOpenPermissions,
    )
}

@Composable
private fun NotificationBlockedBlock(
    blocked: NotificationBlocked?,
    onOpenNotificationSettings: () -> Unit,
) {
    val textRes = when (blocked) {
        NotificationBlocked.PERMISSION_MISSING -> R.string.home_notification_permission_missing
        NotificationBlocked.SYSTEM_DISABLED -> R.string.home_notification_disabled
        null -> return
    }
    WarningBlock(
        text = stringResource(textRes),
        actionText = stringResource(R.string.home_notification_action),
        onAction = onOpenNotificationSettings,
        actionModifier = Modifier.testTag(NOTIFICATION_FIX_ACTION_TAG),
    )
}

@Composable
private fun WarningBlock(
    text: String,
    actionText: String,
    onAction: () -> Unit,
    actionModifier: Modifier = Modifier,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DEGRADED_ACTION_SPACING)) {
        Text(
            text = text,
            color = OneWakeTheme.colors.warning,
            style = MaterialTheme.typography.bodyMedium,
        )
        OneWakeSecondaryButton(
            text = actionText,
            onClick = onAction,
            modifier = actionModifier.align(Alignment.Start),
        )
    }
}

@Composable
private fun volumeChipText(percent: Int, autoVolume: Boolean): String {
    val safe = VolumePolicy.SAFE_ALARM_VOLUME_PERCENT
    return if (autoVolume && percent < safe) {
        stringResource(R.string.status_chip_volume_raise, percent, safe)
    } else {
        stringResource(R.string.status_chip_volume, percent)
    }
}

internal val STATUS_TIME_FONT_SIZE = 40.sp
internal const val NOTIFICATION_FIX_ACTION_TAG = "onewake_notification_fix_action"
private val STATUS_TIME_LABEL_SPACING = 2.dp
private val DEGRADED_ACTION_SPACING = 8.dp
private val LIGHT_WAKE_ACTION_SPACING = 8.dp
