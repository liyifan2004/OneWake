// [INPUT]: 依赖 java.time.DayOfWeek 与 DayOfWeekSetSerializer
// [OUTPUT]: 提供 Mode、OutputChannel、RouteState、ConfirmMethod、Alarm（含 bluetoothDevicesAreSpeakers、光唤醒、贪睡、断连提醒重复与自定义铃声 URI）以及 Alarm.effectiveDeadlineMinutes()、effectiveLightWakeLeadMinutes()
// [POS]: model 包的核心数据模型。引擎、规则、调度与仓库都围绕 Alarm 与这些枚举工作；本文件不依赖 Android 或时间来源。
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
    val lightWakeEnabled: Boolean = false,
    val lightWakeLeadMinutes: Int = DEFAULT_LIGHT_WAKE_LEAD_MINUTES,
    val snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val snoozeMaxCount: Int = DEFAULT_SNOOZE_MAX_COUNT,
    val disconnectAlertRepeatEnabled: Boolean = false,
    val disconnectAlertRepeatMinutes: Int = DEFAULT_DISCONNECT_ALERT_REPEAT_MINUTES,
    val ringtoneUri: String? = null,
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
        require(lightWakeLeadMinutes in LIGHT_WAKE_LEAD_OPTIONS) {
            "光唤醒提前量必须是 $LIGHT_WAKE_LEAD_OPTIONS 之一：$lightWakeLeadMinutes"
        }
        require(snoozeMinutes in MIN_SNOOZE_MINUTES..MAX_SNOOZE_MINUTES) {
            "贪睡分钟必须在 $MIN_SNOOZE_MINUTES..$MAX_SNOOZE_MINUTES：$snoozeMinutes"
        }
        require(snoozeMaxCount in 0..MAX_SNOOZE_MAX_COUNT) {
            "贪睡上限必须在 0..$MAX_SNOOZE_MAX_COUNT：$snoozeMaxCount"
        }
        require(disconnectAlertRepeatMinutes in MIN_DISCONNECT_ALERT_REPEAT_MINUTES..MAX_DISCONNECT_ALERT_REPEAT_MINUTES) {
            "断连提醒重复分钟必须在 $MIN_DISCONNECT_ALERT_REPEAT_MINUTES..$MAX_DISCONNECT_ALERT_REPEAT_MINUTES：$disconnectAlertRepeatMinutes"
        }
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

    /** 实际生效的光唤醒提前量：开关关闭或提前量为 0 时返回 0（不触发光唤醒）。 */
    fun effectiveLightWakeLeadMinutes(): Int = if (lightWakeEnabled) lightWakeLeadMinutes else 0

    companion object {
        const val MIN_HOUR = 0
        const val MAX_HOUR = 23
        const val MIN_MINUTE = 0
        const val MAX_MINUTE = 59
        const val DEFAULT_DEADLINE_MINUTES = 10
        const val MAX_DEADLINE_MINUTES = 30
        const val DEFAULT_DISCONNECT_ALERT_WINDOW_MINUTES = 30
        const val DEFAULT_DISCONNECT_ALERT_DEBOUNCE_SECONDS = 10
        const val DEFAULT_LIGHT_WAKE_LEAD_MINUTES = 10
        val LIGHT_WAKE_LEAD_OPTIONS: Set<Int> = setOf(0, 5, 10, 15, 20)
        const val MIN_SNOOZE_MINUTES = 1
        const val MAX_SNOOZE_MINUTES = 20
        const val DEFAULT_SNOOZE_MINUTES = 5
        const val DEFAULT_SNOOZE_MAX_COUNT = 3
        const val MAX_SNOOZE_MAX_COUNT = 10
        const val MIN_DISCONNECT_ALERT_REPEAT_MINUTES = 1
        const val MAX_DISCONNECT_ALERT_REPEAT_MINUTES = 15
        const val DEFAULT_DISCONNECT_ALERT_REPEAT_MINUTES = 5
    }
}
