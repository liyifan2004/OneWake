// [INPUT]: 依赖 Intent.ACTION_BOOT_COMPLETED、appContainer()、AlarmScheduler 与 StorageException
// [OUTPUT]: 提供 BootCompletedReceiver：开机后重排所有启用闹钟并写事件
// [POS]: platform 包的开机恢复入口。manifest 注册 BOOT_COMPLETED；重排委托 AlarmScheduler 处理 T_start 与 T_deadline。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.storage.StorageException

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }
        val container = context.appContainer()
        try {
            val alarms = container.alarmRepository.loadAll()
            container.scheduler.scheduleAll(alarms)
            container.eventLog.record("BOOT_RESCHEDULED", detail = "enabled=${alarms.count { it.enabled }}")
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", detail = error.message.orEmpty())
        }
    }
}
