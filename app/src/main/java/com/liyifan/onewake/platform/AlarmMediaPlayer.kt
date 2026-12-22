// [INPUT]: 依赖 android.media.MediaPlayer/AudioAttributes/AudioDeviceInfo 与 android.net.Uri
// [OUTPUT]: 提供 AlarmMediaPlayer 接口与 AndroidAlarmMediaPlayer 真实实现
// [POS]: platform 包的播放器抽象。AlarmOutputController 通过它绑定设备与读取 routedDevice，测试可注入假实现验证 R10/R11。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.MediaPlayer
import android.net.Uri

interface AlarmMediaPlayer {
    fun setAudioAttributes(attributes: AudioAttributes)

    fun setPreferredDevice(device: AudioDeviceInfo): Boolean

    fun setDataSource(context: Context, uri: Uri)

    fun setLooping(looping: Boolean)

    fun prepare()

    fun start()

    fun routedDeviceType(): Int?

    fun stop()

    fun release()
}

class AndroidAlarmMediaPlayer : AlarmMediaPlayer {
    private val player = MediaPlayer()

    override fun setAudioAttributes(attributes: AudioAttributes) {
        player.setAudioAttributes(attributes)
    }

    override fun setPreferredDevice(device: AudioDeviceInfo): Boolean = player.setPreferredDevice(device)

    override fun setDataSource(context: Context, uri: Uri) {
        player.setDataSource(context, uri)
    }

    override fun setLooping(looping: Boolean) {
        player.isLooping = looping
    }

    override fun prepare() {
        player.prepare()
    }

    override fun start() {
        player.start()
    }

    override fun routedDeviceType(): Int? = player.routedDevice?.type

    override fun stop() {
        player.stop()
    }

    override fun release() {
        player.release()
    }
}
