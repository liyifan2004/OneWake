// [INPUT]: 依赖 Compose Material3/Foundation、androidx.activity.compose.BackHandler、R.string、PermissionGuideItem 列表、ui/components 的 OneWakeTopBar/OneWakeCard/OneWakeSectionTitle/OneWakeSecondaryButton 与 ui/theme 语义色
// [OUTPUT]: 提供 PermissionGuideScreen 纯展示组件：顶部汇总只统计必需项（还差 N 项 + 写明缺失项名称；必需全授予显示安全色「必需权限已全部授予」），可选项标「可选」且不计入汇总；按必需/可选分组，每组一张卡；已授予项显示安全色 ✓ 且不显示按钮，未授予项显示警戒色「未授予」与次按钮「去设置」（描边 + 文字主色，不用警戒色）
// [POS]: ui 包的权限引导页。具体设置跳转由 MainActivity 提供；系统返回键回到来源页（首页或设置页）；参数 bottomContentInset 追加到滚动内容末尾内边距（横幅可见时等于横幅高度）。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.OneWakeSectionTitle
import com.liyifan.onewake.ui.components.OneWakeTopBar
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
fun PermissionGuideScreen(
    items: List<PermissionGuideItem>,
    onBack: () -> Unit,
    onAction: (Int) -> Unit,
    modifier: Modifier = Modifier,
    bottomContentInset: Dp = 0.dp,
) {
    BackHandler(onBack = onBack)
    val required = items.withIndex().filter { it.value.required }
    val optional = items.withIndex().filterNot { it.value.required }
    val missingRequired = required.filterNot { it.value.granted }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp + bottomContentInset),
    ) {
        OneWakeTopBar(
            title = stringResource(R.string.permission_title),
            onBack = onBack,
            backContentDescription = stringResource(R.string.permission_back),
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            PermissionSummaryCard(missingTitles = missingRequired.map { it.value.title })
            if (required.isNotEmpty()) {
                PermissionGroup(
                    title = stringResource(R.string.permission_group_required),
                    entries = required,
                    onAction = onAction,
                )
            }
            if (optional.isNotEmpty()) {
                PermissionGroup(
                    title = stringResource(R.string.permission_group_optional),
                    entries = optional,
                    onAction = onAction,
                )
            }
        }
    }
}

@Composable
private fun PermissionSummaryCard(missingTitles: List<String>) {
    val colors = OneWakeTheme.colors
    OneWakeCard {
        if (missingTitles.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = CHECK_MARK,
                    color = colors.safe,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.permission_summary_all_granted),
                    color = colors.safe,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.permission_summary_missing, missingTitles.size),
                    color = colors.warning,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = missingTitles.joinToString(MISSING_TITLE_SEPARATOR),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun PermissionGroup(
    title: String,
    entries: List<IndexedValue<PermissionGuideItem>>,
    onAction: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OneWakeSectionTitle(text = title)
        OneWakeCard {
            entries.forEach { entry ->
                PermissionRow(
                    item = entry.value,
                    onAction = { onAction(entry.index) },
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(item: PermissionGuideItem, onAction: () -> Unit) {
    val colors = OneWakeTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = item.title,
                color = colors.textPrimary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            if (!item.required) {
                Text(
                    text = stringResource(R.string.permission_group_optional),
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            if (item.granted) {
                val grantedLabel = stringResource(R.string.permission_granted)
                Text(
                    text = CHECK_MARK,
                    color = colors.safe,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { contentDescription = grantedLabel },
                )
            } else {
                Text(
                    text = stringResource(R.string.permission_not_granted),
                    color = colors.warning,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        Text(
            text = item.description,
            color = colors.textSecondary,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (!item.granted) {
            OneWakeSecondaryButton(
                text = item.actionLabel,
                onClick = onAction,
                modifier = Modifier.align(Alignment.Start),
            )
        }
    }
}

private const val CHECK_MARK = "✓"
private const val MISSING_TITLE_SEPARATOR = "、"
