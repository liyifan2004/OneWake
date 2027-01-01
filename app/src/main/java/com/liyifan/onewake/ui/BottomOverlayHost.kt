// [INPUT]: 依赖 Compose Foundation 的 Column/ColumnScope/navigationBarsPadding/padding/fillMaxWidth 与 Dp
// [OUTPUT]: 提供 BottomOverlayHost：页面底部浮层队列（横向 16dp、底部 8dp + 手势条安全区 + 可选底部避让、项间距 8dp），承载更新横幅与光唤醒页内状态条
// [POS]: ui 包的全局底部浮层容器。MainActivity 将其对齐到根 Box 底部，页面内容不参与该队列且不因浮层出现消失而重排；首页通过 bottomClearance 避让右下角新建按钮。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun BottomOverlayHost(
    modifier: Modifier = Modifier,
    bottomClearance: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 8.dp + bottomClearance),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}
