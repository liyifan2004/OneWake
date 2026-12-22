// [INPUT]: 依赖 android.media.AudioManager/AudioDeviceInfo、OutputRouteClassifier 与 core 包 RouteState
// [OUTPUT]: 提供 RouteDetector.currentRoute()、findBuiltInSpeakerDevice() 与 findHeadphoneDevice()
// [POS]: platform 包的实际路由检测器。每次调用都重新查询 GET_DEVICES_OUTPUTS，以设备列表为准，不看连接状态；R11 耳机绑定依赖它返回命中的耳机设备。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.liyifan.onewake.core.model.RouteState

class RouteDetector(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val classifier = OutputRouteClassifier()

    fun currentRoute(): RouteState {
        val devices = outputDevices() ?: return RouteState.SPEAKER
        return classifier.classify(devices.map { it.type }.toSet())
    }

    fun findBuiltInSpeakerDevice(): AudioDeviceInfo? {
        val devices = outputDevices() ?: return null
        val index = SpeakerRouteSelector.findBuiltInSpeakerIndex(devices.map { it.type }) ?: return null
        return devices[index]
    }

    fun findHeadphoneDevice(): AudioDeviceInfo? {
        val devices = outputDevices() ?: return null
        val index = classifier.findHeadphoneIndex(devices.map { it.type }) ?: return null
        return devices[index]
    }

    private fun outputDevices(): List<AudioDeviceInfo>? = try {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
    } catch (_: SecurityException) {
        null
    }
}
