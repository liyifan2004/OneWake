// [INPUT]: 依赖 Compose Foundation/Material3、R.string、update 包 UpdateSnapshot/UpdateStatus、ui 包 UpdateText 与 ui/components 的 OneWakeCard/OneWakePrimaryButton/OneWakeSecondaryButton/OneWakeTextButton、ui/theme 语义色
// [OUTPUT]: 提供 UpdateBanner 全局更新横幅（卡片表面 + 文字主色，失败警戒色、就绪安全色；UPDATE_BANNER_TAG）：发现新版本（主按钮「下载」实心琥珀、次按钮「稍后」描边、文字按钮「忽略此版本」最低权重，三枚动作带 UPDATE_ACTION_*_TAG，窄屏自动换行）/下载中（轨道底进度条 + 已下载/总量）/等待 Wi-Fi/更新失败（单行原因）/更新就绪五态，其余动作全部为次按钮且与标题同左缘（含取消与开启通知），支持未授权通知时显示「开启通知」引导
// [POS]: ui 包的自动更新全局横幅纯展示组件。MainActivity 在 UpdatePromptPolicy 判定 showBanner 时放入 BottomOverlayHost 底部队列浮层，并测量横幅高度作为滚动内容末尾内边距；响铃页位于独立 Activity，不渲染横幅。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    onSnooze: () -> Unit = {},
    onIgnore: () -> Unit = {},
) {
    if (snapshot.status == UpdateStatus.IDLE) {
        return
    }
    val colors = OneWakeTheme.colors
    val titleColor = when (snapshot.status) {
        UpdateStatus.ERROR -> colors.warning
        UpdateStatus.READY -> colors.safe
        else -> colors.textPrimary
    }
    OneWakeCard(modifier = modifier.testTag(UPDATE_BANNER_TAG)) {
        Text(
            text = updateBannerTitle(snapshot),
            color = titleColor,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        if (snapshot.status == UpdateStatus.DOWNLOADING) {
            DownloadProgress(snapshot)
        }
        if (snapshot.status == UpdateStatus.ERROR) {
            Text(
                text = updateBannerErrorText(snapshot.errorKind),
                color = colors.warning,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
            onSnooze = onSnooze,
            onIgnore = onIgnore,
        )
        if (showNotificationGuide) {
            OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_enable_notifications),
                onClick = onEnableNotifications,
            )
        }
    }
}

@Composable
private fun DownloadProgress(snapshot: UpdateSnapshot) {
    val colors = OneWakeTheme.colors
    val total = snapshot.totalBytes
    val fraction = if (total != null && total > 0L) {
        (snapshot.downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(PROGRESS_HEIGHT)
                .clip(CircleShape)
                .background(colors.surfaceBorder),
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(colors.brand),
                )
            }
        }
        Text(
            text = if (total != null && total > 0L) {
                stringResource(
                    R.string.update_banner_downloaded,
                    formatUpdateBytes(snapshot.downloadedBytes),
                    formatUpdateBytes(total),
                )
            } else {
                stringResource(R.string.update_banner_downloaded_unknown, formatUpdateBytes(snapshot.downloadedBytes))
            },
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BannerActions(
    snapshot: UpdateSnapshot,
    canInstall: Boolean,
    onDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onRetry: () -> Unit = {},
    onUseMobile: () -> Unit = {},
    onInstall: () -> Unit = {},
    onSnooze: () -> Unit = {},
    onIgnore: () -> Unit = {},
) {
    if (snapshot.status == UpdateStatus.AVAILABLE) {
        AvailableBannerActions(
            onDownload = onDownload,
            onSnooze = onSnooze,
            onIgnore = onIgnore,
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ACTION_SPACING),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (snapshot.status) {
            UpdateStatus.DOWNLOADING -> BannerSecondaryAction(
                text = stringResource(R.string.update_action_cancel),
                onClick = onCancelDownload,
            )
            UpdateStatus.WAITING_WIFI -> {
                BannerSecondaryAction(
                    text = stringResource(R.string.update_action_use_mobile),
                    onClick = onUseMobile,
                )
                BannerSecondaryAction(
                    text = stringResource(R.string.update_action_cancel),
                    onClick = onCancelDownload,
                )
            }
            UpdateStatus.ERROR -> BannerSecondaryAction(
                text = stringResource(R.string.update_action_retry),
                onClick = onRetry,
            )
            UpdateStatus.READY -> {
                val label = if (canInstall) R.string.update_action_update_now else R.string.update_action_enable_install
                BannerSecondaryAction(
                    text = stringResource(label),
                    onClick = onInstall,
                )
            }
            UpdateStatus.AVAILABLE, UpdateStatus.IDLE -> Unit
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AvailableBannerActions(
    onDownload: () -> Unit,
    onSnooze: () -> Unit,
    onIgnore: () -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ACTION_SPACING),
        verticalArrangement = Arrangement.spacedBy(ACTION_SPACING),
    ) {
        OneWakePrimaryButton(
            text = stringResource(R.string.update_action_download),
            onClick = onDownload,
            height = BANNER_PRIMARY_HEIGHT,
            modifier = Modifier.testTag(UPDATE_PRIMARY_ACTION_TAG),
        )
        OneWakeSecondaryButton(
            text = stringResource(R.string.update_action_later),
            onClick = onSnooze,
            modifier = Modifier.testTag(UPDATE_SECONDARY_ACTION_TAG),
        )
        OneWakeTextButton(
            text = stringResource(R.string.update_action_ignore),
            onClick = onIgnore,
            modifier = Modifier.testTag(UPDATE_TEXT_ACTION_TAG),
        )
    }
}

@Composable
private fun BannerSecondaryAction(text: String, onClick: () -> Unit) {
    OneWakeSecondaryButton(text = text, onClick = onClick)
}

internal const val UPDATE_BANNER_TAG = "onewake_update_banner"
internal const val UPDATE_PRIMARY_ACTION_TAG = "onewake_update_primary_action"
internal const val UPDATE_SECONDARY_ACTION_TAG = "onewake_update_secondary_action"
internal const val UPDATE_TEXT_ACTION_TAG = "onewake_update_text_action"
private val PROGRESS_HEIGHT = 4.dp
private val ACTION_SPACING = 8.dp
private val BANNER_PRIMARY_HEIGHT = 40.dp
