// [INPUT]: 依赖 OutputRouteClassifier、android.media.AudioDeviceInfo 类型常量与 core 包 RouteState
// [OUTPUT]: 提供实际输出设备分类测试（E1：以路由设备列表为准）与 R11 耳机设备定位/绑定校验测试
// [POS]: app 测试的路由规则测试。纯 JVM 可运行，不需要 Robolectric。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioDeviceInfo
import com.liyifan.onewake.core.model.RouteState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun r11_find_headphone_index_picks_headphone_even_when_speaker_comes_first() {
        val types = listOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        )

        assertEquals(2, classifier.findHeadphoneIndex(types))
        assertEquals(0, classifier.findHeadphoneIndex(listOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)))
        assertNull(classifier.findHeadphoneIndex(listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)))
    }

    @Test
    fun r11_is_headphone_type_rejects_null_and_built_in_outputs() {
        assertFalse(classifier.isHeadphoneType(null))
        assertFalse(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertFalse(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
        assertTrue(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertTrue(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_USB_HEADSET))
    }

    @Test
    fun bluetooth_as_speaker_treats_a2dp_and_ble_as_not_headphone() {
        val bluetoothTypes = setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)

        assertEquals(RouteState.HEADPHONE, classifier.classify(bluetoothTypes, bluetoothAsSpeaker = false))
        assertEquals(RouteState.SPEAKER, classifier.classify(bluetoothTypes, bluetoothAsSpeaker = true))
        assertFalse(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, bluetoothAsSpeaker = true))
        assertFalse(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_BLE_HEADSET, bluetoothAsSpeaker = true))
        assertNull(classifier.findHeadphoneIndex(listOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), bluetoothAsSpeaker = true))
    }

    @Test
    fun bluetooth_as_speaker_still_accepts_wired_or_usb_headphone() {
        val mixed = listOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        )

        assertEquals(RouteState.HEADPHONE, classifier.classify(mixed.toSet(), bluetoothAsSpeaker = true))
        assertEquals(2, classifier.findHeadphoneIndex(mixed, bluetoothAsSpeaker = true))
        assertTrue(classifier.isHeadphoneType(AudioDeviceInfo.TYPE_USB_HEADSET, bluetoothAsSpeaker = true))
    }
}
