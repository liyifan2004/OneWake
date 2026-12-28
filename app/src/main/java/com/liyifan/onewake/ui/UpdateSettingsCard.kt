// [INPUT]: 依赖 Compose Material3 Card/Button/TextButton/Text、R.string、update 包 UpdateSnapshot/UpdateStatus 与 ui 包 UpdateText
// [OUTPUT]: 提供 UpdateSettingsCard：显示「软件更新」、当前版本、六种状态文案与「检查更新」手动按钮，就绪时追加「立即更新」或「去开启安装权限」
// [POS]: ui 包设置页的软件更新卡。SettingsScreen 渲染它，MainActivity 传入快照、当前版本、检查中标志与回调。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus

@Composable
fun UpdateSettingsCard(
    snapshot: UpdateSnapshot,
    currentVersion: String,
    checking: Boolean,
    canInstall: Boolean,
    onCheckUpdate: () -> Unit = {},
    onInstall: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.update_card_title),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.update_current_version, currentVersion),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = if (checking) {
                    stringResource(R.string.update_action_checking)
                } else {
                    updateStatusText(snapshot)
                },
                color = if (snapshot.status == UpdateStatus.ERROR && !checking) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onCheckUpdate, enabled = !checking) {
                    Text(text = stringResource(R.string.update_action_check), fontWeight = FontWeight.Bold)
                }
                if (!checking && snapshot.status == UpdateStatus.READY) {
                    TextButton(onClick = onInstall) {
                        Text(
                            text = stringResource(
                                if (canInstall) R.string.update_action_update_now else R.string.update_action_enable_install,
                            ),
                        )
                    }
                }
            }
        }
    }
}
