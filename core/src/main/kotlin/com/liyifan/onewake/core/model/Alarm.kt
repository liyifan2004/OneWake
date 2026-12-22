// [INPUT]: 依赖 java.time.DayOfWeek 与 DayOfWeekSetSerializer
// [OUTPUT]: 提供 Mode、OutputChannel、RouteState、ConfirmMethod、Alarm（含 bluetoothDevicesAreSpeakers）以及 Alarm.effectiveDeadlineMinutes()
// [POS]: model 包的核心数据模型。引擎、规则与仓库都围绕 Alarm 与这些枚举工作；本文件不依赖 Android 或时间来源。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.model

import kotlinx.serialization.Serializable
import java.time.DayOfWeek

enum class Mode { STRICT_SILENT, FALLBACK, CUSTOM }

enum class OutputChannel { NONE, VIBRATE, HEADPHONE, SPEAKER }

enum class RouteState { HEADPHONE, SPEAKER }

enum class ConfirmMethod { LONG_PRESS_1S, UNLOCK_SWIPE, SHAKE }

@Serializable
data class Alarm(
    val id: String,
    val hour: Int,
    val minute: Int,
    @Serializable(with = DayOfWeekSetSerializer::class)
    val days: Set<DayOfWeek>,
    val enabled: Boolean,
    val label: String,
    val mode: Mode,
    val deadlineMinutes: Int = DEFAULT_DEADLINE_MINUTES,
    val autoResumeHeadphone: Boolean = true,
    val disconnectAlertEnabled: Boolean = true,
    val disconnectAlertWindowMinutes: Int = DEFAULT_DISCONNECT_ALERT_WINDOW_MINUTES,
    val disconnectAlertDebounceSeconds: Int = DEFAULT_DISCONNECT_ALERT_DEBOUNCE_SECONDS,
    val autoVolume: Boolean = true,
    val bluetoothDevicesAreSpeakers: Boolean = false,
) {
    init {
        require(id.isNotBlank()) { "闹钟 id 不能为空" }
        require(hour in MIN_HOUR..MAX_HOUR) { "小时必须在 $MIN_HOUR..$MAX_HOUR：$hour" }
        require(minute in MIN_MINUTE..MAX_MINUTE) { "分钟必须在 $MIN_MINUTE..$MAX_MINUTE：$minute" }
        require(deadlineMinutes in 0..MAX_DEADLINE_MINUTES) {
            "兜底分钟必须在 0..$MAX_DEADLINE_MINUTES：$deadlineMinutes"
        }
        require(disconnectAlertWindowMinutes >= 0) { "断连提醒窗口不能为负：$disconnectAlertWindowMinutes" }
        require(disconnectAlertDebounceSeconds >= 0) { "断连提醒防抖不能为负：$disconnectAlertDebounceSeconds" }
    }

    /**
     * 按模式解析实际生效的兜底分钟数：严格静音恒为 0（永不扬声器），
     * 兜底唤醒恒用默认 10 分钟，自定义模式展开 deadlineMinutes。
     */
    fun effectiveDeadlineMinutes(): Int = when (mode) {
        Mode.STRICT_SILENT -> 0
        Mode.FALLBACK -> DEFAULT_DEADLINE_MINUTES
        Mode.CUSTOM -> deadlineMinutes.coerceIn(0, MAX_DEADLINE_MINUTES)
    }

    companion object {
        const val MIN_HOUR = 0
        const val MAX_HOUR = 23
        const val MIN_MINUTE = 0
        const val MAX_MINUTE = 59
        const val DEFAULT_DEADLINE_MINUTES = 10
        const val MAX_DEADLINE_MINUTES = 30
        const val DEFAULT_DISCONNECT_ALERT_WINDOW_MINUTES = 30
        const val DEFAULT_DISCONNECT_ALERT_DEBOUNCE_SECONDS = 10
    }
}
