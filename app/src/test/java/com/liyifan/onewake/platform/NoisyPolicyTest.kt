// [INPUT]: 依赖 NoisyPolicy 与 core 包 OutputChannel
// [OUTPUT]: 提供 R15 具名测试：兜底扬声器阶段收到 becoming noisy 不得停声，仅耳机通道才立即停声
// [POS]: app 测试的断连停声判定测试。纯 JVM 可运行，不需要 Robolectric。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import com.liyifan.onewake.core.model.OutputChannel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoisyPolicyTest {
    @Test
    fun r15_noisy_broadcast_stops_headphone_audio_only() {
        assertTrue(NoisyPolicy.shouldStopAudio(OutputChannel.HEADPHONE))
    }

    @Test
    fun r15_noisy_broadcast_never_stops_speaker_fallback() {
        assertFalse(NoisyPolicy.shouldStopAudio(OutputChannel.SPEAKER))
    }

    @Test
    fun r15_noisy_broadcast_ignores_vibrate_and_none_channels() {
        assertFalse(NoisyPolicy.shouldStopAudio(OutputChannel.VIBRATE))
        assertFalse(NoisyPolicy.shouldStopAudio(OutputChannel.NONE))
    }
}
