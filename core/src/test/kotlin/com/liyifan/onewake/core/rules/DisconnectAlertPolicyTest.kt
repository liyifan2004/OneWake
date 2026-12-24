// [INPUT]: 依赖 rules 包 DisconnectAlertPolicy、core 测试夹具与 java.time
// [OUTPUT]: 提供 R4 同一提醒窗口只提醒一次的判定测试与间隔重复（N 分钟到点重置、默认 5、1–15）测试
// [POS]: rules 包断连去重规则测试。使用 UTC 固定时区验证窗口边界与跨天复位。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DisconnectAlertPolicyTest {
    private val zone = ZoneId.of("UTC")

    private fun millis(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long = ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    private fun nowAlarm() = alarm(hour = 7, minute = 30, days = emptySet(), disconnectAlertWindowMinutes = 30)

    @Test
    fun r4_alert_already_sent_in_same_window_is_suppressed() {
        val alarm = nowAlarm()
        val alertedAt = millis(2026, 12, 22, 7, 5)
        val now = millis(2026, 12, 22, 7, 10)

        assertTrue(DisconnectAlertPolicy.isSuppressed(alertedAt, alarm, now, zone))
    }

    @Test
    fun r4_no_previous_alert_is_never_suppressed() {
        val alarm = nowAlarm()
        val now = millis(2026, 12, 22, 7, 10)

        assertFalse(DisconnectAlertPolicy.isSuppressed(null, alarm, now, zone))
    }

    @Test
    fun r4_alert_outside_current_window_is_not_suppressed() {
        val alarm = nowAlarm()
        val now = millis(2026, 12, 22, 7, 10)
        val yesterday = millis(2026, 12, 21, 7, 5)

        assertFalse(DisconnectAlertPolicy.isSuppressed(yesterday, alarm, now, zone))
    }

    @Test
    fun r4_alert_before_window_opened_is_not_suppressed() {
        val alarm = nowAlarm()
        val now = millis(2026, 12, 22, 7, 10)
        val tooEarly = millis(2026, 12, 22, 6, 59)

        assertFalse(DisconnectAlertPolicy.isSuppressed(tooEarly, alarm, now, zone))
    }

    @Test
    fun r4_alert_at_window_start_is_suppressed_and_before_start_is_not() {
        val alarm = nowAlarm()
        val windowStart = millis(2026, 12, 22, 7, 0)
        val now = millis(2026, 12, 22, 7, 10)

        assertTrue(DisconnectAlertPolicy.isSuppressed(windowStart, alarm, now, zone))
        assertFalse(DisconnectAlertPolicy.isSuppressed(windowStart - 1, alarm, now, zone))
    }

    @Test
    fun repeat_disabled_suppresses_whole_window() {
        val alarm = nowAlarm()
        val alertedAt = millis(2026, 12, 22, 7, 5)
        val now = millis(2026, 12, 22, 7, 25)

        assertTrue(DisconnectAlertPolicy.isSuppressed(alertedAt, alarm, now, zone))
        assertTrue(DisconnectAlertPolicy.nextAllowedAlertMillis(alertedAt, alarm) == null)
    }

    @Test
    fun repeat_enabled_allows_again_when_interval_elapsed() {
        val alarm = nowAlarm().copy(
            disconnectAlertRepeatEnabled = true,
            disconnectAlertRepeatMinutes = 5,
        )
        val alertedAt = millis(2026, 12, 22, 7, 5)

        assertTrue(DisconnectAlertPolicy.isSuppressed(alertedAt, alarm, alertedAt + 4 * 60_000L + 59_000L, zone))
        assertFalse(DisconnectAlertPolicy.isSuppressed(alertedAt, alarm, alertedAt + 5 * 60_000L, zone))
        assertFalse(DisconnectAlertPolicy.isSuppressed(alertedAt, alarm, alertedAt + 6 * 60_000L, zone))
        assertTrue(DisconnectAlertPolicy.nextAllowedAlertMillis(alertedAt, alarm) == alertedAt + 5 * 60_000L)
    }

    @Test
    fun repeat_defaults_to_five_minutes_and_validates_one_to_fifteen() {
        val default = alarm()
        assertFalse(default.disconnectAlertRepeatEnabled)
        org.junit.Assert.assertEquals(5, default.disconnectAlertRepeatMinutes)

        var rejectedLow = false
        try {
            alarm(disconnectAlertRepeatMinutes = 0)
        } catch (_: IllegalArgumentException) {
            rejectedLow = true
        }
        var rejectedHigh = false
        try {
            alarm(disconnectAlertRepeatMinutes = 16)
        } catch (_: IllegalArgumentException) {
            rejectedHigh = true
        }
        assertTrue(rejectedLow)
        assertTrue(rejectedHigh)
    }
}
