// [INPUT]: 依赖 rules 包 SnoozePolicy/SnoozePlan、engine 包 reduce/EngineEvent/EngineEffect/SessionPhase、model 包与 testutil 夹具、schedule 包 AlarmSchedule
// [OUTPUT]: 提供贪睡测试：顺延、deadline 重算、上限、下限、严格静音、兜底取消与断连提醒窗口重算
// [POS]: core 规则测试。锁定 SnoozePolicy 纯计算与引擎在 RINGING 阶段的贪睡终止效果。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.engine.EngineEffect
import com.liyifan.onewake.core.engine.EngineEvent
import com.liyifan.onewake.core.engine.SessionPhase
import com.liyifan.onewake.core.engine.SessionState
import com.liyifan.onewake.core.engine.reduce
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnoozePolicyTest {
    private val now = 1_766_380_800_000L
    private val minute = 60_000L

    @Test
    fun postpone_start_by_snooze_minutes_and_increment_count() {
        val plan = SnoozePolicy.plan(alarm(snoozeMinutes = 7, snoozeMaxCount = 3), now, snoozeCount = 0)

        assertNotNull(plan)
        assertEquals(1, plan?.snoozeCount)
        assertEquals(now + 7 * minute, plan?.nextStartMillis)
    }

    @Test
    fun deadline_is_recomputed_relative_to_new_start() {
        val plan = SnoozePolicy.plan(
            alarm(mode = Mode.FALLBACK, snoozeMinutes = 5),
            now,
            snoozeCount = 0,
        )

        assertEquals(now + 5 * minute + 10 * minute, plan?.nextDeadlineMillis)
    }

    @Test
    fun custom_deadline_uses_own_minutes_after_snooze() {
        val plan = SnoozePolicy.plan(
            alarm(mode = Mode.CUSTOM, deadlineMinutes = 25, snoozeMinutes = 5),
            now,
            snoozeCount = 0,
        )

        assertEquals(now + 30 * minute, plan?.nextDeadlineMillis)
    }

    @Test
    fun upper_limit_blocks_snooze_and_zero_limit_disables_it() {
        assertNull(SnoozePolicy.plan(alarm(snoozeMaxCount = 3), now, snoozeCount = 3))
        assertFalse(SnoozePolicy.canSnooze(alarm(snoozeMaxCount = 3), 3))
        assertNull(SnoozePolicy.plan(alarm(snoozeMaxCount = 0), now, snoozeCount = 0))
        assertFalse(SnoozePolicy.canSnooze(alarm(snoozeMaxCount = 0), 0))
        assertTrue(SnoozePolicy.canSnooze(alarm(snoozeMaxCount = 3), 2))
    }

    @Test
    fun lower_limit_is_one_minute_and_values_are_clamped() {
        val planOne = SnoozePolicy.plan(alarm(snoozeMinutes = 1), now, snoozeCount = 0)
        assertEquals(now + minute, planOne?.nextStartMillis)

        val model = alarm(snoozeMinutes = 20)
        val planClamped = SnoozePolicy.plan(model.copy(snoozeMinutes = 20), now, snoozeCount = 0)
        assertEquals(now + 20 * minute, planClamped?.nextStartMillis)
    }

    @Test
    fun strict_silent_can_snooze_without_deadline() {
        val alarm = alarm(mode = Mode.STRICT_SILENT, snoozeMinutes = 5)
        val plan = SnoozePolicy.plan(alarm, now, snoozeCount = 0)

        assertNotNull(plan)
        assertEquals(now + 5 * minute, plan?.nextStartMillis)
        assertNull(plan?.nextDeadlineMillis)
    }

    @Test
    fun disconnect_window_is_recomputed_from_snoozed_start() {
        val snoozedStart = now + 5 * minute
        val alarm = alarm(disconnectAlertWindowMinutes = 30)

        assertTrue(AlarmSchedule.isWithinDisconnectAlertWindowForStart(alarm, snoozedStart, now + 4 * minute))
        assertFalse(AlarmSchedule.isWithinDisconnectAlertWindowForStart(alarm, snoozedStart, now + 5 * minute + 1))
    }

    @Test
    fun engine_snooze_stops_output_cancels_deadline_and_returns_plan() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.FALLBACK))).first
        state = reduce(state, EngineEvent.Start).first
        assertEquals(SessionPhase.RINGING, state.phase)

        val (next, effects) = reduce(state, EngineEvent.Snooze(now))

        assertEquals(SessionPhase.CONFIRMED, next.phase)
        assertEquals(1, next.snoozeCount)
        assertTrue(effects.contains(EngineEffect.StopOutput))
        assertTrue(effects.contains(EngineEffect.CancelDeadline))
        val plan = effects.filterIsInstance<EngineEffect.ScheduleSnooze>().single().plan
        assertEquals(now + 5 * minute, plan.nextStartMillis)
        assertEquals(now + 15 * minute, plan.nextDeadlineMillis)
    }

    @Test
    fun engine_snooze_ignored_at_upper_limit_and_outside_ringing() {
        val alarm = alarm(snoozeMaxCount = 1)
        var state = reduce(SessionState(), EngineEvent.Arm(alarm, snoozeCount = 1)).first
        state = reduce(state, EngineEvent.Start).first

        val blocked = reduce(state, EngineEvent.Snooze(now))
        assertEquals(state, blocked.first)
        assertTrue(blocked.second.isEmpty())

        val idle = reduce(SessionState(), EngineEvent.Snooze(now))
        assertEquals(SessionState(), idle.first)
        assertTrue(idle.second.isEmpty())
    }

    @Test
    fun engine_snooze_works_in_strict_silent_without_deadline() {
        var state = reduce(SessionState(), EngineEvent.Arm(alarm(mode = Mode.STRICT_SILENT))).first
        state = reduce(state, EngineEvent.Start).first

        val (next, effects) = reduce(state, EngineEvent.Snooze(now))

        assertEquals(SessionPhase.CONFIRMED, next.phase)
        assertTrue(effects.contains(EngineEffect.StopOutput))
        assertTrue(effects.contains(EngineEffect.CancelDeadline))
        val plan = effects.filterIsInstance<EngineEffect.ScheduleSnooze>().single().plan
        assertNull(plan.nextDeadlineMillis)
    }
}
