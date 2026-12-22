// [INPUT]: 依赖 android.media.AudioManager、core 包 Alarm/VolumePolicy 与 EventLog
// [OUTPUT]: 提供 AlarmVolumeManager：按 R5 调高 STREAM_ALARM 音量并记录原值，restore() 恢复试跑前的原值
// [POS]: platform 包的闹钟音量策略执行器。AlarmOutputController 调用 raiseIfNeeded；试跑结束或清理时调用 restore 恢复原值。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioManager
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.rules.VolumePolicy
import com.liyifan.onewake.core.storage.EventLog

class AlarmVolumeManager(
    private val audioManager: AudioManager,
    private val eventLog: EventLog,
) {
    private var savedVolume: SavedVolume? = null

    fun raiseIfNeeded(alarm: Alarm) {
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (maxVolume <= 0) {
            return
        }
        val currentIndex = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        val currentPercent = currentIndex * PERCENT_MAX / maxVolume
        val adjustment = VolumePolicy.evaluate(alarm, currentPercent)
        val targetPercent = adjustment.targetVolumePercent ?: return
        val targetIndex = (maxVolume * targetPercent + PERCENT_MAX / 2) / PERCENT_MAX
        if (savedVolume == null) {
            savedVolume = SavedVolume(index = currentIndex, alarmId = alarm.id)
        }
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetIndex, 0)
        eventLog.record("VOLUME_RAISED", alarm.id, "to=$targetPercent")
    }

    fun restore() {
        val saved = savedVolume ?: return
        savedVolume = null
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, saved.index, 0)
        eventLog.record("VOLUME_RESTORED", saved.alarmId)
    }

    private data class SavedVolume(val index: Int, val alarmId: String)

    companion object {
        private const val PERCENT_MAX = 100
    }
}
