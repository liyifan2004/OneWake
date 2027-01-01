// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 OutputChannel、ui/components 的 OneWakeCard/OneWakeHoldButton 与 ui/theme 语义色
// [OUTPUT]: 提供 RingingStatusBar 紧凑响铃状态条（通道文案「正在响铃 · 耳机」/「正在响铃 · 只震动」/「正在响铃 · 正在外放」/「正在响铃 · 无法确认是否外放」+ 长按 1 秒「我醒了」确认入口）、ringingBarText 与 RINGING_STATUS_BAR_TAG
// [POS]: ui 包的响铃进行中页内状态条，结构与 LightWakeStatusBar 同构（OneWakeCard + 左侧文案 + 右侧描边按钮）。MainActivity 在设置页、编辑页、权限页与事件记录页的响铃窗口内叠加到底部队列浮层；首页沿用「正在响铃」卡；确认沿用 R6 长按 1 秒门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeHoldButton
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun RingingStatusBar(
    channel: OutputChannel,
    onConfirmed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OneWakeCard(modifier = modifier.testTag(RINGING_STATUS_BAR_TAG)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(STATUS_BAR_SPACING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = ringingBarText(channel),
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            OneWakeHoldButton(
                text = stringResource(R.string.action_confirm),
                onConfirmed = onConfirmed,
            )
        }
    }
}

@Composable
internal fun ringingBarText(channel: OutputChannel): String = stringResource(
    when (channel) {
        OutputChannel.HEADPHONE -> R.string.ringing_bar_headphone
        OutputChannel.VIBRATE -> R.string.ringing_bar_vibrate
        OutputChannel.SPEAKER -> R.string.ringing_bar_speaker
        OutputChannel.NONE -> R.string.ringing_bar_unknown
    },
)

internal const val RINGING_STATUS_BAR_TAG = "onewake_ringing_status_bar"
private val STATUS_BAR_SPACING = 12.dp
