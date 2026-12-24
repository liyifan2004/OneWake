// [INPUT]: 依赖 android.media.AudioAttributes/AudioDeviceInfo/AudioManager/RingtoneManager、AlarmMediaPlayer、core 包 Alarm/OutputChannel、AlarmVolumeManager 与 RouteDetector、EventLog
// [OUTPUT]: 提供 AlarmOutputController（实现 AlarmOutput）：按通道启动耳机/扬声器/震动输出（自定义铃声 URI 优先，读取失败回退内置渐强音）、停止全部输出、立即停声、R5 音量策略与试跑音量恢复
// [POS]: platform 包的输出执行器。通过 AlarmMediaPlayer 绑定设备：耳机通道绑定命中的耳机并在播放后校验 routedDevice（R11，蓝牙设备按音箱开关过滤）；兜底显式绑定内置扬声器（R10）；自定义铃声读取失败时按内置渐强音、系统默认闹铃顺序回退；全失败回退震动，绝不外放。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.VibrationEffect
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.EventLog
import java.io.IOException

class AlarmOutputController(
    context: Context,
    private val eventLog: EventLog,
    private val routeDetector: RouteDetector,
    private val playerFactory: () -> AlarmMediaPlayer = { AndroidAlarmMediaPlayer() },
) : AlarmOutput {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val volumeManager = AlarmVolumeManager(audioManager, eventLog)
    private val routeClassifier = OutputRouteClassifier()
    private var mediaPlayer: AlarmMediaPlayer? = null

    override fun start(channel: OutputChannel, alarm: Alarm) {
        when (channel) {
            OutputChannel.NONE -> Unit
            OutputChannel.VIBRATE -> startVibrate()
            OutputChannel.HEADPHONE -> startHeadphone(alarm)
            OutputChannel.SPEAKER -> startSpeaker(alarm)
        }
    }

    override fun stopAll() {
        stopMedia()
        stopVibrate()
    }

    fun stopAudioImmediately() {
        stopMedia()
    }

    override fun vibrateOnce() {
        Vibrations.vibrateOnce(appContext)
    }

    override fun restoreRaisedVolume() {
        volumeManager.restore()
    }

    private fun startHeadphone(alarm: Alarm) {
        stopVibrate()
        val device = routeDetector.findHeadphoneDevice(alarm.bluetoothDevicesAreSpeakers)
        if (device == null) {
            eventLog.record("HEADPHONE_ROUTE_UNAVAILABLE", alarm.id)
            startVibrate()
            return
        }
        if (!startMedia(alarm, device, OutputTarget.HEADPHONE)) {
            startVibrate()
        }
    }

    private fun startSpeaker(alarm: Alarm) {
        stopVibrate()
        val device = routeDetector.findBuiltInSpeakerDevice()
        if (device == null) {
            eventLog.record("SPEAKER_ROUTE_UNAVAILABLE", alarm.id)
            startVibrate()
            return
        }
        if (!startMedia(alarm, device, OutputTarget.SPEAKER)) {
            startVibrate()
        }
    }

    private fun startVibrate() {
        stopMedia()
        val vibrator = Vibrations.alarmVibrator(appContext) ?: return
        if (!vibrator.hasVibrator()) {
            return
        }
        vibrator.vibrate(VibrationEffect.createWaveform(VIBRATE_PATTERN, REPEAT_FROM_START))
    }

    private fun startMedia(alarm: Alarm, device: AudioDeviceInfo, target: OutputTarget): Boolean {
        stopMedia()
        volumeManager.raiseIfNeeded(alarm)
        val sources = listOfNotNull(
            alarm.ringtoneUri?.takeIf { it.isNotBlank() }?.let(Uri::parse),
            builtInToneUri(),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        )
        return sources.any { uri -> playSource(uri, device, target, alarm) }
    }

    private fun builtInToneUri(): Uri = Uri.parse("android.resource://${appContext.packageName}/${R.raw.ring_crescendo}")

    private fun playSource(uri: Uri, device: AudioDeviceInfo, target: OutputTarget, alarm: Alarm): Boolean {
        val player = playerFactory()
        return try {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            if (!player.setPreferredDevice(device)) {
                eventLog.record(target.routeRejectedEvent, alarm.id)
                player.release()
                return false
            }
            player.setDataSource(appContext, uri)
            player.setLooping(true)
            player.prepare()
            player.start()
            if (target == OutputTarget.HEADPHONE && !routeClassifier.isHeadphoneType(player.routedDeviceType(), alarm.bluetoothDevicesAreSpeakers)) {
                eventLog.record("HEADPHONE_ROUTE_MISMATCH", alarm.id)
                stopAndRelease(player)
                return false
            }
            mediaPlayer = player
            true
        } catch (error: IOException) {
            failMedia(player, alarm, error)
            false
        } catch (error: IllegalStateException) {
            failMedia(player, alarm, error)
            false
        } catch (error: SecurityException) {
            failMedia(player, alarm, error)
            false
        } catch (error: IllegalArgumentException) {
            failMedia(player, alarm, error)
            false
        }
    }

    private fun stopAndRelease(player: AlarmMediaPlayer) {
        try {
            player.stop()
        } catch (_: IllegalStateException) {
            // 播放器已停止或未开始，忽略停止异常。
        }
        player.release()
    }

    private fun failMedia(player: AlarmMediaPlayer, alarm: Alarm, error: Exception) {
        eventLog.record("AUDIO_ERROR", alarm.id, error.javaClass.simpleName)
        player.release()
    }

    private fun stopMedia() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        stopAndRelease(player)
    }

    private fun stopVibrate() {
        Vibrations.alarmVibrator(appContext)?.cancel()
    }

    private enum class OutputTarget(val routeRejectedEvent: String) {
        HEADPHONE("HEADPHONE_ROUTE_REJECTED"),
        SPEAKER("SPEAKER_ROUTE_REJECTED"),
    }

    companion object {
        private const val REPEAT_FROM_START = 0
        private val VIBRATE_PATTERN = longArrayOf(0L, 600L, 400L)
    }
}
