// [INPUT]: 依赖 Intent 的开机/时区/时间/应用更新广播动作、appContainer()、AlarmScheduler、RingingSessionRecovery 与 StorageException
// [OUTPUT]: 提供 BootCompletedReceiver：收到 BOOT_COMPLETED、TIMEZONE_CHANGED、TIME_CHANGED 或 MY_PACKAGE_REPLACED 后先丢弃过期响铃会话，再重排所有启用闹钟并写事件
// [POS]: platform 包的系统重排入口。manifest 注册四类系统广播；重排委托 AlarmScheduler 处理 T_start 与 T_deadline，先经 ringingRecovery 避免过期会话占用正在响铃跳过集合。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.storage.StorageException

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in RESCHEDULE_ACTIONS) {
            return
        }
        val container = context.appContainer()
        try {
            container.ringingRecovery.reconcile()
            val alarms = container.alarmRepository.loadAll()
            container.scheduler.scheduleAll(alarms)
            container.eventLog.record("BOOT_RESCHEDULED", detail = "${actionShortName(action)} enabled=${alarms.count { it.enabled }}")
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", detail = error.message.orEmpty())
        }
    }

    private fun actionShortName(action: String): String = action.substringAfterLast('.')

    companion object {
        val RESCHEDULE_ACTIONS: Set<String> = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )
    }
}
