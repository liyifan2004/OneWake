// [INPUT]: 依赖 AlarmOutputController、AlarmMediaPlayer、RouteDetector、Vibrations、core 包 Alarm/Mode、Robolectric 与 AudioDeviceInfoBuilder
// [OUTPUT]: 提供 R10/R11 执行器测试：真实调用 setPreferredDevice、routedDevice 校验失败停声转震动、无设备回退、蓝牙音箱开关与自定义铃声优先/失败回退内置渐强音
// [POS]: app 测试的输出执行器测试。用假 AlarmMediaPlayer 记录设备绑定与路由校验，不依赖真实音频硬件。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.R
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.EventLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import java.io.File
import java.io.IOException

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AlarmOutputControllerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audioManager: AudioManager = context.getSystemService(AudioManager::class.java)
    private val shadowAudioManager = Shadows.shadowOf(audioManager)
    private lateinit var routeDetector: RouteDetector
    private lateinit var eventLog: EventLog

    private val speaker = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build()
    private val wiredHeadphone = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build()
    private val bluetoothDevice = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()

    private val players = mutableListOf<FakeAlarmMediaPlayer>()
    private val failUris = mutableSetOf<Uri>()
    private var acceptedPreferredDevice = true
    private var routedDeviceType: Int? = null

    private class FakeAlarmMediaPlayer(
        private val accepted: () -> Boolean,
        private val routedType: () -> Int?,
        private val failingUris: Set<Uri>,
    ) : AlarmMediaPlayer {
        val preferredDevices = mutableListOf<AudioDeviceInfo>()
        val dataSources = mutableListOf<Uri>()
        var startCount = 0
        var stopCount = 0
        var releaseCount = 0
        var lastLooping = false

        override fun setAudioAttributes(attributes: AudioAttributes) = Unit

        override fun setPreferredDevice(device: AudioDeviceInfo): Boolean {
            preferredDevices += device
            return accepted()
        }

        override fun setDataSource(context: Context, uri: Uri) {
            dataSources += uri
        }

        override fun setLooping(looping: Boolean) {
            lastLooping = looping
        }

        override fun prepare() {
            if (dataSources.lastOrNull() in failingUris) {
                throw IOException("unreadable custom ringtone")
            }
        }

        override fun start() {
            startCount++
        }

        override fun routedDeviceType(): Int? = routedType()

        override fun stop() {
            stopCount++
        }

        override fun release() {
            releaseCount++
        }
    }

    @Before
    fun setUp() {
        players.clear()
        failUris.clear()
        acceptedPreferredDevice = true
        routedDeviceType = null
        shadowAudioManager.setStreamMaxVolume(7)
        shadowAudioManager.setStreamVolume(7)
        routeDetector = RouteDetector(context)
        eventLog = EventLog(File(temporaryFolder.root, "events.log"))
    }

    private fun controller(): AlarmOutputController = AlarmOutputController(
        context = context,
        eventLog = eventLog,
        routeDetector = routeDetector,
        playerFactory = {
            FakeAlarmMediaPlayer(
                accepted = { acceptedPreferredDevice },
                routedType = { routedDeviceType },
                failingUris = failUris.toSet(),
            ).also { players += it }
        },
    )

    private fun alarm(bluetoothDevicesAreSpeakers: Boolean = false): Alarm = Alarm(
        id = "out-a1",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        bluetoothDevicesAreSpeakers = bluetoothDevicesAreSpeakers,
    )

    private fun eventTypes(): List<String> = eventLog.readAll().map { it.type }

    private fun isVibrating(): Boolean = Shadows.shadowOf(Vibrations.alarmVibrator(context)).isVibrating

    @Test
    fun r10_speaker_fallback_binds_built_in_speaker_device() {
        shadowAudioManager.setOutputDevices(listOf(speaker, wiredHeadphone))

        controller().start(OutputChannel.SPEAKER, alarm())

        assertEquals(1, players.size)
        assertEquals(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, players.single().preferredDevices.single().type)
        assertEquals(1, players.single().startCount)
        assertTrue(players.single().lastLooping)
        assertFalse(isVibrating())
    }

    @Test
    fun r11_headphone_binds_matched_headphone_device_and_accepts_headphone_route() {
        shadowAudioManager.setOutputDevices(listOf(speaker, wiredHeadphone))
        routedDeviceType = AudioDeviceInfo.TYPE_WIRED_HEADPHONES

        controller().start(OutputChannel.HEADPHONE, alarm())

        assertEquals(1, players.size)
        assertEquals(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, players.single().preferredDevices.single().type)
        assertEquals(1, players.single().startCount)
        assertFalse(eventTypes().contains("HEADPHONE_ROUTE_MISMATCH"))
        assertFalse(isVibrating())
    }

    @Test
    fun r11_headphone_route_mismatch_stops_releases_and_falls_back_to_vibrate() {
        shadowAudioManager.setOutputDevices(listOf(speaker, wiredHeadphone))
        routedDeviceType = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

        controller().start(OutputChannel.HEADPHONE, alarm())

        assertEquals(2, players.size)
        players.forEach { player ->
            assertEquals(1, player.stopCount)
            assertEquals(1, player.releaseCount)
        }
        assertTrue(eventTypes().contains("HEADPHONE_ROUTE_MISMATCH"))
        assertTrue(isVibrating())
    }

    @Test
    fun r11_headphone_rejected_preferred_device_falls_back_to_vibrate() {
        shadowAudioManager.setOutputDevices(listOf(speaker, wiredHeadphone))
        routedDeviceType = AudioDeviceInfo.TYPE_WIRED_HEADPHONES
        acceptedPreferredDevice = false

        controller().start(OutputChannel.HEADPHONE, alarm())

        assertEquals(2, players.size)
        players.forEach { player ->
            assertEquals(0, player.startCount)
            assertEquals(1, player.releaseCount)
        }
        assertTrue(eventTypes().contains("HEADPHONE_ROUTE_REJECTED"))
        assertTrue(isVibrating())
    }

    @Test
    fun headphone_channel_without_headphone_device_vibrates_without_creating_player() {
        shadowAudioManager.setOutputDevices(listOf(speaker))

        controller().start(OutputChannel.HEADPHONE, alarm())

        assertTrue(players.isEmpty())
        assertTrue(eventTypes().contains("HEADPHONE_ROUTE_UNAVAILABLE"))
        assertTrue(isVibrating())
    }

    @Test
    fun custom_ringtone_is_used_before_built_in_tone() {
        shadowAudioManager.setOutputDevices(listOf(speaker))
        val customUri = Uri.parse("content://media/internal/audio/media/42")

        controller().start(OutputChannel.SPEAKER, alarm().copy(ringtoneUri = customUri.toString()))

        assertEquals(1, players.size)
        assertEquals(listOf(customUri), players.single().dataSources)
        assertEquals(1, players.single().startCount)
    }

    @Test
    fun custom_ringtone_failure_falls_back_to_built_in_tone() {
        shadowAudioManager.setOutputDevices(listOf(speaker))
        val customUri = Uri.parse("content://media/internal/audio/media/42")
        failUris += customUri

        controller().start(OutputChannel.SPEAKER, alarm().copy(ringtoneUri = customUri.toString()))

        val builtInUri = Uri.parse("android.resource://${context.packageName}/${R.raw.ring_crescendo}")
        assertEquals(2, players.size)
        assertEquals(listOf(customUri), players[0].dataSources)
        assertEquals(listOf(builtInUri), players[1].dataSources)
        assertEquals(1, players[1].startCount)
        assertTrue(eventTypes().contains("AUDIO_ERROR"))
    }

    @Test
    fun bluetooth_as_speaker_switch_treats_a2dp_as_unavailable_headphone() {
        shadowAudioManager.setOutputDevices(listOf(speaker, bluetoothDevice))

        controller().start(OutputChannel.HEADPHONE, alarm(bluetoothDevicesAreSpeakers = true))

        assertTrue(players.isEmpty())
        assertTrue(eventTypes().contains("HEADPHONE_ROUTE_UNAVAILABLE"))
        assertTrue(isVibrating())
    }
}
