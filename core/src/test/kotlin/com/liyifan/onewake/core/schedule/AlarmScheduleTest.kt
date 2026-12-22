// [INPUT]: 依赖 schedule 包 AlarmSchedule、model 包与 testutil 夹具、java.time
// [OUTPUT]: 提供下一次触发、T_deadline 计算与断连提醒窗口的单元测试
// [POS]: schedule 包测试。使用 UTC 固定时区验证纯时间计算不依赖系统时钟。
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
}
