// [INPUT]: 依赖 Compose Foundation/Material3、OneWakeTheme 与 ui/components 全部基础组件（按钮四档、芯片、滑杆、开关、卡片、输入框、顶栏）
// [OUTPUT]: 提供 ScreenshotTest 使用的 ComponentOverviewContent 组件总览页面：按钮四档、芯片两态与状态色、横向溢出芯片、滑杆、开关与填充式输入框同屏
// [POS]: ui/screenshots 的截图展示内容。仅被 ScreenshotTest.component_overview_dark 调用，不参与应用运行路径。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.ui.components.OneWakeCard
import com.liyifan.onewake.ui.components.OneWakeChip
import com.liyifan.onewake.ui.components.OneWakeChipRow
import com.liyifan.onewake.ui.components.OneWakeDangerButton
import com.liyifan.onewake.ui.components.OneWakeDangerConfirm
import com.liyifan.onewake.ui.components.OneWakePrimaryButton
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton
import com.liyifan.onewake.ui.components.OneWakeSectionTitle
import com.liyifan.onewake.ui.components.OneWakeSlider
import com.liyifan.onewake.ui.components.OneWakeStatusChip
import com.liyifan.onewake.ui.components.OneWakeSwitch
import com.liyifan.onewake.ui.components.OneWakeTextButton
import com.liyifan.onewake.ui.components.OneWakeTextField
import com.liyifan.onewake.ui.components.OneWakeTopBar
import com.liyifan.onewake.ui.components.OneWakeTopBarAction
import com.liyifan.onewake.ui.theme.OneWakeTheme

@Composable
internal fun ComponentOverviewContent() {
    val colors = OneWakeTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OneWakeTopBar(
            title = "组件总览",
            onBack = {},
            action = OneWakeTopBarAction(label = "保存", onClick = {}),
        )
        OverviewButtonsCard()
        OverviewChipsCard()
        OverviewInputsCard()
    }
}

@Composable
private fun OverviewButtonsCard() {
    OneWakeCard {
        OneWakeSectionTitle("按钮四档")
        OneWakePrimaryButton(text = "主按钮", onClick = {}, modifier = Modifier.fillMaxWidth())
        OneWakeSecondaryButton(text = "次按钮", onClick = {}, modifier = Modifier.fillMaxWidth())
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OneWakeDangerButton(
                text = "删除闹钟",
                confirm = OneWakeDangerConfirm(
                    title = "删除闹钟？",
                    text = "删除后无法恢复。",
                    confirmLabel = "删除",
                    dismissLabel = "取消",
                ),
                onConfirmed = {},
            )
            OneWakeTextButton(text = "文字按钮", onClick = {})
        }
    }
}

@Composable
private fun OverviewChipsCard() {
    val colors = OneWakeTheme.colors
    OneWakeCard {
        OneWakeSectionTitle("芯片两态与状态色")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OneWakeChip(text = "已选中", selected = true, onClick = {})
            OneWakeChip(text = "未选中", selected = false, onClick = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OneWakeStatusChip(text = "耳机输出", color = colors.safe)
            OneWakeStatusChip(text = "兜底外放", color = colors.warning)
            OneWakeStatusChip(text = "只震动", color = colors.textSecondary)
        }
        OneWakeChipRow(fadeColor = colors.surfaceCard) {
            listOf("全部", "07:30 · 起床", "08:00 · 开会", "06:45 · 晨跑", "23:00 · 早睡").forEachIndexed { index, label ->
                OneWakeChip(text = label, selected = index == 0, onClick = {})
            }
        }
    }
}

@Composable
private fun OverviewInputsCard() {
    OneWakeCard {
        OneWakeSectionTitle("滑杆 · 开关 · 输入框")
        OneWakeSlider(
            title = "兜底分钟",
            valueText = "10 分钟",
            value = 10f,
            valueRange = 0f..30f,
            step = 1f,
            onValueChange = {},
        )
        OverviewSwitchRow(label = "光唤醒", checked = true)
        OverviewSwitchRow(label = "断连提醒", checked = false)
        OneWakeTextField(
            value = "",
            onValueChange = {},
            label = "备注",
            placeholder = "起床",
        )
    }
}

@Composable
private fun OverviewSwitchRow(label: String, checked: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = OneWakeTheme.colors.textPrimary,
            style = MaterialTheme.typography.bodyLarge,
        )
        OneWakeSwitch(checked = checked, onCheckedChange = {})
    }
}
