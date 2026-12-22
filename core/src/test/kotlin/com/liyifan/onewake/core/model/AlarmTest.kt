// [INPUT]: 依赖 model 包 Alarm/Mode 与 testutil 夹具
// [OUTPUT]: 提供 Alarm 模式与兜底分钟解析、参数校验的单元测试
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
}
