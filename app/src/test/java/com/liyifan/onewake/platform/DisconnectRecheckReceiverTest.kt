// [INPUT]: 依赖 DisconnectRecheckReceiver、DisconnectAlertReceiver、AlarmIntents、appContainer()、core 包 Alarm/Mode、Robolectric ShadowAlarmManager/AudioDeviceInfoBuilder 与 java.time
// [OUTPUT]: 提供 R4 按 alarmId 持久化「只震一次」、单条 DISCONNECT_ALERT 事件记录，以及断连提醒间隔重复（到点重提醒、T_start 停止、耳机重连取消）测试
// [POS]: app 测试的断连复查接收器测试。用 Robolectric 容器验证跨调用去重、重复排期与事件日志。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.AlarmManager
import android.app.Application
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.AudioDeviceInfoBuilder
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DisconnectRecheckReceiverTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val shadowAlarmManager = Shadows.shadowOf(application.getSystemService(AlarmManager::class.java))
    private val audioManager: AudioManager = application.getSystemService(AudioManager::class.java)

    private fun alarmInMinutes(id: String, minutes: Int = 5, windowMinutes: Int = 30): Alarm {
        val local = ZonedDateTime.ofInstant(Instant.ofEpochMilli(System.currentTimeMillis()), ZoneId.systemDefault()).plusMinutes(minutes.toLong())
        return Alarm(
            id = id,
            hour = local.hour,
            minute = local.minute,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            disconnectAlertEnabled = true,
            disconnectAlertWindowMinutes = windowMinutes,
        )
    }

    private fun alarmInFiveMinutes(id: String): Alarm = alarmInMinutes(id, minutes = 5)

    @Suppress("DEPRECATION")
    private fun scheduledRecheckAt(alarmId: String): Long? = shadowAlarmManager.scheduledAlarms
        .firstOrNull { scheduledAlarm ->
            val intent = Shadows.shadowOf(scheduledAlarm.operation).savedIntent
            intent.action == AlarmIntents.ACTION_DISCONNECT_RECHECK && intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == alarmId
        }
        ?.triggerAtMs

    private fun recheckIntent(alarmId: String): Intent = Intent(application, DisconnectRecheckReceiver::class.java).apply {
        action = AlarmIntents.ACTION_DISCONNECT_RECHECK
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
    }

    private fun alertEventCount(alarmId: String): Int = container.eventLog.readAll().count { it.type == "DISCONNECT_ALERT" && it.alarmId == alarmId }

    @Test
    fun r4_repeated_disconnect_recheck_alerts_only_once_per_window() {
        val alarm = alarmInFiveMinutes("disc-a1")
        container.alarmRepository.saveAll(listOf(alarm))
        val receiver = DisconnectRecheckReceiver()

        receiver.onReceive(application, recheckIntent(alarm.id))
        receiver.onReceive(application, recheckIntent(alarm.id))

        assertEquals(1, alertEventCount(alarm.id))
        assertNotNull(container.sessionStore.lastDisconnectAlertAt(alarm.id))
    }

    @Test
    fun r4_previous_window_alert_does_not_suppress_new_window() {
        val alarm = alarmInFiveMinutes("disc-a2")
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.recordDisconnectAlert(alarm.id, System.currentTimeMillis() - DAY_MILLIS)

        DisconnectRecheckReceiver().onReceive(application, recheckIntent(alarm.id))

        assertEquals(1, alertEventCount(alarm.id))
    }

    @Test
    fun repeat_enabled_realerts_after_interval_and_reschedules() {
        val alarm = alarmInMinutes("disc-repeat", minutes = 20).copy(
            disconnectAlertRepeatEnabled = true,
            disconnectAlertRepeatMinutes = 5,
        )
        container.alarmRepository.saveAll(listOf(alarm))
        val receiver = DisconnectRecheckReceiver()

        receiver.onReceive(application, recheckIntent(alarm.id))

        assertEquals(1, alertEventCount(alarm.id))
        val firstAlertAt = container.sessionStore.lastDisconnectAlertAt(alarm.id) ?: error("missing alert marker")
        assertEquals(firstAlertAt + 5 * 60_000L, scheduledRecheckAt(alarm.id))

        receiver.onReceive(application, recheckIntent(alarm.id))
        assertEquals(1, alertEventCount(alarm.id))
        assertEquals(firstAlertAt + 5 * 60_000L, scheduledRecheckAt(alarm.id))

        val periodDue = System.currentTimeMillis() - 5 * 60_000L
        container.sessionStore.recordDisconnectAlert(alarm.id, periodDue)
        receiver.onReceive(application, recheckIntent(alarm.id))

        assertEquals(2, alertEventCount(alarm.id))
        val secondAlertAt = container.sessionStore.lastDisconnectAlertAt(alarm.id) ?: error("missing alert marker")
        assertEquals(secondAlertAt + 5 * 60_000L, scheduledRecheckAt(alarm.id))
    }

    @Test
    fun repeat_stops_at_t_start_when_next_interval_is_beyond_start() {
        val alarm = alarmInMinutes("disc-repeat-stop", minutes = 3).copy(
            disconnectAlertRepeatEnabled = true,
            disconnectAlertRepeatMinutes = 5,
        )
        container.alarmRepository.saveAll(listOf(alarm))

        DisconnectRecheckReceiver().onReceive(application, recheckIntent(alarm.id))

        assertEquals(1, alertEventCount(alarm.id))
        assertNull(scheduledRecheckAt(alarm.id))
    }

    @Test
    fun repeat_stops_when_headphone_reconnects() {
        val alarm = alarmInMinutes("disc-repeat-reconnect", minutes = 20).copy(
            disconnectAlertRepeatEnabled = true,
            disconnectAlertRepeatMinutes = 5,
        )
        container.alarmRepository.saveAll(listOf(alarm))
        DisconnectRecheckReceiver().onReceive(application, recheckIntent(alarm.id))
        assertNotNull(scheduledRecheckAt(alarm.id))

        val headphone = AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES).build()
        Shadows.shadowOf(audioManager).setOutputDevices(listOf(headphone))
        DisconnectAlertReceiver().onReceive(application, Intent(Intent.ACTION_HEADSET_PLUG))

        assertNull(scheduledRecheckAt(alarm.id))
        DisconnectRecheckReceiver().onReceive(application, recheckIntent(alarm.id))
        assertEquals(1, alertEventCount(alarm.id))
    }

    companion object {
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}
