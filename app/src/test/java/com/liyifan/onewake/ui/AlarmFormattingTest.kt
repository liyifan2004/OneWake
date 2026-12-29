// [INPUT]: 依赖 ui 包 AlarmFormatting、EventLogScreen 纯函数、EventLogScreen 事件标签、core 包 Alarm/Mode 与 java.time
// [OUTPUT]: 提供兜底时刻格式化、下一启用闹钟选择（显式 ZoneId）、事件时间、闹钟显示名与事件类型标签（含试跑本地化）的单元测试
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

        assertEquals("earlier", nextEnabledAlarm(alarms, now, ZoneId.of("UTC"))?.id)
    }

    @Test
    fun next_enabled_alarm_uses_explicit_timezone_independent_of_host() {
        val now = ZonedDateTime.of(2026, 12, 22, 6, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()
        val alarms = listOf(alarm("ten", hour = 10, minute = 0), alarm("eighteen", hour = 18, minute = 0))

        // UTC 06:00：距离 10:00 比 18:00 近；东京已是 15:00：10:00 已过要等明天，18:00 今天先响。
        assertEquals("ten", nextEnabledAlarm(alarms, now, ZoneId.of("UTC"))?.id)
        assertEquals("eighteen", nextEnabledAlarm(alarms, now, ZoneId.of("Asia/Tokyo"))?.id)
    }

    @Test
    fun next_enabled_alarm_is_null_when_none_enabled() {
        assertNull(nextEnabledAlarm(listOf(alarm("a", hour = 7, minute = 0, enabled = false)), zoneId = ZoneId.of("UTC")))
    }

    @Test
    fun event_time_and_type_labels_format_readable_text() {
        val millis = ZonedDateTime.of(2026, 12, 22, 8, 10, 5, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()

        assertEquals("12-22 08:10:05", formatEventTime(millis, ZoneId.of("UTC")))
        assertEquals("试跑开始", eventTypeLabel("TRIAL_STARTED"))
        assertEquals("断连提醒", eventTypeLabel("DISCONNECT_ALERT"))
        assertEquals("UNKNOWN_EVENT", eventTypeLabel("UNKNOWN_EVENT"))
    }

    @Test
    fun alarm_display_name_prefers_time_and_label_and_falls_back_to_short_id() {
        val alarms = listOf(
            alarm("a1", hour = 7, minute = 30),
            alarm("blank", hour = 8, minute = 5).copy(label = ""),
        )

        assertEquals("07:30 · a1", alarmDisplayName("a1", alarms))
        assertEquals("08:05", alarmDisplayName("blank", alarms))
        assertEquals("12345678", alarmDisplayName("1234567890abcdef", alarms))
    }

    @Test
    fun trial_and_recovery_event_types_are_localized() {
        val trialTypes = listOf(
            "TRIAL_ARMED",
            "TRIAL_DISARMED",
            "TRIAL_ROUTE_CHANGED",
            "TRIAL_STARTED",
            "TRIAL_ROUTE_OUTPUT_STOPPED",
            "TRIAL_HEADPHONE_RESUMED",
            "TRIAL_DEADLINE_ESCALATED",
            "TRIAL_DEADLINE_IGNORED",
            "TRIAL_DISCONNECT_ALERT",
            "TRIAL_CONFIRMED",
            "TRIAL_FINISHED",
            "TRIAL_STOPPED",
        )
        trialTypes.forEach { type ->
            val label = eventTypeLabel(type)
            assertEquals("试跑事件应本地化：$type", true, label.any { it.code > 127 })
        }
        assertEquals("试跑外放兜底", eventTypeLabel("TRIAL_DEADLINE_ESCALATED"))
        assertEquals("试跑停止", eventTypeLabel("TRIAL_STOPPED"))
        assertEquals("试跑事件", eventTypeLabel("TRIAL_UNKNOWN_FUTURE"))
        assertEquals("恢复试跑前音量", eventTypeLabel("VOLUME_RESTORED"))
        assertEquals("重置闹钟数据", eventTypeLabel("STORAGE_RESET"))
    }

    @Test
    fun event_terminology_and_detail_are_localized() {
        assertEquals("外放兜底", eventTypeLabel("DEADLINE_ESCALATED"))
        assertEquals("音量调到 60%", eventDetailLabel("to=60"))
        assertEquals("第1次 · 新 T_start 05:35", eventDetailLabel("第1次 · 新 T_start 05:35"))
        assertEquals("", eventDetailLabel(""))
    }

    @Test
    fun event_tones_separate_normal_warning_and_trial() {
        assertEquals(EventTone.NORMAL, eventTone("CONFIRMED"))
        assertEquals(EventTone.NORMAL, eventTone("VOLUME_RAISED"))
        assertEquals(EventTone.WARNING, eventTone("DEADLINE_ESCALATED"))
        assertEquals(EventTone.WARNING, eventTone("ROUTE_OUTPUT_STOPPED"))
        assertEquals(EventTone.WARNING, eventTone("STORAGE_ERROR"))
        assertEquals(EventTone.TRIAL, eventTone("TRIAL_STARTED"))
        assertEquals(EventTone.TRIAL, eventTone("TRIAL_DEADLINE_ESCALATED"))
    }
}
