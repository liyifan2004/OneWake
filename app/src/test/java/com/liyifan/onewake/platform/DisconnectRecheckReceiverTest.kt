// [INPUT]: 依赖 DisconnectRecheckReceiver、AlarmIntents、appContainer()、core 包 Alarm/Mode、Robolectric 与 java.time
// [OUTPUT]: 提供 R4 按 alarmId 持久化「只震一次」与单条 DISCONNECT_ALERT 事件记录的接收器测试
// [POS]: app 测试的断连复查接收器测试。用 Robolectric 容器验证跨调用去重与事件日志不重复。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class DisconnectRecheckReceiverTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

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

    companion object {
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
    }
}
