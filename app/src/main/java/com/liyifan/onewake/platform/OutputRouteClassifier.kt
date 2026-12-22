// [INPUT]: 依赖 android.media.AudioDeviceInfo 的设备类型常量与 core 包的 RouteState
// [OUTPUT]: 提供 OutputRouteClassifier.classify(deviceTypes)，以实际输出设备列表判定 HEADPHONE 或 SPEAKER
// [POS]: platform 包的纯路由判定规则。RouteDetector 把系统设备列表转为类型集合后调用它，不依赖连接状态。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioDeviceInfo
import com.liyifan.onewake.core.model.RouteState

class OutputRouteClassifier {
    fun classify(deviceTypes: Set<Int>): RouteState = if (deviceTypes.any { it in HEADPHONE_DEVICE_TYPES }) {
        RouteState.HEADPHONE
    } else {
        RouteState.SPEAKER
    }

    companion object {
        val HEADPHONE_DEVICE_TYPES: Set<Int> = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_USB_HEADSET,
        )
    }
}
