// [INPUT]: 无外部依赖（纯 Kotlin）
// [OUTPUT]: 提供 LightRamp.progress(elapsedMillis, totalMillis)（光唤醒亮度进度 0..1）、remainingMinutes(remainingMillis)（向上取整至少 1 分钟）、windowBrightness(currentBrightness, progress)（从当前窗口亮度渐升到 1.0）、ringTimeoutAtMillis 与 isRingTimedOut（光唤醒到点宽限期终点）
// [POS]: rules 包的纯曲线与时限规则。RingActivity 用它驱动背景渐变、窗口亮度与超时退出；LightWakeController 与 AlarmTriggerReceiver 用它排定与判定超时兜底；平台层只负责把结果映射成颜色和亮度。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

object LightRamp {
    const val FIRST_PHASE_MILLIS = 3_000L
    const val FIRST_PHASE_LEVEL = 0.08f
    const val RING_GRACE_MILLIS = 60_000L
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MAX_WINDOW_BRIGHTNESS = 1f

    /**
     * 计算光唤醒进度：前 3 秒线性升到 8%，之后按二次缓入到 totalMillis 时 100%。
     * totalMillis <= 0 表示没有渐变（L=0），直接 100%；elapsed 超出范围按端点截断。
     */
    fun progress(elapsedMillis: Long, totalMillis: Long): Float = when {
        totalMillis <= 0L -> 1f
        elapsedMillis <= 0L -> 0f
        elapsedMillis >= totalMillis -> 1f
        totalMillis <= FIRST_PHASE_MILLIS -> elapsedMillis.toFloat() / totalMillis.toFloat()
        elapsedMillis <= FIRST_PHASE_MILLIS -> FIRST_PHASE_LEVEL * elapsedMillis.toFloat() / FIRST_PHASE_MILLIS.toFloat()
        else -> phaseTwoProgress(elapsedMillis, totalMillis)
    }

    /** 剩余分钟展示：向上取整且至少 1 分钟。 */
    fun remainingMinutes(remainingMillis: Long): Int = ((remainingMillis.coerceAtLeast(0L) + MILLIS_PER_MINUTE - 1L) / MILLIS_PER_MINUTE).coerceAtLeast(1L).toInt()

    /** 窗口亮度目标：从当前亮度线性渐升到 1.0，入参截断到 0..1。 */
    fun windowBrightness(currentBrightness: Float, progress: Float): Float {
        val base = currentBrightness.coerceIn(0f, 1f)
        val level = progress.coerceIn(0f, 1f)
        return base + (MAX_WINDOW_BRIGHTNESS - base) * level
    }

    /** 光唤醒宽限终点：T_start（lightStart + total）之后宽限 60 秒；仍未进入 RINGING 即超时退出。 */
    fun ringTimeoutAtMillis(
        lightStartMillis: Long,
        lightTotalMillis: Long,
        graceMillis: Long = RING_GRACE_MILLIS,
    ): Long = lightStartMillis + lightTotalMillis.coerceAtLeast(0L) + graceMillis

    fun isRingTimedOut(
        nowMillis: Long,
        lightStartMillis: Long,
        lightTotalMillis: Long,
        graceMillis: Long = RING_GRACE_MILLIS,
    ): Boolean = nowMillis >= ringTimeoutAtMillis(lightStartMillis, lightTotalMillis, graceMillis)

    private fun phaseTwoProgress(elapsedMillis: Long, totalMillis: Long): Float {
        val phaseTwoElapsed = elapsedMillis - FIRST_PHASE_MILLIS
        val phaseTwoTotal = totalMillis - FIRST_PHASE_MILLIS
        val fraction = phaseTwoElapsed.toFloat() / phaseTwoTotal.toFloat()
        return FIRST_PHASE_LEVEL + (1f - FIRST_PHASE_LEVEL) * fraction * fraction
    }
}
