// [INPUT]: 依赖 model 包的 Alarm、Mode、ConfirmMethod 与 java.time.DayOfWeek
// [OUTPUT]: 提供测试用闹钟工厂 alarm(...) 与引擎测试辅助函数
// [POS]: core 测试的共享夹具，不参与生产构建。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.testutil

import com.liyifan.onewake.core.engine.EngineEffect
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import java.time.DayOfWeek

fun alarm(
    id: String = "alarm-1",
    hour: Int = 7,
    minute: Int = 30,
    days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY),
    enabled: Boolean = true,
    label: String = "起床",
    mode: Mode = Mode.FALLBACK,
    deadlineMinutes: Int = Alarm.DEFAULT_DEADLINE_MINUTES,
    autoResumeHeadphone: Boolean = true,
    disconnectAlertEnabled: Boolean = true,
    disconnectAlertWindowMinutes: Int = Alarm.DEFAULT_DISCONNECT_ALERT_WINDOW_MINUTES,
    disconnectAlertDebounceSeconds: Int = Alarm.DEFAULT_DISCONNECT_ALERT_DEBOUNCE_SECONDS,
    autoVolume: Boolean = true,
    bluetoothDevicesAreSpeakers: Boolean = false,
    lightWakeEnabled: Boolean = false,
    lightWakeLeadMinutes: Int = Alarm.DEFAULT_LIGHT_WAKE_LEAD_MINUTES,
    snoozeMinutes: Int = Alarm.DEFAULT_SNOOZE_MINUTES,
    snoozeMaxCount: Int = Alarm.DEFAULT_SNOOZE_MAX_COUNT,
    disconnectAlertRepeatEnabled: Boolean = false,
    disconnectAlertRepeatMinutes: Int = Alarm.DEFAULT_DISCONNECT_ALERT_REPEAT_MINUTES,
    ringtoneUri: String? = null,
): Alarm = Alarm(
    id = id,
    hour = hour,
    minute = minute,
    days = days,
    enabled = enabled,
    label = label,
    mode = mode,
    deadlineMinutes = deadlineMinutes,
    autoResumeHeadphone = autoResumeHeadphone,
    disconnectAlertEnabled = disconnectAlertEnabled,
    disconnectAlertWindowMinutes = disconnectAlertWindowMinutes,
    disconnectAlertDebounceSeconds = disconnectAlertDebounceSeconds,
    autoVolume = autoVolume,
    bluetoothDevicesAreSpeakers = bluetoothDevicesAreSpeakers,
    lightWakeEnabled = lightWakeEnabled,
    lightWakeLeadMinutes = lightWakeLeadMinutes,
    snoozeMinutes = snoozeMinutes,
    snoozeMaxCount = snoozeMaxCount,
    disconnectAlertRepeatEnabled = disconnectAlertRepeatEnabled,
    disconnectAlertRepeatMinutes = disconnectAlertRepeatMinutes,
    ringtoneUri = ringtoneUri,
)

fun List<EngineEffect>.startOutputChannels(): List<com.liyifan.onewake.core.model.OutputChannel> = filterIsInstance<EngineEffect.StartOutput>().map { it.channel }
