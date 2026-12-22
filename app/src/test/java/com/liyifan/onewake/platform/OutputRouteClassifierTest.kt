// [INPUT]: 依赖 OutputRouteClassifier、android.media.AudioDeviceInfo 类型常量与 core 包 RouteState
// [OUTPUT]: 提供实际输出设备分类测试（E1：以路由设备列表为准）
// [POS]: app 测试的路由规则测试。纯 JVM 可运行，不需要 Robolectric。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioDeviceInfo
import com.liyifan.onewake.core.model.RouteState
import org.junit.Assert.assertEquals
import org.junit.Test

class OutputRouteClassifierTest {
    private val classifier = OutputRouteClassifier()

    @Test
    fun e1_built_in_outputs_only_classify_as_speaker() {
        val types = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
        assertEquals(RouteState.SPEAKER, classifier.classify(types))
    }

    @Test
    fun wired_headset_classifies_as_headphone() {
        assertEquals(RouteState.HEADPHONE, classifier.classify(setOf(AudioDeviceInfo.TYPE_WIRED_HEADSET)))
        assertEquals(RouteState.HEADPHONE, classifier.classify(setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)))
    }

    @Test
    fun bluetooth_a2dp_classifies_as_headphone() {
        assertEquals(RouteState.HEADPHONE, classifier.classify(setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)))
    }

    @Test
    fun usb_headset_classifies_as_headphone() {
        assertEquals(RouteState.HEADPHONE, classifier.classify(setOf(AudioDeviceInfo.TYPE_USB_HEADSET)))
    }

    @Test
    fun mixed_outputs_with_headphone_classify_as_headphone() {
        val types = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
        assertEquals(RouteState.HEADPHONE, classifier.classify(types))
    }
}
