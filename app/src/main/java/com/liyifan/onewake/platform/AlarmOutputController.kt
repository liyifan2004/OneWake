// [INPUT]: 依赖 android.media.MediaPlayer/AudioAttributes/RingtoneManager/AudioManager、core 包 Alarm/OutputChannel/VolumePolicy 与 RouteDetector、EventLog
// [OUTPUT]: 提供 AlarmOutputController：按通道启动耳机/扬声器/震动输出、停止全部输出、立即停声与 R5 音量策略
// [POS]: platform 包的输出执行器。耳机通道绑定命中的耳机设备并在播放后校验 getRoutedDevice()（R11）；兜底显式绑定内置扬声器（R10）；失败回退震动，绝不外放。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.VibrationEffect
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.rules.VolumePolicy
import com.liyifan.onewake.core.storage.EventLog
import java.io.IOException

class AlarmOutputController(
    context: Context,
    private val eventLog: EventLog,
    private val routeDetector: RouteDetector,
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val routeClassifier = OutputRouteClassifier()
    private var mediaPlayer: MediaPlayer? = null

    fun start(channel: OutputChannel, alarm: Alarm) {
        when (channel) {
            OutputChannel.NONE -> Unit
            OutputChannel.VIBRATE -> startVibrate()
            OutputChannel.HEADPHONE -> startHeadphone(alarm)
            OutputChannel.SPEAKER -> startSpeaker(alarm)
        }
    }

    fun stopAll() {
        stopMedia()
        stopVibrate()
    }

    fun stopAudioImmediately() {
        stopMedia()
    }

    fun vibrateOnce() {
        Vibrations.vibrateOnce(appContext)
    }

    private fun startHeadphone(alarm: Alarm) {
        stopVibrate()
        val device = routeDetector.findHeadphoneDevice()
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
        applyVolumePolicy(alarm)
        val sources = listOfNotNull(
            builtInToneUri(),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
        )
        return sources.any { uri -> playSource(uri, device, target, alarm) }
    }

    private fun builtInToneUri(): Uri = Uri.parse("android.resource://${appContext.packageName}/${R.raw.ring_crescendo}")

    private fun playSource(uri: Uri, device: AudioDeviceInfo, target: OutputTarget, alarm: Alarm): Boolean {
        val player = MediaPlayer()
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
            player.isLooping = true
            player.prepare()
            player.start()
            if (target == OutputTarget.HEADPHONE && !routeClassifier.isHeadphoneType(player.routedDevice?.type)) {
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

    private fun stopAndRelease(player: MediaPlayer) {
        try {
            player.stop()
        } catch (_: IllegalStateException) {
            // 播放器已停止或未开始，忽略停止异常。
        }
        player.release()
    }

    private fun failMedia(player: MediaPlayer, alarm: Alarm, error: Exception) {
        eventLog.record("AUDIO_ERROR", alarm.id, error.javaClass.simpleName)
        player.release()
    }

    private fun applyVolumePolicy(alarm: Alarm) {
        val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        if (maxVolume <= 0) {
            return
        }
        val currentPercent = audioManager.getStreamVolume(AudioManager.STREAM_ALARM) * PERCENT_MAX / maxVolume
        val adjustment = VolumePolicy.evaluate(alarm, currentPercent)
        val targetPercent = adjustment.targetVolumePercent ?: return
        val targetIndex = (maxVolume * targetPercent + PERCENT_MAX / 2) / PERCENT_MAX
        audioManager.setStreamVolume(AudioManager.STREAM_ALARM, targetIndex, 0)
        eventLog.record("VOLUME_RAISED", alarm.id, "to=$targetPercent")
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
        private const val PERCENT_MAX = 100
        private const val REPEAT_FROM_START = 0
        private val VIBRATE_PATTERN = longArrayOf(0L, 600L, 400L)
    }
}
