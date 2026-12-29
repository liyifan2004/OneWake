// [INPUT]: 无外部依赖
// [OUTPUT]: 提供 PermissionGuideItem 数据类（标题、说明、是否已授予、按钮文案、是否必需），required 默认为 true
// [POS]: ui 包的权限引导条目模型。MainActivity 构造列表，PermissionGuideScreen 按 required 分组渲染。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

data class PermissionGuideItem(
    val title: String,
    val description: String,
    val granted: Boolean,
    val actionLabel: String,
    val required: Boolean = true,
)
