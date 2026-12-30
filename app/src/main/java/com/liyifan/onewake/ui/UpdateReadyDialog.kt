// [INPUT]: 依赖 Compose Material3 AlertDialog/Text、R.string、ui/components 的 OneWakePrimaryButton/OneWakeSecondaryButton 与 remember/mutableStateOf
// [OUTPUT]: 提供 UpdateReadyDialog 就绪弹层：主按钮「立即更新」或「去开启安装权限」、次按钮「稍后」、次按钮「忽略此版本」带二次确认弹窗
// [POS]: ui 包的自动更新就绪弹层。MainActivity 仅在 UpdatePromptPolicy 判定 showReadyDialog 时渲染（响铃中不显示）；全部可点动作使用按钮，不留裸文字动作。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R
import com.liyifan.onewake.ui.components.OneWakePrimaryButton
import com.liyifan.onewake.ui.components.OneWakeSecondaryButton

@Composable
fun UpdateReadyDialog(
    version: String,
    canInstall: Boolean,
    onInstall: () -> Unit,
    onSnooze: () -> Unit,
    onIgnore: () -> Unit,
) {
    var showIgnoreConfirm by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onSnooze,
        title = { Text(text = stringResource(R.string.update_dialog_title, version)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.update_dialog_text),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OneWakeSecondaryButton(
                    text = stringResource(R.string.update_action_ignore),
                    onClick = { showIgnoreConfirm = true },
                    modifier = Modifier.align(Alignment.Start),
                )
            }
        },
        confirmButton = {
            OneWakePrimaryButton(
                text = stringResource(
                    if (canInstall) R.string.update_action_update_now else R.string.update_action_enable_install,
                ),
                onClick = onInstall,
            )
        },
        dismissButton = {
            OneWakeSecondaryButton(
                text = stringResource(R.string.update_action_later),
                onClick = onSnooze,
            )
        },
    )
    if (showIgnoreConfirm) {
        IgnoreVersionConfirmDialog(
            version = version,
            onConfirm = {
                showIgnoreConfirm = false
                onIgnore()
            },
            onDismiss = { showIgnoreConfirm = false },
        )
    }
}

@Composable
private fun IgnoreVersionConfirmDialog(version: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.update_ignore_confirm_title)) },
        text = { Text(text = stringResource(R.string.update_ignore_confirm_text, version)) },
        confirmButton = {
            OneWakeSecondaryButton(
                text = stringResource(R.string.update_ignore_confirm_ok),
                onClick = onConfirm,
            )
        },
        dismissButton = {
            OneWakeSecondaryButton(
                text = stringResource(R.string.update_ignore_confirm_cancel),
                onClick = onDismiss,
            )
        },
    )
}
