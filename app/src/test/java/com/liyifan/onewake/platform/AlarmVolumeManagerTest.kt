// [INPUT]: 依赖 AlarmVolumeManager、core 包 Alarm/EventLog、Robolectric ShadowAudioManager 与 TemporaryFolder
// [OUTPUT]: 提供 R5 音量调高与试跑结束后恢复原值的单元测试
// [POS]: app 测试的音量策略执行器测试。用 Robolectric 虚拟 AudioManager 验证 STREAM_ALARM 的调高与恢复。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.storage.EventLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AlarmVolumeManagerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audioManager: AudioManager = context.getSystemService(AudioManager::class.java)
    private val shadowAudioManager = Shadows.shadowOf(audioManager)

    private fun eventLog(): EventLog = EventLog(File(temporaryFolder.root, "events.log"))

    private fun alarm(autoVolume: Boolean = true): Alarm = Alarm(
        id = "vol-a1",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        autoVolume = autoVolume,
    )

    @Test
    fun raises_low_volume_and_restore_returns_to_original_index() {
        shadowAudioManager.setStreamMaxVolume(MAX_VOLUME)
        shadowAudioManager.setStreamVolume(LOW_VOLUME)
        val log = eventLog()
        val manager = AlarmVolumeManager(audioManager, log)

        manager.raiseIfNeeded(alarm())

        val raisedIndex = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
        assertTrue(raisedIndex > LOW_VOLUME)
        assertTrue(log.readAll().any { it.type == "VOLUME_RAISED" })

        manager.restore()

        assertEquals(LOW_VOLUME, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
        assertTrue(log.readAll().any { it.type == "VOLUME_RESTORED" })
    }

    @Test
    fun restore_without_raise_is_noop() {
        shadowAudioManager.setStreamMaxVolume(MAX_VOLUME)
        shadowAudioManager.setStreamVolume(LOW_VOLUME)
        val log = eventLog()
        val manager = AlarmVolumeManager(audioManager, log)

        manager.restore()

        assertEquals(LOW_VOLUME, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
        assertTrue(log.readAll().isEmpty())
    }

    @Test
    fun does_not_raise_when_auto_volume_disabled_or_volume_already_safe() {
        shadowAudioManager.setStreamMaxVolume(MAX_VOLUME)
        shadowAudioManager.setStreamVolume(LOW_VOLUME)
        val manager = AlarmVolumeManager(audioManager, eventLog())

        manager.raiseIfNeeded(alarm(autoVolume = false))
        assertEquals(LOW_VOLUME, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))

        shadowAudioManager.setStreamVolume(MAX_VOLUME)
        manager.raiseIfNeeded(alarm(autoVolume = true))
        assertEquals(MAX_VOLUME, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun restore_is_idempotent_and_logs_once() {
        shadowAudioManager.setStreamMaxVolume(MAX_VOLUME)
        shadowAudioManager.setStreamVolume(LOW_VOLUME)
        val log = eventLog()
        val manager = AlarmVolumeManager(audioManager, log)
        manager.raiseIfNeeded(alarm())

        manager.restore()
        shadowAudioManager.setStreamVolume(SAFE_VOLUME)
        manager.restore()

        assertEquals(SAFE_VOLUME, audioManager.getStreamVolume(AudioManager.STREAM_ALARM))
        assertEquals(1, log.readAll().count { it.type == "VOLUME_RESTORED" })
    }

    companion object {
        private const val MAX_VOLUME = 7
        private const val LOW_VOLUME = 1
        private const val SAFE_VOLUME = 6
    }
}
