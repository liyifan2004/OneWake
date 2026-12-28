// [INPUT]: 依赖 Compose Material3 AlertDialog/Button/TextButton、R.string 与 remember/mutableStateOf
// [OUTPUT]: 提供 UpdateReadyDialog 就绪弹层：主操作「立即更新」或「去开启安装权限」、次操作「稍后」、文字按钮「忽略此版本」带二次确认弹窗
// [POS]: ui 包的自动更新就绪弹层。MainActivity 仅在 UpdatePromptPolicy 判定 showReadyDialog 时渲染（响铃中不显示）。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liyifan.onewake.R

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
                TextButton(
                    onClick = { showIgnoreConfirm = true },
                    modifier = Modifier.align(Alignment.Start),
                ) {
                    Text(text = stringResource(R.string.update_action_ignore))
                }
            }
        },
        confirmButton = {
            Button(onClick = onInstall) {
                Text(
                    text = stringResource(
                        if (canInstall) R.string.update_action_update_now else R.string.update_action_enable_install,
                    ),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onSnooze) {
                Text(text = stringResource(R.string.update_action_later))
            }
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
            TextButton(onClick = onConfirm) {
                Text(text = stringResource(R.string.update_ignore_confirm_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.update_ignore_confirm_cancel))
            }
        },
    )
}
