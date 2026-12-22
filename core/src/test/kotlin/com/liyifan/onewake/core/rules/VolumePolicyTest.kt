// [INPUT]: 依赖 rules 包 VolumePolicy 与 testutil 夹具
// [OUTPUT]: 提供 R5 安全音量规则的具名单元测试
// [POS]: rules 包规则测试。验证低于 60% 且开启自动调高时提升到 60%，其余情况不调整。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumePolicyTest {
    @Test
    fun r5_volume_raised_to_safe_threshold_when_below_and_enabled() {
        val result = VolumePolicy.evaluate(alarm(autoVolume = true), currentAlarmVolumePercent = 40)

        assertEquals(60, result.targetVolumePercent)
        assertTrue(result.autoRaised)
    }

    @Test
    fun r5_volume_not_changed_when_already_safe() {
        val result = VolumePolicy.evaluate(alarm(autoVolume = true), currentAlarmVolumePercent = 80)

        assertNull(result.targetVolumePercent)
        assertFalse(result.autoRaised)
    }

    @Test
    fun r5_volume_not_changed_when_auto_volume_disabled() {
        val result = VolumePolicy.evaluate(alarm(autoVolume = false), currentAlarmVolumePercent = 10)

        assertNull(result.targetVolumePercent)
        assertFalse(result.autoRaised)
    }

    @Test
    fun r5_volume_at_threshold_is_not_raised() {
        val result = VolumePolicy.evaluate(alarm(autoVolume = true), currentAlarmVolumePercent = 60)

        assertNull(result.targetVolumePercent)
        assertFalse(result.autoRaised)
    }
}
