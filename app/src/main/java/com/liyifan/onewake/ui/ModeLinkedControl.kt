// [INPUT]: 依赖 core 包 Mode
// [OUTPUT]: 提供 ModeLinkedControl（DEADLINE_MINUTES / AUTO_VOLUME / AUTO_RESUME）、isControlEnabled(control, mode) 与 showsStrictSilentNote(mode) 判定函数
// [POS]: ui 包的模式联动判定。严格静音时兜底分钟与自动音量置灰、重连耳机自动切回保持可用；AlarmEditScreen 用它接线高级设置的安全区控件置灰，严格静音说明只在唤醒方式模式卡内显示一处。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.Mode

enum class ModeLinkedControl { DEADLINE_MINUTES, AUTO_VOLUME, AUTO_RESUME }

fun isControlEnabled(control: ModeLinkedControl, mode: Mode): Boolean = when (mode) {
    Mode.STRICT_SILENT -> control == ModeLinkedControl.AUTO_RESUME
    Mode.FALLBACK, Mode.CUSTOM -> true
}

fun showsStrictSilentNote(mode: Mode): Boolean = mode == Mode.STRICT_SILENT
