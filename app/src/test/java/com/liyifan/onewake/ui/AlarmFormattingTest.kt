// [INPUT]: 依赖 ui 包 AlarmFormatting、EventLogScreen 纯函数、EventLogScreen 事件标签、core 包 Alarm/Mode 与 java.time
// [OUTPUT]: 提供兜底时刻格式化、下一启用闹钟选择、事件时间与事件类型标签的单元测试
// [POS]: app 测试的纯格式化测试。不依赖 Robolectric 或 Android 资源。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmFormattingTest {
    private fun alarm(id: String, hour: Int, minute: Int, enabled: Boolean = true, mode: Mode = Mode.CUSTOM): Alarm = Alarm(
        id = id,
        hour = hour,
        minute = minute,
        days = emptySet(),
        enabled = enabled,
        label = id,
        mode = mode,
        deadlineMinutes = 10,
    )

    @Test
    fun deadline_time_wraps_across_midnight() {
        val alarm = alarm("late", hour = 23, minute = 55)

        assertEquals("0:05", formatDeadlineTime(alarm))
    }

    @Test
    fun fallback_mode_uses_ten_minutes_for_deadline_time() {
        val alarm = alarm("fallback", hour = 8, minute = 0, mode = Mode.FALLBACK)

        assertEquals("8:10", formatDeadlineTime(alarm))
    }

    @Test
    fun strict_silent_deadline_time_is_start_time() {
        val alarm = alarm("strict", hour = 6, minute = 30, mode = Mode.STRICT_SILENT)

        assertEquals("6:30", formatDeadlineTime(alarm))
    }

    @Test
    fun next_enabled_alarm_skips_disabled_and_picks_earliest() {
        val now = ZonedDateTime.of(2026, 12, 22, 6, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val alarms = listOf(
            alarm("disabled", hour = 6, minute = 10, enabled = false),
            alarm("later", hour = 9, minute = 0),
            alarm("earlier", hour = 7, minute = 0),
        )

        assertEquals("earlier", nextEnabledAlarm(alarms, now)?.id)
    }

    @Test
    fun next_enabled_alarm_is_null_when_none_enabled() {
        assertNull(nextEnabledAlarm(listOf(alarm("a", hour = 7, minute = 0, enabled = false))))
    }

    @Test
    fun event_time_and_type_labels_format_readable_text() {
        val millis = ZonedDateTime.of(2026, 12, 22, 8, 10, 5, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()

        assertEquals("12-22 08:10:05", formatEventTime(millis, ZoneId.of("UTC")))
        assertEquals("试跑开始", eventTypeLabel("TRIAL_STARTED"))
        assertEquals("断连提醒", eventTypeLabel("DISCONNECT_ALERT"))
        assertEquals("UNKNOWN_EVENT", eventTypeLabel("UNKNOWN_EVENT"))
    }
}
