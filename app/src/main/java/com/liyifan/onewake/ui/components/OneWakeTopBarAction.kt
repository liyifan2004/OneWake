// [INPUT]: 无外部依赖
// [OUTPUT]: 提供 OneWakeTopBarAction（标签、点击回调与可选图标资源），把顶栏右侧动作限制为最多一个
// [POS]: ui/components 的顶栏动作数据类，被 OneWakeTopBar 读取；iconRes 为空时渲染 40dp 主按钮，非空时渲染 48dp 图标按钮
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.annotation.DrawableRes

data class OneWakeTopBarAction(
    val label: String,
    val onClick: () -> Unit,
    @DrawableRes val iconRes: Int? = null,
)
