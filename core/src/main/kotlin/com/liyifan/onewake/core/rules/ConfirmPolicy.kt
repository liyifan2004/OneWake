// [INPUT]: 依赖 model 包的 ConfirmMethod
// [OUTPUT]: 提供 ConfirmPolicy.isValid(method, holdMillis) 与默认长按门槛常量
// [POS]: rules 包的 R6 确认门槛规则。引擎与平台层共用该纯函数判断一次确认是否达到门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.rules

import com.liyifan.onewake.core.model.ConfirmMethod

object ConfirmPolicy {
    const val REQUIRED_HOLD_MILLIS = 1000L
    val MVP_METHOD: ConfirmMethod = ConfirmMethod.LONG_PRESS_1S

    fun isValid(method: ConfirmMethod, holdMillis: Long): Boolean = method == MVP_METHOD && holdMillis >= REQUIRED_HOLD_MILLIS
}
