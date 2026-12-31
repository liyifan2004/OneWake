// [INPUT]: 依赖 android.app.AlarmManager、android.content.Context、LightWakeControlIntents 与 AlarmScheduler 共用的精确触发登记帮手
// [OUTPUT]: 提供 LightWakeTickScheduler.schedule(alarmId, atMillis) 与 cancel(alarmId)：在整分钟边界登记光唤醒通知刷新广播，精确闹钟权限不可用时退化为 60 秒窗口
// [POS]: platform 包的光唤醒通知分钟刷新调度器。独立于 AlarmScheduler，避免闹钟调度器职责膨胀；LightWakeController 在会话开始、刷新与会话结束时调用。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.AlarmManager
import android.content.Context
import android.os.Build

class LightWakeTickScheduler(
    private val context: Context,
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java),
) {
    fun schedule(alarmId: String, atMillis: Long) {
        val pendingIntent = LightWakeControlIntents.tickPendingIntent(context, alarmId)
        alarmManager.cancel(pendingIntent)
        scheduleAlarmTrigger(alarmManager, pendingIntent, atMillis, canScheduleExactAlarms())
    }

    fun cancel(alarmId: String) {
        alarmManager.cancel(LightWakeControlIntents.tickPendingIntent(context, alarmId))
    }

    private fun canScheduleExactAlarms(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
}
