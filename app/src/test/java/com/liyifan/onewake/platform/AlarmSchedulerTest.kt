// [INPUT]: 依赖 AlarmScheduler、AlarmIntents、core 包 Alarm/AlarmSchedule/Mode、Robolectric ShadowAlarmManager 与 java.time
// [OUTPUT]: 提供 R13 调度测试：常规刷新跳过响铃中闹钟、Start 时登记下次重复且保留当前 deadline、deadline 槽位轮换、光唤醒 T_start − L 与贪睡顺延调度、已进入光唤醒窗口时不登记过去的光唤醒触发
// [POS]: app 测试的调度器测试。用 Robolectric 虚拟 AlarmManager 验证实际登记的时刻与槽位。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.schedule.AlarmSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AlarmSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)
    private val shadowAlarmManager: ShadowAlarmManager = Shadows.shadowOf(alarmManager)
    private val zone: ZoneId = ZoneId.systemDefault()

    private var ringingId: String? = null
    private var pendingSnoozeStart: Long? = null
    private var nowMillis: Long = localMillis(2026, 12, 22, 6, 0)
    private val scheduler = AlarmScheduler(
        context = context,
        alarmManager = alarmManager,
        clock = { nowMillis },
        ringingAlarmId = { ringingId },
        snoozedStartMillis = { pendingSnoozeStart },
    )

    private fun localMillis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun dailyAlarm(
        id: String = "a1",
        hour: Int = 7,
        minute: Int = 30,
        days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
        enabled: Boolean = true,
        mode: Mode = Mode.FALLBACK,
        lightWakeEnabled: Boolean = false,
        lightWakeLeadMinutes: Int = Alarm.DEFAULT_LIGHT_WAKE_LEAD_MINUTES,
    ): Alarm = Alarm(
        id = id,
        hour = hour,
        minute = minute,
        days = days,
        enabled = enabled,
        label = "起床",
        mode = mode,
        lightWakeEnabled = lightWakeEnabled,
        lightWakeLeadMinutes = lightWakeLeadMinutes,
    )

    @Suppress("DEPRECATION")
    private fun scheduled(alarmId: String, action: String): ShadowAlarmManager.ScheduledAlarm? = shadowAlarmManager.scheduledAlarms.firstOrNull { scheduledAlarm ->
        val intent = Shadows.shadowOf(scheduledAlarm.operation).savedIntent
        intent.action == action && intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == alarmId
    }

    private fun startTrigger(alarmId: String): Long? = scheduled(alarmId, AlarmIntents.ACTION_ALARM_START)?.triggerAtMs

    private fun deadlineTrigger(alarmId: String): Long? = scheduled(alarmId, AlarmIntents.ACTION_ALARM_DEADLINE)?.triggerAtMs

    private fun lightTrigger(alarmId: String): Long? = scheduled(alarmId, AlarmIntents.ACTION_OPEN_LIGHT_WAKE)?.triggerAtMs

    @Test
    fun schedule_registers_start_and_deadline_for_next_occurrence() {
        val alarm = dailyAlarm()
        scheduler.schedule(alarm)

        val start = localMillis(2026, 12, 22, 7, 30)
        assertEquals(start, startTrigger("a1"))
        assertEquals(start + 10 * 60_000L, deadlineTrigger("a1"))
    }

    @Test
    fun schedule_all_skips_disabled_alarm() {
        scheduler.scheduleAll(listOf(dailyAlarm(id = "a1", enabled = false)))

        assertNull(startTrigger("a1"))
        assertNull(deadlineTrigger("a1"))
    }

    @Test
    fun r13_schedule_all_skips_ringing_alarm_and_keeps_its_deadline() {
        val ringing = dailyAlarm(id = "a1")
        val other = dailyAlarm(id = "a2", hour = 8, minute = 0)
        scheduler.schedule(ringing)
        scheduler.schedule(other)
        ringingId = "a1"
        nowMillis = localMillis(2026, 12, 22, 7, 35)

        scheduler.scheduleAll(listOf(ringing, other))

        assertEquals(localMillis(2026, 12, 22, 7, 30), startTrigger("a1"))
        assertEquals(localMillis(2026, 12, 22, 7, 40), deadlineTrigger("a1"))
        assertEquals(localMillis(2026, 12, 22, 8, 0), startTrigger("a2"))
    }

    @Test
    fun r13_schedule_while_ringing_preserves_deadline_and_moves_next_start() {
        val alarm = dailyAlarm()
        scheduler.schedule(alarm)
        ringingId = "a1"
        nowMillis = localMillis(2026, 12, 22, 7, 35)

        scheduler.schedule(alarm)

        assertEquals(localMillis(2026, 12, 23, 7, 30), startTrigger("a1"))
        assertEquals(localMillis(2026, 12, 22, 7, 40), deadlineTrigger("a1"))
    }

    @Test
    fun r13_next_repeat_start_is_registered_at_start_without_confirm() {
        val alarm = dailyAlarm()
        scheduler.schedule(alarm)
        val startAt = localMillis(2026, 12, 22, 7, 30)

        scheduler.onSessionStarted(alarm, startAt)

        assertEquals(localMillis(2026, 12, 23, 7, 30), startTrigger("a1"))
        assertEquals(localMillis(2026, 12, 22, 7, 40), deadlineTrigger("a1"))
    }

    @Test
    fun r13_deadline_handling_registers_next_occurrence_deadline_slot() {
        val alarm = dailyAlarm()
        scheduler.schedule(alarm)
        val ringingNow = localMillis(2026, 12, 22, 7, 40)

        scheduler.onDeadlineElapsed(alarm, ringingNow)

        assertEquals(localMillis(2026, 12, 23, 7, 30), startTrigger("a1"))
        assertEquals(localMillis(2026, 12, 23, 7, 40), deadlineTrigger("a1"))
    }

    @Test
    fun one_shot_alarm_clears_start_slot_after_start_and_keeps_current_deadline() {
        val alarm = dailyAlarm(days = emptySet())
        scheduler.schedule(alarm)
        val startAt = localMillis(2026, 12, 22, 7, 30)

        scheduler.onSessionStarted(alarm, startAt)

        assertNull(startTrigger("a1"))
        assertEquals(localMillis(2026, 12, 22, 7, 40), deadlineTrigger("a1"))
    }

    @Test
    fun strict_silent_alarm_never_registers_deadline() {
        val alarm = dailyAlarm(mode = Mode.STRICT_SILENT)
        scheduler.schedule(alarm)

        assertTrue(startTrigger("a1") != null)
        assertNull(deadlineTrigger("a1"))
        assertEquals(
            AlarmSchedule.nextTriggerMillis(alarm, nowMillis, zone),
            startTrigger("a1"),
        )
    }

    @Test
    fun light_wake_schedules_lead_minutes_before_start() {
        val alarm = dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 10)
        scheduler.schedule(alarm)

        val start = localMillis(2026, 12, 22, 7, 30)
        assertEquals(start - 10 * 60_000L, lightTrigger("a1"))
        assertEquals(start, startTrigger("a1"))
    }

    @Test
    fun light_wake_disabled_or_zero_lead_schedules_nothing() {
        scheduler.schedule(dailyAlarm(lightWakeEnabled = false))
        assertNull(lightTrigger("a1"))

        scheduler.schedule(dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 0))
        assertNull(lightTrigger("a1"))
    }

    @Test
    fun light_wake_cancels_with_alarm() {
        scheduler.schedule(dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 15))
        assertTrue(lightTrigger("a1") != null)

        scheduler.cancel("a1")

        assertNull(lightTrigger("a1"))
    }

    @Test
    fun r13_next_repeat_registers_next_light_wake() {
        val alarm = dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 20)
        scheduler.schedule(alarm)
        val startAt = localMillis(2026, 12, 22, 7, 30)

        scheduler.onSessionStarted(alarm, startAt)

        assertEquals(localMillis(2026, 12, 23, 7, 10), lightTrigger("a1"))
    }

    @Test
    fun light_wake_trigger_already_past_is_not_scheduled_in_the_past() {
        nowMillis = localMillis(2026, 12, 22, 7, 25)
        val alarm = dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 10)

        scheduler.schedule(alarm)

        assertEquals(localMillis(2026, 12, 22, 7, 30), startTrigger("a1"))
        assertNull("已过去的 T_start − L 不得登记为立即触发", lightTrigger("a1"))
    }

    @Test
    fun snoozed_start_registers_new_start_and_recomputed_deadline() {
        val alarm = dailyAlarm(mode = Mode.FALLBACK)
        val snoozedStart = nowMillis + 5 * 60_000L
        pendingSnoozeStart = snoozedStart

        scheduler.schedule(alarm)

        assertEquals(snoozedStart, startTrigger("a1"))
        assertEquals(snoozedStart + 10 * 60_000L, deadlineTrigger("a1"))
    }

    @Test
    fun snoozed_start_cancels_light_wake() {
        val alarm = dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 10)
        scheduler.schedule(alarm)
        assertTrue(lightTrigger("a1") != null)
        pendingSnoozeStart = nowMillis + 5 * 60_000L

        scheduler.schedule(alarm)

        assertNull(lightTrigger("a1"))
    }

    @Test
    fun regular_reschedule_preserves_pending_snooze_start_without_light() {
        val alarm = dailyAlarm(lightWakeEnabled = true, lightWakeLeadMinutes = 10)
        pendingSnoozeStart = nowMillis + 5 * 60_000L

        scheduler.schedule(alarm)

        assertEquals(pendingSnoozeStart, startTrigger("a1"))
        assertEquals(pendingSnoozeStart!! + 10 * 60_000L, deadlineTrigger("a1"))
        assertNull(lightTrigger("a1"))
    }

    @Test
    fun stale_snooze_start_does_not_override_next_regular_trigger() {
        val alarm = dailyAlarm()
        pendingSnoozeStart = nowMillis - 1_000L

        scheduler.schedule(alarm)

        assertEquals(localMillis(2026, 12, 22, 7, 30), startTrigger("a1"))
    }
}
