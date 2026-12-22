// [INPUT]: 依赖 AlarmIntents、appContainer()、AlarmRingingService 与 StorageException
// [OUTPUT]: 提供 AlarmTriggerReceiver：收到 T_start / T_deadline 广播后启动响铃前台服务
// [POS]: platform 包的闹钟触发入口。由 AlarmScheduler 的显式 PendingIntent 触发，exported=false。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.storage.StorageException

class AlarmTriggerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) ?: return
        val container = context.appContainer()
        val alarm = try {
            container.alarmRepository.loadAll().firstOrNull { it.id == alarmId }
        } catch (error: StorageException) {
            container.eventLog.record("STORAGE_ERROR", alarmId, error.message.orEmpty())
            return
        }
        if (alarm == null || !alarm.enabled) {
            return
        }
        val serviceAction = when (intent.action) {
            AlarmIntents.ACTION_ALARM_START -> AlarmIntents.ACTION_SERVICE_START
            AlarmIntents.ACTION_ALARM_DEADLINE -> AlarmIntents.ACTION_SERVICE_DEADLINE
            else -> return
        }
        val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
            action = serviceAction
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }
}
