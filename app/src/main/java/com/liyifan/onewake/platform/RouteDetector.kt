// [INPUT]: 依赖 android.media.AudioManager/AudioDeviceInfo、OutputRouteClassifier 与 core 包 RouteState
// [OUTPUT]: 提供 RouteDetector.currentRoute(bluetoothAsSpeaker)、findBuiltInSpeakerDevice()、findHeadphoneDevice(bluetoothAsSpeaker) 与 currentHeadphoneDeviceName(bluetoothAsSpeaker)
// [POS]: platform 包的实际路由检测器。每次调用都重新查询 GET_DEVICES_OUTPUTS，以设备列表为准，不看连接状态；bluetoothAsSpeaker 为 true 时蓝牙设备按非耳机处理；R11 耳机绑定依赖它返回命中的耳机设备。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.liyifan.onewake.core.model.RouteState

class RouteDetector(context: Context) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val classifier = OutputRouteClassifier()

    fun currentRoute(bluetoothAsSpeaker: Boolean = false): RouteState {
        val devices = outputDevices() ?: return RouteState.SPEAKER
        return classifier.classify(devices.map { it.type }.toSet(), bluetoothAsSpeaker)
    }

    fun findBuiltInSpeakerDevice(): AudioDeviceInfo? {
        val devices = outputDevices() ?: return null
        val index = SpeakerRouteSelector.findBuiltInSpeakerIndex(devices.map { it.type }) ?: return null
        return devices[index]
    }

    fun findHeadphoneDevice(bluetoothAsSpeaker: Boolean = false): AudioDeviceInfo? {
        val devices = outputDevices() ?: return null
        val index = classifier.findHeadphoneIndex(devices.map { it.type }, bluetoothAsSpeaker) ?: return null
        return devices[index]
    }

    fun currentHeadphoneDeviceName(bluetoothAsSpeaker: Boolean = false): String? {
        val device = findHeadphoneDevice(bluetoothAsSpeaker) ?: return null
        return device.productName?.toString()?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun outputDevices(): List<AudioDeviceInfo>? = try {
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
    } catch (_: SecurityException) {
        null
    }
}
