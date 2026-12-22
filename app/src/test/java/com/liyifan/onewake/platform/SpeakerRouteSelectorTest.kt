// [INPUT]: 依赖 SpeakerRouteSelector 与 android.media.AudioDeviceInfo 类型常量
// [OUTPUT]: 提供 R10 具名测试：兜底扬声器必须选中内置扬声器，即使耳机仍在输出设备列表中
// [POS]: app 测试的 R10 规则测试。纯 JVM 可运行，不需要 Robolectric。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioDeviceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeakerRouteSelectorTest {
    @Test
    fun r10_fallback_speaker_prefers_built_in_speaker_even_when_headphone_present() {
        val deviceTypes = listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
        )

        assertEquals(1, SpeakerRouteSelector.findBuiltInSpeakerIndex(deviceTypes))
    }

    @Test
    fun r10_returns_null_when_no_built_in_speaker_exists() {
        val deviceTypes = listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)

        assertNull(SpeakerRouteSelector.findBuiltInSpeakerIndex(deviceTypes))
    }
}
