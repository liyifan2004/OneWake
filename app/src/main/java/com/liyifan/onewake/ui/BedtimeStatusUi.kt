// [INPUT]: 依赖 core 包 Alarm
// [OUTPUT]: 提供 BedtimeStatusUi 数据类（耳机连接、耳机设备名、下一个闹钟、闹钟音量百分比、精确闹钟降级、光唤醒进行中状态、通知不可用原因 NotificationBlocked）与 LightWakeActiveUi（剩余毫秒与进度）
// [POS]: ui 包的睡前状态模型。MainActivity 计算后传给 AlarmListScreen 与 BedtimeStatusCard。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Alarm

enum class NotificationBlocked {
    PERMISSION_MISSING,
    SYSTEM_DISABLED,
}

data class LightWakeActiveUi(
    val remainingMillis: Long,
    val progress: Float = 0f,
)

data class BedtimeStatusUi(
    val headphoneConnected: Boolean,
    val nextAlarm: Alarm?,
    val alarmVolumePercent: Int,
    val exactAlarmDegraded: Boolean,
    val headphoneDeviceName: String? = null,
    val lightWakeActive: LightWakeActiveUi? = null,
    val notificationBlocked: NotificationBlocked? = null,
)
