// [INPUT]: 依赖 AlarmRingingService、AlarmIntents、appContainer()、core 包 Alarm/AlarmSchedule/Mode、Robolectric ShadowAlarmManager 与 java.time
// [OUTPUT]: 提供 R12 响铃会话持久化、Start 时登记下次重复与无活动会话收到 Deadline 的恢复测试
// [POS]: app 测试的响铃服务测试。用 Robolectric 创建真实 Service 与 OneWakeApplication 容器，验证服务接线。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.schedule.AlarmSchedule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.DayOfWeek
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AlarmRingingServiceTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val alarmManager: AlarmManager = application.getSystemService(AlarmManager::class.java)
    private val shadowAlarmManager: ShadowAlarmManager = Shadows.shadowOf(alarmManager)
    private val zone: ZoneId = ZoneId.systemDefault()
    private lateinit var service: AlarmRingingService

    @Before
    fun setUp() {
        service = Robolectric.buildService(AlarmRingingService::class.java).create().get()
    }

    @After
    fun tearDown() {
        service.onDestroy()
    }

    private fun repeatingAlarm(id: String, mode: Mode = Mode.FALLBACK): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = DayOfWeek.entries.toSet(),
        enabled = true,
        label = "起床",
        mode = mode,
    )

    private fun serviceIntent(action: String, alarmId: String): Intent = Intent(application, AlarmRingingService::class.java).apply {
        this.action = action
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
    }

    @Suppress("DEPRECATION")
    private fun scheduledTrigger(alarmId: String, action: String): Long? = shadowAlarmManager.scheduledAlarms
        .firstOrNull { scheduledAlarm ->
            val intent = Shadows.shadowOf(scheduledAlarm.operation).savedIntent
            intent.action == action && intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == alarmId
        }
        ?.triggerAtMs

    @Test
    fun r12_start_persists_ringing_session_and_registers_next_repeat_without_confirm() {
        val alarm = repeatingAlarm("svc-start")
        container.alarmRepository.saveAll(listOf(alarm))

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)

        val session = container.sessionStore.activeRingingSession()
        assertEquals(alarm.id, session?.alarmId)
        val startAt = session?.startAtMillis ?: error("missing session start")
        val expectedNextStart = AlarmSchedule.nextTriggerMillis(alarm, startAt, zone)
        assertEquals(expectedNextStart, scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_START))
        val expectedDeadline = AlarmSchedule.deadlineMillisOrNull(alarm, startAt)
        assertEquals(expectedDeadline, scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_DEADLINE))
    }

    @Test
    fun r12_deadline_without_active_session_escalates_fallback_alarm() {
        val alarm = repeatingAlarm("svc-deadline")
        container.alarmRepository.saveAll(listOf(alarm))
        val oldStart = System.currentTimeMillis() - 11 * 60_000L
        container.sessionStore.startRingingSession(alarm.id, oldStart)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, alarm.id), 0, 1)

        val eventTypes = container.eventLog.readAll().map { it.type }
        assertTrue(eventTypes.contains("DEADLINE_ESCALATED"))
        assertEquals(alarm.id, container.sessionStore.activeRingingSession()?.alarmId)
        val expectedNextStart = AlarmSchedule.nextTriggerMillis(alarm, System.currentTimeMillis(), zone)
        assertEquals(expectedNextStart, scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_START))
    }

    @Test
    fun r12_deadline_without_active_session_ignores_strict_silent_alarm() {
        val alarm = repeatingAlarm("svc-strict", mode = Mode.STRICT_SILENT)
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.startRingingSession(alarm.id, System.currentTimeMillis() - 11 * 60_000L)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, alarm.id), 0, 1)

        val eventTypes = container.eventLog.readAll().map { it.type }
        assertTrue(eventTypes.contains("DEADLINE_IGNORED"))
        assertTrue(!eventTypes.contains("DEADLINE_ESCALATED"))
        assertNull(container.sessionStore.activeRingingSession())
    }
}
