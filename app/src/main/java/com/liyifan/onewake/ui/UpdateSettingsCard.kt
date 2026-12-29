// [INPUT]: 依赖 Compose Material3/Foundation、R.string、update 包 UpdateSnapshot/UpdateStatus、ui 包 UpdateText 与 ui/components 的 OneWakeCard/OneWakePrimaryButton/OneWakeSecondaryButton/OneWakeTextButton
// [OUTPUT]: 提供 UpdateSettingsCard：显示当前版本、六种状态文案与按状态一致的动作（检查更新/下载/取消/用流量下载/立即更新或去开启安装权限/重试），检查中禁用检查按钮
// [POS]: ui 包设置页的软件更新卡。SettingsScreen 渲染它，MainActivity 传入快照、当前版本、检查中标志与更新动作回调；卡片不再承载分组标题。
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakePrimaryButton
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.OneWakeTextButton
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus

@Composable
fun UpdateSettingsCard(
    snapshot: UpdateSnapshot,
    currentVersion: String,
    checking: Boolean,
    canInstall: Boolean,
    onCheckUpdate: () -> Unit = {},
    onDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onUseMobile: () -> Unit = {},
    onRetry: () -> Unit = {},
    onInstall: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val colors = OneWakeTheme.colors
    OneWakeCard(modifier = modifier) {
        Text(
            text = stringResource(R.string.update_current_version, currentVersion),
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        val status = if (checking) stringResource(R.string.update_action_checking) else updateStatusText(snapshot)
        val statusColor = when {
            checking -> colors.textPrimary
            snapshot.status == UpdateStatus.ERROR -> colors.warning
            snapshot.status == UpdateStatus.READY -> colors.safe
            else -> colors.textPrimary
        }
        Text(
            text = status,
            color = statusColor,
            style = MaterialTheme.typography.bodyLarge,
        )
        UpdateActions(
            snapshot = snapshot,
            checking = checking,
            canInstall = canInstall,
            actions = UpdateCardActions(
                onCheckUpdate = onCheckUpdate,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onUseMobile = onUseMobile,
                onRetry = onRetry,
                onInstall = onInstall,
            ),
        )
    }
}

private data class UpdateCardActions(
    val onCheckUpdate: () -> Unit,
    val onDownload: () -> Unit,
    val onCancelDownload: () -> Unit,
    val onUseMobile: () -> Unit,
    val onRetry: () -> Unit,
    val onInstall: () -> Unit,
)

@Composable
private fun UpdateActions(
    snapshot: UpdateSnapshot,
    checking: Boolean,
    canInstall: Boolean,
    actions: UpdateCardActions,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checking) {
            OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_check),
                onClick = actions.onCheckUpdate,
                enabled = false,
            )
            return@Row
        }
        when (snapshot.status) {
            UpdateStatus.IDLE -> OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_check),
                onClick = actions.onCheckUpdate,
            )
            UpdateStatus.AVAILABLE -> OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_download),
                onClick = actions.onDownload,
            )
            UpdateStatus.DOWNLOADING -> OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_cancel),
                onClick = actions.onCancelDownload,
            )
            UpdateStatus.WAITING_WIFI -> {
                OneWakeSecondaryButton(
                    text = stringResource(R.string.update_action_use_mobile),
                    onClick = actions.onUseMobile,
                )
                OneWakeTextButton(
                    text = stringResource(R.string.update_action_cancel),
                    onClick = actions.onCancelDownload,
                )
            }
            UpdateStatus.ERROR -> OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_retry),
                onClick = actions.onRetry,
            )
            UpdateStatus.READY -> OneWakePrimaryButton(
                text = stringResource(
                    if (canInstall) R.string.update_action_update_now else R.string.update_action_enable_install,
                ),
                onClick = actions.onInstall,
            )
        }
    }
}
