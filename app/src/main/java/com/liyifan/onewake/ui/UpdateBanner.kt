// [INPUT]: 依赖 Compose Material3/Foundation、R.string、update 包 UpdateSnapshot/UpdateStatus、ui 包 UpdateText 与 ui/theme 的 OneWakeTheme 语义色
// [OUTPUT]: 提供 UpdateBanner 全局更新横幅（卡片表面 + 文字主色，错误状态用警戒色）：发现/下载中（含进度条）/等待 Wi-Fi/错误/就绪五种状态，按状态给出下载/取消/用流量下载/重试/立即更新或去开启安装权限，并支持未授权通知时显示「开启通知」引导
// [POS]: ui 包的自动更新全局横幅纯展示组件。MainActivity 在 UpdatePromptPolicy 判定 showBanner 时叠加到所有页面顶部；响铃页位于独立 Activity，不渲染横幅。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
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
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus

@Composable
fun UpdateBanner(
    snapshot: UpdateSnapshot,
    showNotificationGuide: Boolean,
    canInstall: Boolean,
    modifier: Modifier = Modifier,
    onDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onRetry: () -> Unit = {},
    onUseMobile: () -> Unit = {},
    onInstall: () -> Unit = {},
    onEnableNotifications: () -> Unit = {},
) {
    if (snapshot.status == UpdateStatus.IDLE) {
        return
    }
    val colors = OneWakeTheme.colors
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = updateBannerTitle(snapshot),
                color = if (snapshot.status == UpdateStatus.ERROR) colors.warning else colors.textPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            if (snapshot.status == UpdateStatus.DOWNLOADING) {
                DownloadProgress(snapshot)
            }
            if (snapshot.status == UpdateStatus.ERROR) {
                Text(
                    text = updateErrorText(snapshot.errorKind),
                    color = colors.warning,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            BannerActions(
                snapshot = snapshot,
                canInstall = canInstall,
                onDownload = onDownload,
                onCancelDownload = onCancelDownload,
                onRetry = onRetry,
                onUseMobile = onUseMobile,
                onInstall = onInstall,
            )
            if (showNotificationGuide) {
                TextButton(onClick = onEnableNotifications) {
                    Text(text = stringResource(R.string.update_action_enable_notifications))
                }
            }
        }
    }
}

@Composable
private fun DownloadProgress(snapshot: UpdateSnapshot) {
    val total = snapshot.totalBytes
    if (total != null && total > 0L) {
        val fraction = (snapshot.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
        )
    } else {
        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun BannerActions(
    snapshot: UpdateSnapshot,
    canInstall: Boolean,
    onDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onRetry: () -> Unit = {},
    onUseMobile: () -> Unit = {},
    onInstall: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (snapshot.status) {
            UpdateStatus.AVAILABLE -> {
                BannerTextButton(text = stringResource(R.string.update_action_download), onClick = onDownload)
            }
            UpdateStatus.DOWNLOADING -> {
                BannerTextButton(text = stringResource(R.string.update_action_cancel), onClick = onCancelDownload)
            }
            UpdateStatus.WAITING_WIFI -> {
                BannerTextButton(text = stringResource(R.string.update_action_use_mobile), onClick = onUseMobile)
                BannerTextButton(text = stringResource(R.string.update_action_cancel), onClick = onCancelDownload)
            }
            UpdateStatus.ERROR -> {
                BannerTextButton(text = stringResource(R.string.update_action_retry), onClick = onRetry)
            }
            UpdateStatus.READY -> {
                val label = if (canInstall) R.string.update_action_update_now else R.string.update_action_enable_install
                BannerTextButton(text = stringResource(label), onClick = onInstall)
            }
            UpdateStatus.IDLE -> Unit
        }
    }
}

@Composable
private fun BannerTextButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(text = text, fontWeight = FontWeight.Bold)
    }
}
