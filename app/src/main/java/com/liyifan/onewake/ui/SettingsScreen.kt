// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、R.string、update 包 UpdateSnapshot、ui/components 的 OneWakeTopBar/OneWakeCard/OneWakeSectionTitle 与 ui/theme 的 oneWakePressScale、ui 包 UpdateSettingsCard
// [OUTPUT]: 提供 SettingsScreen 设置页纯展示组件：顶栏返回与标题「设置」；分组为权限（权限引导入口 + 缺失汇总）、软件更新（状态一致动作卡）、诊断（事件记录入口）、关于（版本与来源 GitHub 可点，回调打开系统浏览器，热区 ≥48dp）；系统返回键回到首页
// [POS]: ui 包的设置页。MainActivity 提供更新快照、当前版本、检查中标志、缺失权限数与全部更新/权限/事件回调；本文件无网络与存储依赖。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeSectionTitle
import com.liyifan.onewake.ui.components.OneWakeTopBar
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.ui.theme.oneWakePressScale
import com.liyifan.onewake.update.UpdateSnapshot

@Composable
fun SettingsScreen(
    snapshot: UpdateSnapshot,
    currentVersion: String,
    checking: Boolean,
    canInstall: Boolean,
    missingPermissionCount: Int = 0,
    onBack: () -> Unit = {},
    onOpenPermissions: () -> Unit = {},
    onOpenEvents: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
    onDownload: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onUseMobile: () -> Unit = {},
    onRetry: () -> Unit = {},
    onInstall: () -> Unit = {},
    onOpenSource: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        OneWakeTopBar(
            title = stringResource(R.string.settings_title),
            onBack = onBack,
            backContentDescription = stringResource(R.string.settings_back),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PermissionsSection(
                missingPermissionCount = missingPermissionCount,
                onOpenPermissions = onOpenPermissions,
            )
            SettingsGroup(title = stringResource(R.string.update_card_title)) {
                UpdateSettingsCard(
                    snapshot = snapshot,
                    currentVersion = currentVersion,
                    checking = checking,
                    canInstall = canInstall,
                    onCheckUpdate = onCheckUpdate,
                    onDownload = onDownload,
                    onCancelDownload = onCancelDownload,
                    onUseMobile = onUseMobile,
                    onRetry = onRetry,
                    onInstall = onInstall,
                )
            }
            DiagnosticsSection(onOpenEvents = onOpenEvents)
            AboutSection(currentVersion = currentVersion, onOpenSource = onOpenSource)
        }
    }
}

@Composable
private fun PermissionsSection(missingPermissionCount: Int, onOpenPermissions: () -> Unit) {
    val allGranted = missingPermissionCount == 0
    val colors = OneWakeTheme.colors
    SettingsGroup(title = stringResource(R.string.settings_group_permissions)) {
        SettingsEntryCard(
            title = stringResource(R.string.permission_title),
            summary = if (allGranted) {
                stringResource(R.string.permission_summary_all_granted)
            } else {
                stringResource(R.string.permission_summary_missing, missingPermissionCount)
            },
            summaryColor = if (allGranted) colors.safe else colors.warning,
            onClick = onOpenPermissions,
        )
    }
}

@Composable
private fun DiagnosticsSection(onOpenEvents: () -> Unit) {
    SettingsGroup(title = stringResource(R.string.settings_group_diagnostics)) {
        SettingsEntryCard(
            title = stringResource(R.string.events_title),
            onClick = onOpenEvents,
        )
    }
}

@Composable
private fun AboutSection(currentVersion: String, onOpenSource: () -> Unit) {
    SettingsGroup(title = stringResource(R.string.settings_group_about)) {
        OneWakeCard {
            AboutRow(
                label = stringResource(R.string.settings_about_version),
                value = currentVersion,
            )
            AboutSourceRow(
                label = stringResource(R.string.settings_about_source),
                value = stringResource(R.string.settings_about_source_value),
                onClick = onOpenSource,
            )
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OneWakeSectionTitle(text = title)
        content()
    }
}

@Composable
private fun SettingsEntryCard(
    title: String,
    onClick: () -> Unit,
    summary: String? = null,
    summaryColor: Color = OneWakeTheme.colors.textSecondary,
) {
    OneWakeCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (summary != null) {
                Text(
                    text = summary,
                    color = summaryColor,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                text = "›",
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun AboutSourceRow(label: String, value: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MIN_TOUCH_TARGET)
            .oneWakePressScale(interactionSource = interactionSource)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CHEVRON_SPACING),
        ) {
            Text(
                text = value,
                color = OneWakeTheme.colors.textPrimary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = CHEVRON,
                color = OneWakeTheme.colors.textSecondary,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = OneWakeTheme.colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = value,
            color = OneWakeTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

private const val CHEVRON = "›"
private const val MIN_TOUCH_TARGET_DP = 48
private val MIN_TOUCH_TARGET = MIN_TOUCH_TARGET_DP.dp
private val CHEVRON_SPACING = 4.dp
