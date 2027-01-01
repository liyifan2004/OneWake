// [INPUT]: 依赖 storage 包的 WakeSessionStore 与 RingingSession、JUnit 与 TemporaryFolder
// [OUTPUT]: 提供 R12 单条/多条响铃会话持久化（按 alarmId 独立增删、开始时间排序、旧版 ringing 字段迁移）、R4 断连已提醒标记与贪睡顺延记录持久化的单元测试
// [POS]: storage 包会话存储测试。验证跨实例可恢复、按 alarmId 清空、损坏文件回退与原子写入。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import com.liyifan.onewake.core.model.OutputChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class WakeSessionStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun file(): File = File(temporaryFolder.root, "wake_session.json")

    @Test
    fun r12_ringing_session_survives_new_store_instance() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a1", startAtMillis = 1_766_380_800_000L)

        val reopened = WakeSessionStore(file()).activeRingingSession()

        assertEquals(RingingSession(alarmId = "a1", startAtMillis = 1_766_380_800_000L), reopened)
    }

    @Test
    fun r12_clear_ringing_session_removes_only_session_and_keeps_alert_markers() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a1", startAtMillis = 100L)
        store.recordDisconnectAlert(alarmId = "a1", atMillis = 50L)

        store.clearRingingSession()

        val reopened = WakeSessionStore(file())
        assertNull(reopened.activeRingingSession())
        assertEquals(50L, reopened.lastDisconnectAlertAt("a1"))
    }

    @Test
    fun r4_disconnect_alert_marker_is_persisted_per_alarm() {
        val store = WakeSessionStore(file())
        store.recordDisconnectAlert(alarmId = "a1", atMillis = 1_000L)
        store.recordDisconnectAlert(alarmId = "a2", atMillis = 2_000L)

        val reopened = WakeSessionStore(file())

        assertEquals(1_000L, reopened.lastDisconnectAlertAt("a1"))
        assertEquals(2_000L, reopened.lastDisconnectAlertAt("a2"))
        assertNull(reopened.lastDisconnectAlertAt("a3"))
    }

    @Test
    fun missing_blank_or_corrupt_file_falls_back_to_empty_state() {
        val missing = WakeSessionStore(file())
        assertNull(missing.activeRingingSession())
        assertNull(missing.lastDisconnectAlertAt("a1"))

        val target = file()
        target.writeText("   \n")
        assertNull(WakeSessionStore(target).activeRingingSession())

        target.writeText("{ not json")
        assertNull(WakeSessionStore(target).activeRingingSession())
    }

    @Test
    fun snooze_state_is_persisted_per_alarm_and_cleared_independently() {
        val store = WakeSessionStore(file())
        store.recordSnooze(alarmId = "a1", nextStartMillis = 5_000L, count = 2)
        store.recordSnooze(alarmId = "a2", nextStartMillis = 9_000L, count = 1)

        val reopened = WakeSessionStore(file())
        assertEquals(SnoozeState(nextStartMillis = 5_000L, count = 2), reopened.snoozeState("a1"))
        assertEquals(SnoozeState(nextStartMillis = 9_000L, count = 1), reopened.snoozeState("a2"))

        reopened.clearSnooze("a1")
        assertNull(WakeSessionStore(file()).snoozeState("a1"))
        assertEquals(9_000L, WakeSessionStore(file()).snoozeState("a2")?.nextStartMillis)
    }

    @Test
    fun snooze_state_survives_clear_ringing_session() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a1", startAtMillis = 100L)
        store.recordSnooze(alarmId = "a1", nextStartMillis = 5_000L, count = 1)

        store.clearRingingSession()

        assertNull(WakeSessionStore(file()).activeRingingSession())
        assertEquals(1, WakeSessionStore(file()).snoozeState("a1")?.count)
    }

    @Test
    fun r12_speaker_started_at_is_recorded_once_for_active_alarm_and_survives_reopen() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a1", startAtMillis = 100L)

        store.recordSpeakerStarted(alarmId = "a2", atMillis = 150L)
        store.recordSpeakerStarted(alarmId = "a1", atMillis = 200L)
        store.recordSpeakerStarted(alarmId = "a1", atMillis = 900L)

        val reopened = WakeSessionStore(file()).activeRingingSession()
        assertEquals(200L, reopened?.speakerStartedAtMillis)
    }

    @Test
    fun r12_new_ringing_session_resets_speaker_started_at() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a1", startAtMillis = 100L)
        store.recordSpeakerStarted(alarmId = "a1", atMillis = 200L)

        store.startRingingSession(alarmId = "a1", startAtMillis = 300L)

        assertNull(WakeSessionStore(file()).activeRingingSession()?.speakerStartedAtMillis)
    }

    @Test
    fun active_channel_is_persisted_and_updated_for_active_alarm_across_reopen() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a1", startAtMillis = 100L, activeChannel = OutputChannel.VIBRATE)
        assertEquals(OutputChannel.VIBRATE, WakeSessionStore(file()).activeRingingSession()?.activeChannel)

        store.recordActiveChannel(alarmId = "a1", channel = OutputChannel.SPEAKER)
        assertEquals(OutputChannel.SPEAKER, WakeSessionStore(file()).activeRingingSession()?.activeChannel)

        store.recordActiveChannel(alarmId = "a2", channel = OutputChannel.HEADPHONE)
        assertEquals(OutputChannel.SPEAKER, WakeSessionStore(file()).activeRingingSession()?.activeChannel)

        store.recordActiveChannel(alarmId = "a1", channel = OutputChannel.HEADPHONE)
        assertEquals(OutputChannel.HEADPHONE, WakeSessionStore(file()).activeRingingSession()?.activeChannel)
    }

    @Test
    fun legacy_ringing_session_without_active_channel_decodes_as_unknown() {
        file().writeText("""{"ringing":{"alarmId":"a1","startAtMillis":100}}""")

        val session = WakeSessionStore(file()).activeRingingSession()

        assertEquals("a1", session?.alarmId)
        assertNull(session?.activeChannel)
    }

    @Test
    fun save_leaves_no_temporary_file_behind() {
        val target = file()
        WakeSessionStore(target).startRingingSession(alarmId = "a1", startAtMillis = 1L)

        assertTrue(target.exists())
        assertFalse(File(target.parentFile, "${target.name}.tmp").exists())
    }

    @Test
    fun multiple_ringing_sessions_persist_ordered_and_clear_independently() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "b", startAtMillis = 200L, activeChannel = OutputChannel.VIBRATE)
        store.startRingingSession(alarmId = "a", startAtMillis = 100L, activeChannel = OutputChannel.SPEAKER)
        store.recordSpeakerStarted(alarmId = "a", atMillis = 150L)
        store.recordActiveChannel(alarmId = "b", channel = OutputChannel.SPEAKER)

        val reopened = WakeSessionStore(file())
        assertEquals(listOf("a", "b"), reopened.activeRingingSessions().map { it.alarmId })
        assertEquals(OutputChannel.SPEAKER, reopened.activeRingingSessions().firstOrNull { it.alarmId == "a" }?.activeChannel)
        assertEquals(150L, reopened.activeRingingSessions().firstOrNull { it.alarmId == "a" }?.speakerStartedAtMillis)
        assertEquals("a", reopened.activeRingingSession()?.alarmId)

        reopened.clearRingingSession("a")
        val afterClear = WakeSessionStore(file())
        assertNull(afterClear.activeRingingSessions().firstOrNull { it.alarmId == "a" })
        assertEquals(OutputChannel.SPEAKER, afterClear.activeRingingSessions().firstOrNull { it.alarmId == "b" }?.activeChannel)
        assertEquals(listOf("b"), afterClear.activeRingingSessions().map { it.alarmId })
    }

    @Test
    fun legacy_single_ringing_session_participates_in_multi_session_api() {
        file().writeText("""{"ringing":{"alarmId":"legacy","startAtMillis":100,"activeChannel":"VIBRATE"}}""")
        val store = WakeSessionStore(file())

        assertEquals(listOf("legacy"), store.activeRingingSessions().map { it.alarmId })
        assertEquals(OutputChannel.VIBRATE, store.activeRingingSessions().firstOrNull { it.alarmId == "legacy" }?.activeChannel)

        store.startRingingSession(alarmId = "new", startAtMillis = 200L)
        val reopened = WakeSessionStore(file())
        assertEquals(listOf("legacy", "new"), reopened.activeRingingSessions().map { it.alarmId })
    }

    @Test
    fun restarting_same_alarm_keeps_other_sessions() {
        val store = WakeSessionStore(file())
        store.startRingingSession(alarmId = "a", startAtMillis = 100L)
        store.startRingingSession(alarmId = "b", startAtMillis = 200L)
        store.recordSpeakerStarted(alarmId = "a", atMillis = 150L)

        store.startRingingSession(alarmId = "a", startAtMillis = 300L)

        val reopened = WakeSessionStore(file())
        assertNull(reopened.activeRingingSessions().firstOrNull { it.alarmId == "a" }?.speakerStartedAtMillis)
        assertEquals(300L, reopened.activeRingingSessions().firstOrNull { it.alarmId == "a" }?.startAtMillis)
        assertEquals(200L, reopened.activeRingingSessions().firstOrNull { it.alarmId == "b" }?.startAtMillis)
    }
}
