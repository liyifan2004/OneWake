// [INPUT]: 依赖 model 包 Alarm/Mode 与 testutil 夹具
// [OUTPUT]: 提供 Alarm 模式与兜底分钟解析、光唤醒与贪睡参数校验的单元测试
// [POS]: model 包测试。锁定 STRICT_SILENT/FALLBACK/CUSTOM 与 effectiveDeadlineMinutes 的关系。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.model

import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmTest {
    @Test
    fun strict_silent_effective_deadline_is_always_zero() {
        assertEquals(0, alarm(mode = Mode.STRICT_SILENT, deadlineMinutes = 25).effectiveDeadlineMinutes())
    }

    @Test
    fun fallback_effective_deadline_uses_default_ten_minutes() {
        assertEquals(10, alarm(mode = Mode.FALLBACK, deadlineMinutes = 25).effectiveDeadlineMinutes())
    }

    @Test
    fun custom_effective_deadline_uses_own_value() {
        assertEquals(25, alarm(mode = Mode.CUSTOM, deadlineMinutes = 25).effectiveDeadlineMinutes())
        assertEquals(0, alarm(mode = Mode.CUSTOM, deadlineMinutes = 0).effectiveDeadlineMinutes())
    }

    @Test(expected = IllegalArgumentException::class)
    fun hour_out_of_range_is_rejected() {
        alarm(hour = 24)
    }

    @Test(expected = IllegalArgumentException::class)
    fun deadline_minutes_above_thirty_is_rejected() {
        alarm(deadlineMinutes = 31)
    }

    @Test
    fun light_wake_defaults_to_off_with_ten_minute_lead() {
        val default = alarm()
        assertEquals(false, default.lightWakeEnabled)
        assertEquals(10, default.lightWakeLeadMinutes)
        assertEquals(0, default.effectiveLightWakeLeadMinutes())
    }

    @Test
    fun light_wake_effective_lead_follows_switch_and_zero() {
        assertEquals(15, alarm(lightWakeEnabled = true, lightWakeLeadMinutes = 15).effectiveLightWakeLeadMinutes())
        assertEquals(0, alarm(lightWakeEnabled = true, lightWakeLeadMinutes = 0).effectiveLightWakeLeadMinutes())
        assertEquals(0, alarm(lightWakeEnabled = false, lightWakeLeadMinutes = 20).effectiveLightWakeLeadMinutes())
    }

    @Test(expected = IllegalArgumentException::class)
    fun light_wake_lead_outside_options_is_rejected() {
        alarm(lightWakeLeadMinutes = 7)
    }

    @Test
    fun snooze_defaults_to_five_minutes_and_three_rounds() {
        val default = alarm()
        assertEquals(5, default.snoozeMinutes)
        assertEquals(3, default.snoozeMaxCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun snooze_minutes_below_one_is_rejected() {
        alarm(snoozeMinutes = 0)
    }

    @Test(expected = IllegalArgumentException::class)
    fun snooze_minutes_above_twenty_is_rejected() {
        alarm(snoozeMinutes = 21)
    }

    @Test(expected = IllegalArgumentException::class)
    fun snooze_max_count_above_ten_is_rejected() {
        alarm(snoozeMaxCount = 11)
    }

    @Test
    fun custom_ringtone_defaults_to_null_and_round_trips_uri() {
        assertEquals(null, alarm().ringtoneUri)
        assertEquals("content://media/internal/audio/media/1", alarm(ringtoneUri = "content://media/internal/audio/media/1").ringtoneUri)
    }
}
