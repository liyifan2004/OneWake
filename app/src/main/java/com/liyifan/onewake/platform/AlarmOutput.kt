// [INPUT]: 依赖 core 包的 Alarm 与 OutputChannel
// [OUTPUT]: 提供 AlarmOutput 接口：start/stopAll/vibrateOnce/restoreRaisedVolume
// [POS]: platform 包的输出抽象。AlarmOutputController 是真实实现；TrialSession 依赖它以便单测验证试跑结束后的音量恢复。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel

interface AlarmOutput {
    fun start(channel: OutputChannel, alarm: Alarm)

    fun stopAll()

    fun vibrateOnce()

    fun restoreRaisedVolume()
}
