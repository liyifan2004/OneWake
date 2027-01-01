// [INPUT]: 依赖 Compose Material3/Foundation、R.string、core 包 LightRamp、LightWakeActiveUi、ui/components 的 OneWakeCard/OneWakeSecondaryButton 与 ui/theme 语义色
// [OUTPUT]: 提供 LightWakeStatusBar 紧凑光唤醒状态条（剩余分钟「光唤醒中 · 还有 N 分钟响铃」/「光唤醒中 · 即将响铃」+ 次按钮「停止光唤醒」）、lightWakeActiveText 共用文案与 LIGHT_WAKE_STATUS_BAR_TAG
// [POS]: ui 包的光唤醒进行中页内状态条。MainActivity 在设置页、编辑页、权限页与事件记录页的光唤醒窗口内叠加到底部队列浮层；首页睡前状态卡与 LightWakeStatusBar 共用同一文案函数。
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
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun LightWakeStatusBar(
    active: LightWakeActiveUi,
    onStopLightWake: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OneWakeCard(modifier = modifier.testTag(LIGHT_WAKE_STATUS_BAR_TAG)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(STATUS_BAR_SPACING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = lightWakeActiveText(active),
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            OneWakeSecondaryButton(
                text = stringResource(R.string.light_wake_stop),
                onClick = onStopLightWake,
            )
        }
    }
}

@Composable
internal fun lightWakeActiveText(active: LightWakeActiveUi): String {
    val imminent = active.progress >= 1f || active.remainingMillis <= 0L
    return if (imminent) {
        stringResource(R.string.light_wake_active_imminent)
    } else {
        stringResource(R.string.light_wake_active_remaining, LightRamp.remainingMinutes(active.remainingMillis))
    }
}

internal const val LIGHT_WAKE_STATUS_BAR_TAG = "onewake_light_wake_status_bar"
private val STATUS_BAR_SPACING = 12.dp
