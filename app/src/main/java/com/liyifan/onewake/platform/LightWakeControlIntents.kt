// [INPUT]: 依赖 android.app.PendingIntent、android.content.Context/Intent、android.net.Uri、AlarmIntents 动作常量与 AlarmTriggerReceiver
// [OUTPUT]: 提供 LightWakeControlIntents.stopPendingIntent(context, alarmId) 与 tickPendingIntent(context, alarmId)：通知「停止光唤醒」动作广播与光唤醒分钟刷新广播的 PendingIntent 工厂
// [POS]: platform 包的光唤醒控制广播 Intent 工厂。与 AlarmIntents 分离，保持闹钟主 Intent 契约精简；Receiver 通过显式组件与 data URI 区分动作。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

object LightWakeControlIntents {
    private const val SCHEME = "onewake"
    private const val HOST = "alarm"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun stopPendingIntent(context: Context, alarmId: String): PendingIntent = broadcast(context, AlarmIntents.REQUEST_CODE_LIGHT_STOP, AlarmIntents.ACTION_STOP_LIGHT_WAKE, alarmId, "light-stop")

    fun tickPendingIntent(context: Context, alarmId: String): PendingIntent = broadcast(context, AlarmIntents.REQUEST_CODE_LIGHT_TICK, AlarmIntents.ACTION_LIGHT_WAKE_TICK, alarmId, "light-tick")

    private fun broadcast(context: Context, requestCode: Int, action: String, alarmId: String, kind: String): PendingIntent {
        val intent = Intent(context, AlarmTriggerReceiver::class.java).apply {
            this.action = action
            data = Uri.Builder().scheme(SCHEME).authority(HOST).appendPath(alarmId).appendPath(kind).build()
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
        }
        return PendingIntent.getBroadcast(context, requestCode, intent, FLAGS)
    }
}
