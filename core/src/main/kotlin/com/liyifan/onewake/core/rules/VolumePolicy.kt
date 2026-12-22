// [INPUT]: 依赖 model 包的 Alarm
// [OUTPUT]: 提供 VolumePolicy.evaluate(alarm, currentAlarmVolumePercent) 与 VolumeAdjustment
// [POS]: rules 包的 R5 安全音量规则。平台层在响铃前调用；结果供状态卡标注「已自动调高」。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.model.Alarm

data class VolumeAdjustment(
    val targetVolumePercent: Int?,
    val autoRaised: Boolean,
)

object VolumePolicy {
    const val MIN_VOLUME_PERCENT = 0
    const val MAX_VOLUME_PERCENT = 100
    const val SAFE_ALARM_VOLUME_PERCENT = 60

    fun evaluate(alarm: Alarm, currentAlarmVolumePercent: Int): VolumeAdjustment {
        val current = currentAlarmVolumePercent.coerceIn(MIN_VOLUME_PERCENT, MAX_VOLUME_PERCENT)
        val shouldRaise = alarm.autoVolume && current < SAFE_ALARM_VOLUME_PERCENT
        return if (shouldRaise) {
            VolumeAdjustment(targetVolumePercent = SAFE_ALARM_VOLUME_PERCENT, autoRaised = true)
        } else {
            VolumeAdjustment(targetVolumePercent = null, autoRaised = false)
        }
    }
}
