// [INPUT]: 依赖 RouteDetector、core 包 RouteState、Robolectric ShadowAudioManager 与 AudioDeviceInfoBuilder
// [OUTPUT]: 提供评审 10 的路由测试：蓝牙作音箱开关开启后 A2DP/BLE 设备按非耳机处理，有线耳机仍优先
// [POS]: app 测试的实际路由检测器测试。用 Robolectric 构造输出设备列表验证开关语义。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.RouteState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RouteDetectorTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audioManager: AudioManager = context.getSystemService(AudioManager::class.java)
    private val shadowAudioManager = Shadows.shadowOf(audioManager)
    private val detector = RouteDetector(context)

    private fun device(type: Int): AudioDeviceInfo = AudioDeviceInfoBuilder.newBuilder().setType(type).build()

    @Test
    fun bluetooth_as_speaker_turns_a2dp_route_into_speaker_and_hides_headphone_device() {
        shadowAudioManager.setOutputDevices(
            listOf(device(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER), device(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)),
        )

        assertEquals(RouteState.HEADPHONE, detector.currentRoute(bluetoothAsSpeaker = false))
        assertEquals(RouteState.SPEAKER, detector.currentRoute(bluetoothAsSpeaker = true))
        assertEquals(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, detector.findHeadphoneDevice(bluetoothAsSpeaker = false)?.type)
        assertNull(detector.findHeadphoneDevice(bluetoothAsSpeaker = true))
    }

    @Test
    fun bluetooth_as_speaker_turns_ble_headset_into_speaker() {
        shadowAudioManager.setOutputDevices(listOf(device(AudioDeviceInfo.TYPE_BLE_HEADSET)))

        assertEquals(RouteState.SPEAKER, detector.currentRoute(bluetoothAsSpeaker = true))
    }

    @Test
    fun wired_headphone_still_wins_when_bluetooth_as_speaker_enabled() {
        shadowAudioManager.setOutputDevices(
            listOf(device(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP), device(AudioDeviceInfo.TYPE_WIRED_HEADPHONES)),
        )

        assertEquals(RouteState.HEADPHONE, detector.currentRoute(bluetoothAsSpeaker = true))
        assertEquals(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            detector.findHeadphoneDevice(bluetoothAsSpeaker = true)?.type,
        )
    }
}
