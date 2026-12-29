// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 Alarm、WakeConfirmButton 与 ui/theme 的 OneWakeTheme 语义色
// [OUTPUT]: 提供 RingingNowCard：首页顶部「正在响铃」卡（标题用警戒色），显示闹钟时间与备注，并复用长按 1 秒门槛的「我醒了」按钮
// [POS]: ui 包的首页正在响铃提示卡。AlarmListScreen 在存在活动响铃会话时渲染；门槛与响铃页共用 WakeConfirmButton，不提供绕过路径。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun RingingNowCard(
    alarm: Alarm,
    onConfirm: () -> Unit,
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
                text = stringResource(R.string.home_ringing_title),
                color = OneWakeTheme.colors.warning,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = ringingAlarmSummary(alarm),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            )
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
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
