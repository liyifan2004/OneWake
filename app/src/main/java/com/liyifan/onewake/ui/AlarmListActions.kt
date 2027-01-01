// [INPUT]: 依赖 core 包 Alarm
// [OUTPUT]: 提供 AlarmListActions 回调集合（切换开关、新建、编辑、打开权限引导、打开设置、开始试跑、重置损坏数据、回到光唤醒页、停止光唤醒、打开系统通知设置）
// [POS]: ui 包的列表页回调模型。MainActivity 构造它并传给 AlarmListScreen；事件记录入口位于设置页，不再经首页顶栏直达。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Alarm

data class AlarmListActions(
    val onToggleEnabled: (Alarm, Boolean) -> Unit,
    val onAdd: () -> Unit,
    val onEdit: (Alarm) -> Unit,
    val onOpenPermissions: () -> Unit,
    val onOpenSettings: () -> Unit = {},
    val onStartTrial: () -> Unit,
    val onResetStorage: () -> Unit = {},
    val onOpenLightWake: () -> Unit = {},
    val onStopLightWake: () -> Unit = {},
    val onOpenNotificationSettings: () -> Unit = {},
)
