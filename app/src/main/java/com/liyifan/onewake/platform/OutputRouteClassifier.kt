// [INPUT]: 依赖 android.media.AudioDeviceInfo 的设备类型常量与 core 包的 RouteState
// [OUTPUT]: 提供 OutputRouteClassifier.classify/findHeadphoneIndex/isHeadphoneType，支持蓝牙设备按音箱处理（bluetoothAsSpeaker）
// [POS]: platform 包的纯路由判定规则。RouteDetector 与 AlarmOutputController 用它分类路由、定位耳机设备并校验实际出声设备（R11）。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioDeviceInfo
import com.liyifan.onewake.core.model.RouteState

class OutputRouteClassifier {
    fun classify(deviceTypes: Set<Int>, bluetoothAsSpeaker: Boolean = false): RouteState = if (deviceTypes.any { isHeadphoneType(it, bluetoothAsSpeaker) }) {
        RouteState.HEADPHONE
    } else {
        RouteState.SPEAKER
    }

    fun findHeadphoneIndex(deviceTypes: List<Int>, bluetoothAsSpeaker: Boolean = false): Int? = deviceTypes.indexOfFirst { isHeadphoneType(it, bluetoothAsSpeaker) }.takeIf { it >= 0 }

    fun isHeadphoneType(deviceType: Int?, bluetoothAsSpeaker: Boolean = false): Boolean {
        if (deviceType == null) {
            return false
        }
        if (bluetoothAsSpeaker && deviceType in BLUETOOTH_DEVICE_TYPES) {
            return false
        }
        return deviceType in HEADPHONE_DEVICE_TYPES
    }

    companion object {
        val HEADPHONE_DEVICE_TYPES: Set<Int> = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )

        val BLUETOOTH_DEVICE_TYPES: Set<Int> = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
        )
    }
}
