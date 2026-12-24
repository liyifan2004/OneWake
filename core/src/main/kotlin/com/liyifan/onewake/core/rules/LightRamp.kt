// [INPUT]: 无外部依赖（纯 Kotlin）
// [OUTPUT]: 提供 LightRamp.progress(elapsedMillis, totalMillis)：光唤醒亮度进度 0..1
// [POS]: rules 包的纯曲线规则。RingActivity 用它驱动背景渐变与窗口亮度；平台层只负责把结果映射成颜色和亮度。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

object LightRamp {
    const val FIRST_PHASE_MILLIS = 3_000L
    const val FIRST_PHASE_LEVEL = 0.08f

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

    private fun phaseTwoProgress(elapsedMillis: Long, totalMillis: Long): Float {
        val phaseTwoElapsed = elapsedMillis - FIRST_PHASE_MILLIS
        val phaseTwoTotal = totalMillis - FIRST_PHASE_MILLIS
        val fraction = phaseTwoElapsed.toFloat() / phaseTwoTotal.toFloat()
        return FIRST_PHASE_LEVEL + (1f - FIRST_PHASE_LEVEL) * fraction * fraction
    }
}
