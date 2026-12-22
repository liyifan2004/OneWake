// [INPUT]: 依赖 core 包的 OutputChannel
// [OUTPUT]: 提供 NoisyPolicy.shouldStopAudio(activeChannel)：R15 下 ACTION_AUDIO_BECOMING_NOISY 是否立即停声的纯规则
// [POS]: platform 包的断连停声判定。AlarmRingingService 收到 becoming noisy 广播时调用；兜底扬声器阶段不得停声（R9/R15）。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import com.liyifan.onewake.core.model.OutputChannel

object NoisyPolicy {
    fun shouldStopAudio(activeChannel: OutputChannel): Boolean = activeChannel == OutputChannel.HEADPHONE
}
