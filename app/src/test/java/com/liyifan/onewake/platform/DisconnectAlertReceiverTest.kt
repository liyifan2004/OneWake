// [INPUT]: 依赖 DisconnectAlertReceiver、AlarmIntents、appContainer()、core 包 Alarm/Mode、Robolectric ShadowAlarmManager 与 java.time
// [OUTPUT]: 提供评审 25 的测试：仅处理 HEADSET_PLUG 与 A2DP 连接状态广播，其他 action 不排期复查也不写事件
// [POS]: app 测试的断连提醒入口测试。验证 action 白名单过滤与蓝牙作音箱开关的路由判定。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DisconnectAlertReceiverTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val shadowAlarmManager = Shadows.shadowOf(application.getSystemService(AlarmManager::class.java))

    private fun alarmInFiveMinutes(id: String): Alarm {
        val local = ZonedDateTime.ofInstant(Instant.ofEpochMilli(System.currentTimeMillis()), ZoneId.systemDefault()).plusMinutes(5)
        return Alarm(
            id = id,
            hour = local.hour,
            minute = local.minute,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            disconnectAlertEnabled = true,
        )
    }

    @Suppress("DEPRECATION")
    private fun recheckScheduledFor(alarmId: String): Boolean = shadowAlarmManager.scheduledAlarms.any { scheduledAlarm ->
        val intent = Shadows.shadowOf(scheduledAlarm.operation).savedIntent
        intent.action == AlarmIntents.ACTION_DISCONNECT_RECHECK && intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == alarmId
    }

    @Test
    fun ignores_unregistered_actions() {
        val alarm = alarmInFiveMinutes("disc-filter-a1")
        container.alarmRepository.saveAll(listOf(alarm))

        DisconnectAlertReceiver().onReceive(application, Intent("com.example.UNRELATED_BROADCAST"))

        assertFalse(recheckScheduledFor(alarm.id))
        assertTrue(container.eventLog.readAll().isEmpty())
        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
    }

    @Test
    fun headset_plug_and_a2dp_actions_schedule_recheck() {
        val headsetAlarm = alarmInFiveMinutes("disc-filter-headset")
        container.alarmRepository.saveAll(listOf(headsetAlarm))
        DisconnectAlertReceiver().onReceive(application, Intent(Intent.ACTION_HEADSET_PLUG))
        assertTrue(recheckScheduledFor(headsetAlarm.id))
        assertTrue(container.eventLog.readAll().any { it.type == "DISCONNECT_DETECTED" && it.alarmId == headsetAlarm.id })

        val bluetoothAlarm = alarmInFiveMinutes("disc-filter-a2dp")
        container.alarmRepository.saveAll(listOf(bluetoothAlarm))
        DisconnectAlertReceiver().onReceive(application, Intent(android.bluetooth.BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED))
        assertTrue(recheckScheduledFor(bluetoothAlarm.id))
    }
}
