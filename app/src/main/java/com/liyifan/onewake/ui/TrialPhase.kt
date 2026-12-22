// [INPUT]: 无外部依赖
// [OUTPUT]: 提供 TrialPhase 枚举（COUNTDOWN、SIMULATING、FINISHED）
// [POS]: ui 包的试跑阶段模型。TrialSession 驱动阶段变化，TrialScreen 按阶段展示。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

enum class TrialPhase { COUNTDOWN, SIMULATING, FINISHED }
