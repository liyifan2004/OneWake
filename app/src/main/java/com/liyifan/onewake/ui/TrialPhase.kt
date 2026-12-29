// [INPUT]: 依赖 core 包 RouteState 与 OutputChannel
// [OUTPUT]: 提供 TrialPhase 枚举（COUNTDOWN、SIMULATING、FINISHED）、试跑倒计时总秒数常量 TRIAL_COUNTDOWN_SECONDS 与试跑预测通道纯函数 trialPredictedChannel
// [POS]: ui 包的试跑阶段模型。TrialSession 驱动阶段变化，TrialScreen 按阶段展示并读取倒计时总秒数；预测通道与严格静音试跑起声规则一致。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.model.RouteState

enum class TrialPhase { COUNTDOWN, SIMULATING, FINISHED }

const val TRIAL_COUNTDOWN_SECONDS = 10

internal fun trialPredictedChannel(route: RouteState): OutputChannel = if (route == RouteState.HEADPHONE) OutputChannel.HEADPHONE else OutputChannel.VIBRATE
