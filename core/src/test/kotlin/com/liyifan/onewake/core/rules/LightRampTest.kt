// [INPUT]: 依赖 rules 包 LightRamp 与 JUnit
// [OUTPUT]: 提供光唤醒亮度曲线测试：起点 0、3 秒 8%、缓入单调、边界 1、超界截断、L=0 与短总时长，剩余分钟向上取整、窗口亮度渐升与宽限期超时终点映射测试
// [POS]: core 规则测试。锁定 LightRamp.progress 分段曲线、端点行为与 ringTimeoutAtMillis/isRingTimedOut 宽限终点。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightRampTest {
    private val tenMinutesMillis = 10 * 60_000L

    @Test
    fun zero_or_negative_elapsed_is_zero() {
        assertEquals(0f, LightRamp.progress(0L, tenMinutesMillis), DELTA)
        assertEquals(0f, LightRamp.progress(-500L, tenMinutesMillis), DELTA)
    }

    @Test
    fun first_three_seconds_reaches_eight_percent() {
        assertEquals(0.04f, LightRamp.progress(1_500L, tenMinutesMillis), DELTA)
        assertEquals(0.08f, LightRamp.progress(3_000L, tenMinutesMillis), DELTA)
    }

    @Test
    fun curve_is_monotonic_from_black_to_warm_white() {
        var previous = 0f
        val steps = 60
        for (step in 1..steps) {
            val elapsed = tenMinutesMillis * step / steps
            val current = LightRamp.progress(elapsed, tenMinutesMillis)
            assertTrue("进度必须单调不减：step=$step", current >= previous)
            assertTrue("进度必须在 0..1：step=$step value=$current", current in 0f..1f)
            previous = current
        }
    }

    @Test
    fun end_boundary_is_full_brightness() {
        assertEquals(1f, LightRamp.progress(tenMinutesMillis, tenMinutesMillis), DELTA)
        assertTrue(LightRamp.progress(tenMinutesMillis - 1_000L, tenMinutesMillis) < 1f)
    }

    @Test
    fun elapsed_beyond_total_is_clamped_to_full() {
        assertEquals(1f, LightRamp.progress(tenMinutesMillis + 60_000L, tenMinutesMillis), DELTA)
        assertEquals(1f, LightRamp.progress(Long.MAX_VALUE, tenMinutesMillis), DELTA)
    }

    @Test
    fun zero_or_negative_total_is_immediately_full() {
        assertEquals(1f, LightRamp.progress(0L, 0L), DELTA)
        assertEquals(1f, LightRamp.progress(-100L, 0L), DELTA)
        assertEquals(1f, LightRamp.progress(500L, -1L), DELTA)
    }

    @Test
    fun total_shorter_than_first_phase_ramps_linearly() {
        assertEquals(0.5f, LightRamp.progress(1_000L, 2_000L), DELTA)
        assertEquals(1f, LightRamp.progress(2_000L, 2_000L), DELTA)
    }

    @Test
    fun remaining_minutes_rounds_up_and_keeps_at_least_one() {
        assertEquals(10, LightRamp.remainingMinutes(10 * 60_000L))
        assertEquals(10, LightRamp.remainingMinutes(9 * 60_000L + 1L))
        assertEquals(1, LightRamp.remainingMinutes(1L))
        assertEquals(1, LightRamp.remainingMinutes(0L))
        assertEquals(1, LightRamp.remainingMinutes(-5_000L))
    }

    @Test
    fun window_brightness_rises_from_current_value_to_full() {
        val base = 0.3f
        assertEquals(base, LightRamp.windowBrightness(base, 0f), DELTA)
        assertEquals(1f, LightRamp.windowBrightness(base, 1f), DELTA)
        var previous = LightRamp.windowBrightness(base, 0f)
        for (step in 1..20) {
            val current = LightRamp.windowBrightness(base, step / 20f)
            assertTrue("窗口亮度必须随时间上升：step=$step", current > previous)
            previous = current
        }
        assertEquals(0f, LightRamp.windowBrightness(-1f, 0f), DELTA)
        assertEquals(1f, LightRamp.windowBrightness(5f, 0f), DELTA)
        assertEquals(1f, LightRamp.windowBrightness(base, 2f), DELTA)
    }

    @Test
    fun ring_timeout_is_total_plus_grace_and_inclusive_at_boundary() {
        val start = 1_000_000L
        val total = tenMinutesMillis
        val timeoutAt = LightRamp.ringTimeoutAtMillis(start, total)
        assertEquals(start + total + LightRamp.RING_GRACE_MILLIS, timeoutAt)
        assertFalse(LightRamp.isRingTimedOut(timeoutAt - 1L, start, total))
        assertTrue(LightRamp.isRingTimedOut(timeoutAt, start, total))
        assertTrue(LightRamp.isRingTimedOut(timeoutAt + 1L, start, total))
        assertEquals(start + LightRamp.RING_GRACE_MILLIS, LightRamp.ringTimeoutAtMillis(start, -1L))
    }

    private companion object {
        const val DELTA = 1e-4f
    }
}
