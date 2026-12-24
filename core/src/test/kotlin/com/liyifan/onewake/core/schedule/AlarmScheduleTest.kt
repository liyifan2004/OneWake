// [INPUT]: 依赖 schedule 包 AlarmSchedule、model 包与 testutil 夹具、java.time
// [OUTPUT]: 提供下一次触发、T_deadline 计算、光唤醒触发时刻、断连提醒窗口与 DST/跨时区重算的单元测试
// [POS]: schedule 包测试。显式传入固定 ZoneId 验证纯时间计算不依赖系统时钟。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.schedule

import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmScheduleTest {
    private val zone = ZoneId.of("UTC")

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int = 0): Long = ZonedDateTime.of(year, month, day, hour, minute, second, 0, zone).toInstant().toEpochMilli()

    @Test
    fun one_shot_alarm_later_today_triggers_today() {
        val alarm = alarm(hour = 7, minute = 30, days = emptySet())
        val now = millis(2026, 12, 22, 7, 0)

        assertEquals(millis(2026, 12, 22, 7, 30), AlarmSchedule.nextTriggerMillis(alarm, now, zone))
    }

    @Test
    fun one_shot_alarm_at_or_before_now_triggers_tomorrow() {
        val alarm = alarm(hour = 7, minute = 30, days = emptySet())

        assertEquals(
            millis(2026, 12, 23, 7, 30),
            AlarmSchedule.nextTriggerMillis(alarm, millis(2026, 12, 22, 7, 30), zone),
        )
        assertEquals(
            millis(2026, 12, 23, 7, 30),
            AlarmSchedule.nextTriggerMillis(alarm, millis(2026, 12, 22, 8, 0), zone),
        )
    }

    @Test
    fun repeating_alarm_picks_next_matching_weekday() {
        val alarm = alarm(hour = 6, minute = 0, days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        // 2026-12-22 是星期二。
        val now = millis(2026, 12, 22, 9, 0)

        assertEquals(millis(2026, 12, 23, 6, 0), AlarmSchedule.nextTriggerMillis(alarm, now, zone))
    }

    @Test
    fun repeating_alarm_skips_same_instant_to_next_week() {
        val alarm = alarm(hour = 7, minute = 30, days = setOf(DayOfWeek.TUESDAY))
        val now = millis(2026, 12, 22, 7, 30)

        assertEquals(millis(2026, 12, 29, 7, 30), AlarmSchedule.nextTriggerMillis(alarm, now, zone))
    }

    @Test
    fun deadline_uses_effective_mode_minutes() {
        val start = millis(2026, 12, 22, 7, 30)
        assertEquals(start + 10 * 60_000L, AlarmSchedule.deadlineMillisOrNull(alarm(mode = Mode.FALLBACK), start))
        assertEquals(
            start + 25 * 60_000L,
            AlarmSchedule.deadlineMillisOrNull(alarm(mode = Mode.CUSTOM, deadlineMinutes = 25), start),
        )
        assertNull(AlarmSchedule.deadlineMillisOrNull(alarm(mode = Mode.STRICT_SILENT), start))
        assertNull(AlarmSchedule.deadlineMillisOrNull(alarm(mode = Mode.CUSTOM, deadlineMinutes = 0), start))
    }

    @Test
    fun disconnect_alert_window_checks_thirty_minutes_before_start() {
        val alarm = alarm(hour = 7, minute = 30, days = emptySet(), disconnectAlertWindowMinutes = 30)

        assertTrue(AlarmSchedule.isWithinDisconnectAlertWindow(alarm, millis(2026, 12, 22, 7, 0), zone))
        assertTrue(AlarmSchedule.isWithinDisconnectAlertWindow(alarm, millis(2026, 12, 22, 7, 29, 59), zone))
        assertFalse(AlarmSchedule.isWithinDisconnectAlertWindow(alarm, millis(2026, 12, 22, 6, 59, 59), zone))
    }

    @Test
    fun spring_forward_dst_keeps_alarm_at_local_wall_time() {
        val newYork = ZoneId.of("America/New_York")
        val alarm = alarm(hour = 7, minute = 30, days = setOf(DayOfWeek.SUNDAY))
        val now = ZonedDateTime.of(2026, 3, 7, 8, 0, 0, 0, newYork).toInstant().toEpochMilli()

        val trigger = AlarmSchedule.nextTriggerMillis(alarm, now, newYork)

        assertEquals(ZonedDateTime.of(2026, 3, 8, 7, 30, 0, 0, newYork).toInstant().toEpochMilli(), trigger)
        assertEquals(7, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(trigger), newYork).hour)
    }

    @Test
    fun fall_back_dst_keeps_alarm_at_local_wall_time() {
        val newYork = ZoneId.of("America/New_York")
        val alarm = alarm(hour = 7, minute = 30, days = setOf(DayOfWeek.SUNDAY))
        val now = ZonedDateTime.of(2026, 10, 31, 8, 0, 0, 0, newYork).toInstant().toEpochMilli()

        val trigger = AlarmSchedule.nextTriggerMillis(alarm, now, newYork)

        assertEquals(ZonedDateTime.of(2026, 11, 1, 7, 30, 0, 0, newYork).toInstant().toEpochMilli(), trigger)
        assertEquals(7, ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(trigger), newYork).hour)
    }

    @Test
    fun dst_gap_alarm_resolves_to_next_valid_local_time() {
        val newYork = ZoneId.of("America/New_York")
        val alarm = alarm(hour = 2, minute = 30, days = setOf(DayOfWeek.SUNDAY))
        val now = ZonedDateTime.of(2026, 3, 7, 8, 0, 0, 0, newYork).toInstant().toEpochMilli()

        val trigger = AlarmSchedule.nextTriggerMillis(alarm, now, newYork)

        val local = ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(trigger), newYork)
        assertEquals(3, local.hour)
        assertEquals(30, local.minute)
        assertEquals(8, local.dayOfMonth)
    }

    @Test
    fun same_alarm_recomputes_in_new_timezone_after_zone_change() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val london = ZoneId.of("Europe/London")
        val alarm = alarm(hour = 7, minute = 30, days = emptySet())
        val now = ZonedDateTime.of(2026, 12, 22, 6, 0, 0, 0, tokyo).toInstant().toEpochMilli()

        val tokyoTrigger = AlarmSchedule.nextTriggerMillis(alarm, now, tokyo)
        val londonTrigger = AlarmSchedule.nextTriggerMillis(alarm, now, london)

        assertEquals(ZonedDateTime.of(2026, 12, 22, 7, 30, 0, 0, tokyo).toInstant().toEpochMilli(), tokyoTrigger)
        assertEquals(ZonedDateTime.of(2026, 12, 22, 7, 30, 0, 0, london).toInstant().toEpochMilli(), londonTrigger)
        assertTrue(tokyoTrigger != londonTrigger)
    }

    @Test
    fun light_wake_triggers_lead_minutes_before_start() {
        val start = millis(2026, 12, 22, 7, 30)
        val alarm = alarm(lightWakeEnabled = true, lightWakeLeadMinutes = 10)

        assertEquals(start - 10 * 60_000L, AlarmSchedule.lightWakeTriggerMillisOrNull(alarm, start))
        assertEquals(
            start - 20 * 60_000L,
            AlarmSchedule.lightWakeTriggerMillisOrNull(alarm.copy(lightWakeLeadMinutes = 20), start),
        )
    }

    @Test
    fun light_wake_trigger_is_null_when_disabled_or_lead_zero() {
        val start = millis(2026, 12, 22, 7, 30)

        assertNull(AlarmSchedule.lightWakeTriggerMillisOrNull(alarm(), start))
        assertNull(AlarmSchedule.lightWakeTriggerMillisOrNull(alarm(lightWakeEnabled = true, lightWakeLeadMinutes = 0), start))
    }
}
