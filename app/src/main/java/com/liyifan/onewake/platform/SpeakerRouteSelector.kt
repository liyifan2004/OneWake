// [INPUT]: 依赖 android.media.AudioDeviceInfo 的设备类型常量
// [OUTPUT]: 提供 SpeakerRouteSelector.findBuiltInSpeakerIndex(deviceTypes)，在输出设备列表中定位内置扬声器下标
// [POS]: platform 包的 R10 路由选择纯规则。RouteDetector 用它取内置扬声器设备，兜底阶段显式 setPreferredDevice 到该设备。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.media.AudioDeviceInfo

object SpeakerRouteSelector {
    fun findBuiltInSpeakerIndex(deviceTypes: List<Int>): Int? = deviceTypes.indexOfFirst { it == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }.takeIf { it >= 0 }
}
