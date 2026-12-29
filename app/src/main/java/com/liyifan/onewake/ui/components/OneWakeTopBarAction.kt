// [INPUT]: 无外部依赖
// [OUTPUT]: 提供 OneWakeTopBarAction（标签与点击回调），把顶栏右侧动作限制为最多一个
// [POS]: ui/components 的顶栏动作数据类，被 OneWakeTopBar 读取。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

data class OneWakeTopBarAction(
    val label: String,
    val onClick: () -> Unit,
)
