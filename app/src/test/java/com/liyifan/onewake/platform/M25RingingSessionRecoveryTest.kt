// [INPUT]: 依赖 AlarmRingingService、RingingSessionRecovery、AlarmIntents、appContainer()、core 包 Alarm/Mode/OutputChannel/SessionRecovery、Robolectric 与 java.time
// [OUTPUT]: 提供 M25 会话恢复测试：过期会话丢弃并写 SESSION_EXPIRED、一次闹钟过期同步停用、时效内会话 RESUME 按持久化通道与兜底阶段真正恢复响铃、无会话确认清空并广播
// [POS]: app 测试的 M25 会话健壮性契约。覆盖 10-设计改版规格 §19.1：过期恢复被丢弃、时效内恢复重新拉起服务、无会话确认可清除界面状态。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.engine.SessionRecovery
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], shadows = [RecordingShadowService::class])
class M25RingingSessionRecoveryTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val shadowNotificationManager: ShadowNotificationManager =
        Shadows.shadowOf(application.getSystemService(NotificationManager::class.java))
    private lateinit var service: AlarmRingingService

    @Before
    fun setUp() {
        RecordingShadowService.lifecycleCalls.clear()
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        service = Robolectric.buildService(AlarmRingingService::class.java).create().get()
    }

    @After
    fun tearDown() {
        service.onDestroy()
    }

    private fun alarm(id: String, days: Set<DayOfWeek> = DayOfWeek.entries.toSet(), mode: Mode = Mode.FALLBACK): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = days,
        enabled = true,
        label = "起床",
        mode = mode,
    )

    private fun resumeIntent(alarmId: String): Intent = AlarmIntents.ringingServiceIntent(application, AlarmIntents.ACTION_SERVICE_RESUME, alarmId)

    private fun ringingNotification(): Notification? = shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)

    @Test
    fun reconcile_discards_expired_session_writes_event_and_disables_one_time_alarm() {
        val oneTime = alarm("expired-once", days = emptySet())
        container.alarmRepository.saveAll(listOf(oneTime))
        val oldStart = System.currentTimeMillis() - (10 + SessionRecovery.FALLBACK_GRACE_MINUTES + 2) * 60_000L
        container.sessionStore.startRingingSession(oneTime.id, oldStart, OutputChannel.SPEAKER)

        val result = container.ringingRecovery.reconcile()

        assertTrue(result.activeSessions.isEmpty())
        assertEquals(listOf(oneTime.id), result.expiredAlarmIds)
        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == oneTime.id })
        val expired = container.eventLog.readAll().singleOrNull { it.type == SessionRecovery.EVENT_SESSION_EXPIRED }
        assertNotNull(expired)
        assertEquals(oneTime.id, expired?.alarmId)
        assertEquals(SessionRecovery.EXPIRED_FALLBACK_PASSED, expired?.detail)
        assertFalse("过期仅一次闹钟必须停用，避免次日重响", container.alarmRepository.loadAll().single().enabled)
    }

    @Test
    fun reconcile_keeps_fresh_sessions_and_expires_only_stale_ones() {
        val fresh = alarm("fresh")
        val stale = alarm("stale")
        container.alarmRepository.saveAll(listOf(fresh, stale))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(fresh.id, now - 60_000L, OutputChannel.VIBRATE)
        container.sessionStore.startRingingSession(
            stale.id,
            now - (10 + SessionRecovery.FALLBACK_GRACE_MINUTES + 1) * 60_000L,
            OutputChannel.SPEAKER,
        )

        val result = container.ringingRecovery.reconcile()

        assertEquals(listOf(fresh.id), result.activeSessions.map { it.alarmId })
        assertEquals(listOf(stale.id), result.expiredAlarmIds)
        assertNotNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == fresh.id })
        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == stale.id })
        assertTrue(container.alarmRepository.loadAll().first { it.id == fresh.id }.enabled)
    }

    @Test
    fun reconcile_discards_session_for_deleted_alarm_with_missing_reason() {
        container.sessionStore.startRingingSession("ghost", System.currentTimeMillis() - 1_000L, OutputChannel.VIBRATE)

        val result = container.ringingRecovery.reconcile()

        assertTrue(result.activeSessions.isEmpty())
        val expired = container.eventLog.readAll().singleOrNull { it.type == SessionRecovery.EVENT_SESSION_EXPIRED }
        assertEquals("ghost", expired?.alarmId)
        assertEquals(SessionRecovery.EXPIRED_ALARM_MISSING, expired?.detail)
        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == "ghost" })
    }

    @Test
    fun resume_fresh_speaker_session_restores_speaker_output_and_keeps_first_speaker_timestamp() {
        val current = alarm("resume-speaker")
        container.alarmRepository.saveAll(listOf(current))
        val now = System.currentTimeMillis()
        val speakerStartedAt = now - 12_000L
        container.sessionStore.startRingingSession(current.id, now - 60_000L, OutputChannel.SPEAKER)
        container.sessionStore.recordSpeakerStarted(current.id, speakerStartedAt)

        service.onStartCommand(resumeIntent(current.id), 0, 1)

        assertFalse("时效内恢复不得自行停止", Shadows.shadowOf(service).isStoppedBySelf)
        val stored = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == current.id }
        assertEquals(OutputChannel.SPEAKER, stored?.activeChannel)
        assertEquals(speakerStartedAt, stored?.speakerStartedAtMillis)
        assertEquals("正在外放", ringingNotification()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    @Test
    fun resume_fresh_vibrate_session_continues_vibrate_and_schedules_deadline() {
        val current = alarm("resume-vibrate")
        container.alarmRepository.saveAll(listOf(current))
        val now = System.currentTimeMillis()
        val startAt = now - 30_000L
        container.sessionStore.startRingingSession(current.id, startAt, OutputChannel.VIBRATE)

        service.onStartCommand(resumeIntent(current.id), 0, 1)

        assertFalse(Shadows.shadowOf(service).isStoppedBySelf)
        val stored = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == current.id }
        assertEquals(OutputChannel.VIBRATE, stored?.activeChannel)
        assertEquals("只震动，不出声", ringingNotification()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        val deadline = Shadows.shadowOf(application.getSystemService(AlarmManager::class.java))
            .scheduledAlarms
            .firstOrNull { scheduled ->
                val intent = Shadows.shadowOf(scheduled.operation).savedIntent
                intent.action == AlarmIntents.ACTION_ALARM_DEADLINE &&
                    intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == current.id
            }
        assertNotNull("恢复后必须保留兜底 deadline 调度", deadline)
        assertEquals(startAt + 10 * 60_000L, deadline?.triggerAtMs)
    }

    @Test
    fun resume_session_whose_deadline_passed_escalates_to_speaker() {
        val current = alarm("resume-past-deadline")
        container.alarmRepository.saveAll(listOf(current))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(current.id, now - 11 * 60_000L, OutputChannel.VIBRATE)

        service.onStartCommand(resumeIntent(current.id), 0, 1)

        assertFalse(Shadows.shadowOf(service).isStoppedBySelf)
        assertEquals(OutputChannel.SPEAKER, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == current.id }?.activeChannel)
        assertTrue(container.eventLog.readAll().any { it.type == "DEADLINE_ESCALATED" && it.alarmId == current.id })
    }

    @Test
    fun resume_legacy_session_without_channel_defaults_to_conservative_vibrate() {
        val current = alarm("resume-legacy")
        container.alarmRepository.saveAll(listOf(current))
        container.sessionStore.startRingingSession(current.id, System.currentTimeMillis() - 30_000L)

        service.onStartCommand(resumeIntent(current.id), 0, 1)

        assertEquals(OutputChannel.VIBRATE, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == current.id }?.activeChannel)
        assertEquals("只震动，不出声", ringingNotification()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    @Test
    fun resume_expired_session_does_not_ring_and_discards_session() {
        val current = alarm("resume-expired")
        container.alarmRepository.saveAll(listOf(current))
        val oldStart = System.currentTimeMillis() - (10 + SessionRecovery.FALLBACK_GRACE_MINUTES + 2) * 60_000L
        container.sessionStore.startRingingSession(current.id, oldStart, OutputChannel.SPEAKER)

        service.onStartCommand(resumeIntent(current.id), 0, 1)

        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == current.id })
        assertNull(ringingNotification())
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
        val expired = container.eventLog.readAll().singleOrNull { it.type == SessionRecovery.EVENT_SESSION_EXPIRED }
        assertEquals(current.id, expired?.alarmId)
        assertEquals(SessionRecovery.EXPIRED_FALLBACK_PASSED, expired?.detail)
    }

    @Test
    fun confirm_without_active_session_broadcasts_ringing_false_and_stops_cleanly() {
        service.onStartCommand(
            AlarmIntents.ringingServiceIntent(application, AlarmIntents.ACTION_SERVICE_CONFIRM, "no-session"),
            0,
            1,
        )

        val broadcasts = Shadows.shadowOf(application).broadcastIntents
        val stateBroadcast = broadcasts.lastOrNull { it.action == AlarmIntents.ACTION_RING_STATE_CHANGED }
        assertNotNull("无活动会话确认也必须广播状态变化以刷新界面", stateBroadcast)
        assertFalse(stateBroadcast?.getBooleanExtra(AlarmIntents.EXTRA_RINGING, true) ?: true)
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun confirm_on_stored_session_without_memory_clears_session_and_logs_confirmed() {
        val current = alarm("stored-confirm", days = emptySet())
        container.alarmRepository.saveAll(listOf(current))
        container.sessionStore.startRingingSession(current.id, System.currentTimeMillis() - 60_000L, OutputChannel.VIBRATE)

        service.onStartCommand(
            AlarmIntents.ringingServiceIntent(application, AlarmIntents.ACTION_SERVICE_CONFIRM, current.id),
            0,
            1,
        )

        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == current.id })
        assertTrue(container.eventLog.readAll().any { it.type == "CONFIRMED" && it.alarmId == current.id })
        assertFalse(container.alarmRepository.loadAll().single().enabled)
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    }
}
