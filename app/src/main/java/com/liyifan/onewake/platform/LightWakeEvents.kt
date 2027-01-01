// [INPUT]: 无外部依赖
// [OUTPUT]: 提供光唤醒事件类型常量（LIGHT_WAKE_STARTED / LIGHT_WAKE_ENDED / LIGHT_WAKE_SKIPPED）、跳过与终止原因常量（手动停止/到达响铃/关闭闹钟/删除闹钟/调整时间/光唤醒已关闭/超时未响铃）及 startedDetail(leadMinutes)
// [POS]: platform 包的光唤醒事件契约。触发入口、RingActivity、LightWakeController 与事件记录文案测试共用这些名称，避免散落魔法字符串。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

object LightWakeEvents {
    const val STARTED = "LIGHT_WAKE_STARTED"
    const val ENDED = "LIGHT_WAKE_ENDED"
    const val SKIPPED = "LIGHT_WAKE_SKIPPED"

    const val SKIP_WINDOW_PASSED = "T_start-L 已过"
    const val SKIP_ALARM_DISABLED = "闹钟未启用"
    const val SKIP_LIGHT_OFF = "光唤醒已关闭"
    const val SKIP_ALREADY_RINGING = "已在响铃"

    const val END_STOPPED = "手动停止"
    const val END_RINGING = "到达响铃"
    const val END_ALARM_DISABLED = "关闭闹钟"
    const val END_ALARM_REMOVED = "删除闹钟"
    const val END_RESCHEDULED = "调整时间"
    const val END_LIGHT_OFF = "光唤醒已关闭"
    const val END_TIMEOUT = "超时未响铃"

    fun startedDetail(leadMinutes: Int): String = "提前 $leadMinutes 分钟"
}
