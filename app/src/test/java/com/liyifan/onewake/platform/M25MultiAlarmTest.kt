// [INPUT]: 依赖 AlarmRingingService、AlarmIntents、appContainer()、core 包 Alarm/Mode/OutputChannel、Robolectric 与 java.time
// [OUTPUT]: 提供 M25 F-08 多闹钟重叠测试：按 alarmId 维护独立会话与 deadline、事件归属正确、确认 A 不影响 B、迟到 deadline 不复活已确认闹钟、确认全部一次清空
// [POS]: app 测试的多闹钟响铃隔离契约。覆盖 10-设计改版规格 §19.2：A=07:30、B=07:35 均兜底 10 分钟且都不确认的场景。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], shadows = [RecordingShadowService::class])
class M25MultiAlarmTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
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

    private fun alarm(id: String, hour: Int, minute: Int, mode: Mode = Mode.FALLBACK): Alarm = Alarm(
        id = id,
        hour = hour,
        minute = minute,
        days = DayOfWeek.entries.toSet(),
        enabled = true,
        label = if (id == "a") "起床" else "开会",
        mode = mode,
    )

    private fun serviceIntent(action: String, alarmId: String?): Intent = AlarmIntents.ringingServiceIntent(application, action, alarmId)

    private fun escalatedAlarmIds(): List<String> = container.eventLog.readAll()
        .filter { it.type == "DEADLINE_ESCALATED" }
        .mapNotNull { it.alarmId }

    @Test
    fun overlapping_alarms_keep_independent_deadlines_and_confirm_by_alarm_id() {
        val first = alarm("a", 7, 30)
        val second = alarm("b", 7, 35)
        container.alarmRepository.saveAll(listOf(first, second))

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, first.id), 0, 1)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, second.id), 0, 1)
        assertEquals(listOf(first.id, second.id), container.sessionStore.activeRingingSessions().map { it.alarmId })
        val secondStartChannel = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == second.id }?.activeChannel
        assertNotNull(secondStartChannel)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, first.id), 0, 1)

        assertEquals(OutputChannel.SPEAKER, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == first.id }?.activeChannel)
        assertEquals(secondStartChannel, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == second.id }?.activeChannel)
        assertEquals(listOf(first.id), escalatedAlarmIds())

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, second.id), 0, 1)

        assertEquals(OutputChannel.SPEAKER, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == second.id }?.activeChannel)
        assertEquals(listOf(first.id, second.id), escalatedAlarmIds())

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_CONFIRM, first.id), 0, 1)

        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == first.id })
        assertNotNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == second.id })
        val confirmed = container.eventLog.readAll().filter { it.type == "CONFIRMED" }.map { it.alarmId }
        assertEquals(listOf(first.id), confirmed)
        assertTrue(!Shadows.shadowOf(service).isStoppedBySelf)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, first.id), 0, 1)
        assertNull("已确认闹钟的迟到 deadline 不得复活会话", container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == first.id })
        assertEquals(listOf(first.id, second.id), escalatedAlarmIds())

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_CONFIRM, second.id), 0, 1)

        assertTrue(container.sessionStore.activeRingingSessions().isEmpty())
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
        val allConfirmed = container.eventLog.readAll().filter { it.type == "CONFIRMED" }.map { it.alarmId }
        assertEquals(listOf(first.id, second.id), allConfirmed)
    }

    @Test
    fun deadline_uses_intent_alarm_id_not_latest_alarm_rules() {
        val strict = alarm("a", 7, 30, mode = Mode.STRICT_SILENT)
        val fallback = alarm("b", 7, 35, mode = Mode.FALLBACK)
        container.alarmRepository.saveAll(listOf(strict, fallback))

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, strict.id), 0, 1)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, fallback.id), 0, 1)
        val fallbackStartChannel = container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == fallback.id }?.activeChannel

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, strict.id), 0, 1)

        val ignored = container.eventLog.readAll().filter { it.type == "DEADLINE_IGNORED" }.map { it.alarmId }
        assertEquals(listOf(strict.id), ignored)
        assertTrue(escalatedAlarmIds().isEmpty())
        assertEquals(fallbackStartChannel, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == fallback.id }?.activeChannel)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, fallback.id), 0, 1)

        assertEquals(listOf(fallback.id), escalatedAlarmIds())
        assertEquals(OutputChannel.SPEAKER, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == fallback.id }?.activeChannel)
    }

    @Test
    fun confirming_primary_keeps_other_session_deadline_and_switches_driver() {
        val first = alarm("a", 7, 30)
        val second = alarm("b", 7, 35)
        container.alarmRepository.saveAll(listOf(first, second))
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, first.id), 0, 1)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, second.id), 0, 1)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_CONFIRM, first.id), 0, 1)

        assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == first.id })
        assertNotNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == second.id })
        val secondDeadline = Shadows.shadowOf(application.getSystemService(android.app.AlarmManager::class.java))
            .scheduledAlarms
            .firstOrNull { scheduled ->
                val intent = Shadows.shadowOf(scheduled.operation).savedIntent
                intent.action == AlarmIntents.ACTION_ALARM_DEADLINE &&
                    intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == second.id
            }
        assertNotNull("确认 A 不得取消 B 的 deadline", secondDeadline)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, second.id), 0, 1)
        assertEquals(listOf(second.id), escalatedAlarmIds())
        assertEquals(OutputChannel.SPEAKER, container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == second.id }?.activeChannel)
    }

    @Test
    fun confirm_all_clears_every_session_and_logs_confirmed_per_alarm() {
        val first = alarm("a", 7, 30)
        val second = alarm("b", 7, 35)
        container.alarmRepository.saveAll(listOf(first, second))
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, first.id), 0, 1)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, second.id), 0, 1)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_CONFIRM_ALL, null), 0, 1)

        assertTrue(container.sessionStore.activeRingingSessions().isEmpty())
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
        val confirmed = container.eventLog.readAll().filter { it.type == "CONFIRMED" }.map { it.alarmId }
        assertEquals(listOf(first.id, second.id), confirmed)
    }
}
