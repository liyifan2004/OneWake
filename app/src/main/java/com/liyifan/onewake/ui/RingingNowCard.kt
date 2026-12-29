// [INPUT]: 依赖 Compose Foundation/Material3、R.string、core 包 Alarm、WakeConfirmButton、ui/components 的 OneWakeCard/OneWakeSecondaryButton/OneWakeDangerButton/OneWakeDangerConfirm 与 ui/theme 语义色
// [OUTPUT]: 提供 RingingNowCard：首页「正在响铃」卡（警戒色标题、时间与备注、长按 1 秒「我醒了」主控件、次按钮「再睡 N 分钟（剩 M 次）」、危险「停用这个闹钟」二次确认），动作区上下间距 16dp
// [POS]: ui 包的首页正在响铃提示卡。AlarmListScreen 在响铃态把它作为滚动列表首项渲染；门槛与响铃页共用 WakeConfirmButton，不提供绕过路径。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun RingingNowCard(
    alarm: Alarm,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    snoozeMinutes: Int = 0,
    snoozeRemaining: Int = 0,
    canSnooze: Boolean = false,
    onSnooze: (() -> Unit)? = null,
    onDisarm: () -> Unit = {},
) {
    val snoozeAction = onSnooze
    OneWakeCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.home_ringing_title),
            color = OneWakeTheme.colors.warning,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = ringingAlarmSummary(alarm),
            color = OneWakeTheme.colors.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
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
private fun ringingAlarmSummary(alarm: Alarm): String {
    val time = formatAlarmTime(alarm.hour, alarm.minute)
    val label = alarm.label.takeIf { it.isNotBlank() } ?: stringResource(R.string.ring_label_default)
    return "$time · $label"
}

private val HOME_CONFIRM_BUTTON_SIZE = 140.dp
