// [INPUT]: 依赖 Compose Foundation/Material3、R.string、R.drawable 通道图标、core 包 Alarm/OutputChannel、WakeConfirmButton、ui/components 的 OneWakeCard/OneWakeSecondaryButton/OneWakeDangerButton/OneWakeDangerConfirm 与 ui/theme 语义色
// [OUTPUT]: 提供 RingingNowCard：首页「正在响铃」卡（状态词颜色随输出通道分级：耳机安全色、只震动文字主色、兜底外放与未知通道警戒色；通道状态行自带「正在外放」「无法确认是否外放」等不依赖通知的可见信息；时间与备注、合并列出附加响铃闹钟与长按 1 秒「全部确认」、主控件长按 1 秒「我醒了」、次按钮「再睡 N 分钟（剩 M 次）」、危险「停用这个闹钟」二次确认），动作区上下间距 16dp；导出 ringingStatusColor 纯函数
// [POS]: ui 包的首页正在响铃提示卡。AlarmListScreen 在响铃态把它作为滚动列表首项渲染并隐藏同一批响铃闹钟行；OutputChannel.NONE 表示输出通道未知，按警戒色与「无法确认是否外放」保守呈现；门槛与响铃页共用 WakeConfirmButton 与 OneWakeHoldButton，不提供绕过路径。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakeHoldButton
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.theme.OneWakeColors
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun RingingNowCard(
    alarm: Alarm,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    channel: OutputChannel = OutputChannel.NONE,
    snoozeMinutes: Int = 0,
    snoozeRemaining: Int = 0,
    canSnooze: Boolean = false,
    onSnooze: (() -> Unit)? = null,
    onDisarm: () -> Unit = {},
    additionalAlarms: List<RingingAlarmSummary> = emptyList(),
    onConfirmAll: (() -> Unit)? = null,
) {
    val snoozeAction = onSnooze
    OneWakeCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.home_ringing_title),
            color = ringingStatusColor(channel, OneWakeTheme.colors),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        RingingChannelStatus(channel = channel)
        Text(
            text = ringingAlarmSummary(alarm),
            color = OneWakeTheme.colors.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        if (additionalAlarms.isNotEmpty()) {
            RingingAdditionalAlarms(additionalAlarms)
        }
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            RingingNowConfirmControls(
                onConfirm = onConfirm,
                showConfirmAll = additionalAlarms.isNotEmpty(),
                onConfirmAll = onConfirmAll,
            )
            if (canSnooze && snoozeAction != null && snoozeMinutes > 0) {
                OneWakeSecondaryButton(
                    text = stringResource(R.string.ring_snooze_button, snoozeMinutes, snoozeRemaining),
                    onClick = snoozeAction,
                    modifier = Modifier.align(Alignment.Start),
                )
            }
            OneWakeDangerButton(
                text = stringResource(R.string.action_disarm_and_disable),
                confirm = OneWakeDangerConfirm(
                    title = stringResource(R.string.ring_disarm_confirm_title),
                    text = stringResource(R.string.ring_disarm_confirm_text),
                    confirmLabel = stringResource(R.string.ring_disarm_confirm_ok),
                    dismissLabel = stringResource(R.string.ring_disarm_confirm_cancel),
                ),
                onConfirmed = onDisarm,
                modifier = Modifier.align(Alignment.Start),
            )
        }
    }
}

@Composable
private fun RingingNowConfirmControls(
    onConfirm: () -> Unit,
    showConfirmAll: Boolean,
    onConfirmAll: (() -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WakeConfirmButton(
                onConfirmed = onConfirm,
                buttonSize = HOME_CONFIRM_BUTTON_SIZE,
            )
            Text(
                text = stringResource(R.string.home_ringing_hint),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (showConfirmAll && onConfirmAll != null) {
            OneWakeHoldButton(
                text = stringResource(R.string.action_confirm_all),
                onConfirmed = onConfirmAll,
                modifier = Modifier.align(Alignment.Start),
            )
        }
    }
}

internal fun ringingStatusColor(
    channel: OutputChannel,
    colors: OneWakeColors = OneWakeDefaultColors,
): Color = when (channel) {
    OutputChannel.HEADPHONE -> colors.safe
    OutputChannel.VIBRATE -> colors.textPrimary
    OutputChannel.SPEAKER, OutputChannel.NONE -> colors.warning
}

@Composable
private fun RingingAdditionalAlarms(additionalAlarms: List<RingingAlarmSummary>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(R.string.ring_also_ringing_title, additionalAlarms.size),
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        additionalAlarms.forEach { summary ->
            Text(
                text = ringingAlarmSummaryLine(summary),
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun RingingChannelStatus(channel: OutputChannel) {
    val colors = OneWakeTheme.colors
    val iconRes: Int?
    val textRes: Int
    val color: Color
    when (channel) {
        OutputChannel.HEADPHONE -> {
            iconRes = R.drawable.ic_headphone
            textRes = R.string.ring_text_headphone
            color = colors.safe
        }
        OutputChannel.VIBRATE -> {
            iconRes = R.drawable.ic_vibrate
            textRes = R.string.ring_text_vibrate
            color = colors.textSecondary
        }
        OutputChannel.SPEAKER -> {
            iconRes = R.drawable.ic_speaker
            textRes = R.string.ring_text_speaker
            color = colors.warning
        }
        OutputChannel.NONE -> {
            iconRes = null
            textRes = R.string.ring_text_unknown
            color = colors.warning
        }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(RINGING_STATUS_ICON_SIZE),
            )
        }
        Text(
            text = stringResource(textRes),
            color = color,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ringingAlarmSummary(alarm: Alarm): String {
    val time = formatAlarmTime(alarm.hour, alarm.minute)
    val label = alarm.label.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default)
    return "$time · $label"
}

private val HOME_CONFIRM_BUTTON_SIZE = 140.dp
private val RINGING_STATUS_ICON_SIZE = 20.dp
