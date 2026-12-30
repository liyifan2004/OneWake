// [INPUT]: 依赖 Compose UI 语义（SemanticsNode、SemanticsActions）与文本布局（TextLayoutResult）
// [OUTPUT]: 提供测试用 SemanticsNode.textLayoutResult() 读取节点文本字号与颜色
// [POS]: ui 测试工具的文本度量辅助，供首页、权限页等契约测试实测字号与颜色。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.text.TextLayoutResult

internal fun SemanticsNode.textLayoutResult(): TextLayoutResult {
    val action = config[SemanticsActions.GetTextLayoutResult]
    val layouts = mutableListOf<TextLayoutResult>()
    action.action?.invoke(layouts)
    return layouts.first()
}
