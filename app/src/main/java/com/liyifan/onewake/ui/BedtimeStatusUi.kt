// [INPUT]: 依赖 core 包 Alarm
// [OUTPUT]: 提供 BedtimeStatusUi 数据类（耳机连接、耳机设备名、下一个闹钟、闹钟音量百分比、精确闹钟降级）
// [POS]: ui 包的睡前状态模型。MainActivity 计算后传给 AlarmListScreen 与 BedtimeStatusCard。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Alarm

data class BedtimeStatusUi(
    val headphoneConnected: Boolean,
    val nextAlarm: Alarm?,
    val alarmVolumePercent: Int,
    val exactAlarmDegraded: Boolean,
    val headphoneDeviceName: String? = null,
)
