// [INPUT]: 依赖 AlarmRingingService、AlarmIntents、RingActivity、appContainer()、core 包 Alarm/AlarmSchedule/Mode、Robolectric ShadowAlarmManager/ShadowService/ShadowApplication 与 java.time
// [OUTPUT]: 提供 R12 响铃会话持久化与恢复、Start 时登记下次重复、所有早退路径先 startForeground（评审 2）、R14 无通知权限直接拉起响铃页、贪睡（顺延、deadline 重算、上限、严格静音、SNOOZED 事件）与 R9 兜底阶段耳机重连切回耳机/再断开回外放事件记录测试
// [POS]: app 测试的响铃服务测试。用 Robolectric 创建真实 Service 与 OneWakeApplication 容器，验证服务接线。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.Service
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.RingActivity
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.storage.activeRingingSession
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowService
import java.time.DayOfWeek
import java.time.ZoneId

@Implements(Service::class)
class RecordingShadowService : ShadowService() {
    @Implementation
    protected override fun startForeground(id: Int, notification: Notification) {
        lifecycleCalls += CALL_START_FOREGROUND
        super.startForeground(id, notification)
    }

    @Implementation
    protected override fun stopForeground(flags: Int) {
        lifecycleCalls += CALL_STOP_FOREGROUND
        super.stopForeground(flags)
    }

    @Implementation
    protected override fun stopSelf() {
        lifecycleCalls += CALL_STOP_SELF
        super.stopSelf()
    }

    companion object {
        const val CALL_START_FOREGROUND = "startForeground"
        const val CALL_STOP_FOREGROUND = "stopForeground"
        const val CALL_STOP_SELF = "stopSelf"
        val lifecycleCalls: MutableList<String> = mutableListOf()
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], shadows = [RecordingShadowService::class])
class AlarmRingingServiceTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val alarmManager: AlarmManager = application.getSystemService(AlarmManager::class.java)
    private val shadowAlarmManager: ShadowAlarmManager = Shadows.shadowOf(alarmManager)
    private val zone: ZoneId = ZoneId.systemDefault()
    private lateinit var service: AlarmRingingService

    @Before
    fun setUp() {
        RecordingShadowService.lifecycleCalls.clear()
        service = Robolectric.buildService(AlarmRingingService::class.java).create().get()
    }

    @After
    fun tearDown() {
        service.onDestroy()
    }

    private fun repeatingAlarm(
        id: String,
        mode: Mode = Mode.FALLBACK,
        snoozeMinutes: Int = Alarm.DEFAULT_SNOOZE_MINUTES,
        snoozeMaxCount: Int = Alarm.DEFAULT_SNOOZE_MAX_COUNT,
    ): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = DayOfWeek.entries.toSet(),
        enabled = true,
        label = "起床",
        mode = mode,
        snoozeMinutes = snoozeMinutes,
        snoozeMaxCount = snoozeMaxCount,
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
    fun service_records_first_speaker_started_timestamp_when_fallback_output_starts() {
        val alarm = repeatingAlarm("svc-speaker-ts")
        container.alarmRepository.saveAll(listOf(alarm))
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)
        assertNull(container.sessionStore.activeRingingSession()?.speakerStartedAtMillis)

        val before = System.currentTimeMillis()
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, alarm.id), 0, 1)
        val after = System.currentTimeMillis()

        val startedAt = container.sessionStore.activeRingingSession()?.speakerStartedAtMillis
        assertNotNull(startedAt)
        assertTrue("首次外放时间戳应在服务起算：$startedAt", startedAt == null || startedAt in before..after)
    }

    @Test
    fun ringing_session_persists_active_channel_and_fallback_escalation_updates_it() {
        val alarm = repeatingAlarm("svc-channel")
        container.alarmRepository.saveAll(listOf(alarm))

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)
        val started = container.sessionStore.activeRingingSession()?.activeChannel
        assertTrue(
            "起响输出通道应为耳机或震动：$started",
            started == OutputChannel.HEADPHONE || started == OutputChannel.VIBRATE,
        )

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, alarm.id), 0, 1)

        assertEquals(OutputChannel.SPEAKER, container.sessionStore.activeRingingSession()?.activeChannel)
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

    @Test
    fun high_all_early_exit_paths_call_start_foreground_before_stopping() {
        val disabled = repeatingAlarm("svc-disabled").copy(enabled = false)
        container.alarmRepository.saveAll(listOf(disabled))
        val invalidIntents = listOf(
            Intent(application, AlarmRingingService::class.java),
            Intent(application, AlarmRingingService::class.java).apply {
                action = AlarmIntents.ACTION_SERVICE_START
            },
            Intent(application, AlarmRingingService::class.java).apply {
                action = AlarmIntents.ACTION_SERVICE_START
                putExtra(AlarmIntents.EXTRA_ALARM_ID, "missing-alarm")
            },
            Intent(application, AlarmRingingService::class.java).apply {
                action = AlarmIntents.ACTION_SERVICE_START
                putExtra(AlarmIntents.EXTRA_ALARM_ID, disabled.id)
            },
            Intent(application, AlarmRingingService::class.java).apply {
                action = "com.liyifan.onewake.action.UNKNOWN"
                putExtra(AlarmIntents.EXTRA_ALARM_ID, disabled.id)
            },
        )
        invalidIntents.forEach { intent ->
            RecordingShadowService.lifecycleCalls.clear()
            val candidate = Robolectric.buildService(AlarmRingingService::class.java).create().get()
            candidate.onStartCommand(intent, 0, 1)
            val calls = RecordingShadowService.lifecycleCalls
            val startIndex = calls.indexOf(RecordingShadowService.CALL_START_FOREGROUND)
            val stopIndex = calls.indexOf(RecordingShadowService.CALL_STOP_SELF)
            assertTrue("必须调用 startForeground：$intent", startIndex >= 0)
            assertTrue("必须先 startForeground 再 stopSelf：$calls", stopIndex > startIndex)
            assertTrue(Shadows.shadowOf(candidate).isStoppedBySelf)
            candidate.onDestroy()
        }
    }

    @Test
    fun r14_without_notification_permission_service_launches_ring_activity_directly() {
        val alarm = repeatingAlarm("svc-r14-direct")
        container.alarmRepository.saveAll(listOf(alarm))
        Shadows.shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)

        val started = Shadows.shadowOf(service).nextStartedActivity
        assertNotNull(started)
        assertEquals(RingActivity::class.java.name, started?.component?.className)
        assertEquals(alarm.id, started?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID))
    }

    @Test
    fun r14_with_notification_permission_service_relies_on_notification_entry() {
        val alarm = repeatingAlarm("svc-r14-granted")
        container.alarmRepository.saveAll(listOf(alarm))
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)

        assertNull(Shadows.shadowOf(service).nextStartedActivity)
    }

    @Test
    fun snooze_schedules_new_start_recomputes_deadline_and_logs_snoozed() {
        val alarm = repeatingAlarm("svc-snooze", snoozeMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)
        val before = System.currentTimeMillis()

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_SNOOZE, alarm.id), 0, 1)

        val after = System.currentTimeMillis()
        val state = container.sessionStore.snoozeState(alarm.id)
        assertEquals(1, state?.count)
        val nextStart = state?.nextStartMillis ?: error("missing snoozed start")
        assertTrue(nextStart in (before + 5 * 60_000L)..(after + 5 * 60_000L))
        assertNull(container.sessionStore.activeRingingSession())
        assertEquals(nextStart, scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_START))
        assertEquals(nextStart + 10 * 60_000L, scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_DEADLINE))
        val snoozedEvents = container.eventLog.readAll().filter { it.type == "SNOOZED" }
        assertEquals(1, snoozedEvents.size)
        assertTrue(snoozedEvents.single().detail.contains("第1次"))
        assertTrue(Shadows.shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun snooze_blocks_at_upper_limit() {
        val alarm = repeatingAlarm("svc-snooze-limit", snoozeMaxCount = 1)
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.recordSnooze(alarm.id, nextStartMillis = System.currentTimeMillis() - 1_000L, count = 1)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_SNOOZE, alarm.id), 0, 1)

        assertEquals(1, container.sessionStore.snoozeState(alarm.id)?.count)
        assertTrue(container.eventLog.readAll().none { it.type == "SNOOZED" })
        assertNotNull(container.sessionStore.activeRingingSession())
    }

    @Test
    fun strict_silent_snooze_works_without_deadline() {
        val alarm = repeatingAlarm("svc-snooze-strict", mode = Mode.STRICT_SILENT)
        container.alarmRepository.saveAll(listOf(alarm))
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_SNOOZE, alarm.id), 0, 1)

        val state = container.sessionStore.snoozeState(alarm.id)
        assertEquals(1, state?.count)
        assertEquals(state?.nextStartMillis, scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_START))
        assertNull(scheduledTrigger(alarm.id, AlarmIntents.ACTION_ALARM_DEADLINE))
        assertEquals(1, container.eventLog.readAll().count { it.type == "SNOOZED" })
    }

    @Test
    fun r9_fallback_reconnect_switches_to_headphone_and_disconnect_returns_to_speaker_in_event_log() {
        val alarm = repeatingAlarm("svc-r9")
        container.alarmRepository.saveAll(listOf(alarm))
        val audioManager: AudioManager = application.getSystemService(AudioManager::class.java)
        val shadowAudioManager = Shadows.shadowOf(audioManager)
        val speaker = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build()
        val wiredHeadphone = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build()
        shadowAudioManager.setOutputDevices(listOf(speaker, wiredHeadphone))

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_DEADLINE, alarm.id), 0, 1)
        assertTrue(container.eventLog.readAll().any { it.type == "DEADLINE_ESCALATED" })

        shadowAudioManager.setOutputDevices(listOf(speaker))
        application.sendBroadcast(Intent(Intent.ACTION_HEADSET_PLUG))
        ShadowLooper.idleMainLooper()
        shadowAudioManager.setOutputDevices(listOf(speaker, wiredHeadphone))
        application.sendBroadcast(Intent(Intent.ACTION_HEADSET_PLUG))
        ShadowLooper.idleMainLooper()

        val afterReconnect = container.eventLog.readAll().map { it.type }
        assertTrue(afterReconnect.contains("HEADPHONE_RESUMED"))

        shadowAudioManager.setOutputDevices(listOf(speaker))
        application.sendBroadcast(Intent(Intent.ACTION_HEADSET_PLUG))
        ShadowLooper.idleMainLooper()

        val types = container.eventLog.readAll().map { it.type }
        assertTrue("兜底再次断开应回到外放：$types", types.count { it == "DEADLINE_ESCALATED" } >= 2)
        assertTrue("兜底重连不得转震动：$types", types.none { it == "ROUTE_OUTPUT_STOPPED" })
    }

    @Test
    fun confirm_clears_snooze_count() {
        val alarm = repeatingAlarm("svc-snooze-confirm")
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.recordSnooze(alarm.id, nextStartMillis = System.currentTimeMillis() - 1_000L, count = 2)
        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_START, alarm.id), 0, 1)

        service.onStartCommand(serviceIntent(AlarmIntents.ACTION_SERVICE_CONFIRM, alarm.id), 0, 1)

        assertNull(container.sessionStore.snoozeState(alarm.id))
    }
}
