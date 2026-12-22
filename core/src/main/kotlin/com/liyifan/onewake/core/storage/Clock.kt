// [INPUT]: 无外部依赖，仅使用 JVM 标准库
// [OUTPUT]: 提供 Clock 时钟接口与 SystemClock 默认实现
// [POS]: storage 包的时间抽象。事件记录通过 Clock 取时间戳，测试注入固定时钟；引擎本身不依赖 Clock。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

fun interface Clock {
    fun nowMillis(): Long
}

object SystemClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
