// [INPUT]: 依赖 BootCompletedReceiver、appContainer()、core 包 Alarm、Robolectric ShadowAlarmManager 与 java.time
// [OUTPUT]: 提供 BOOT_COMPLETED、TIMEZONE_CHANGED、TIME_CHANGED、MY_PACKAGE_REPLACED 触发重排与非白名单动作忽略的测试
// [POS]: app 测试的系统重排接收器测试。验证评审 7 的四类广播都会重新登记启用的闹钟。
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BootCompletedReceiverTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val shadowAlarmManager = Shadows.shadowOf(application.getSystemService(AlarmManager::class.java))

    private fun saveEnabledAlarm() {
        container.alarmRepository.saveAll(
            listOf(
                Alarm(
                    id = "boot-a1",
                    hour = 7,
                    minute = 30,
                    days = DayOfWeek.entries.toSet(),
                    enabled = true,
                    label = "起床",
                    mode = Mode.FALLBACK,
                ),
            ),
        )
    }

    @Test
    fun reschedules_enabled_alarms_for_every_registered_system_broadcast() {
        saveEnabledAlarm()
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
        )

        actions.forEach { action ->
            BootCompletedReceiver().onReceive(application, Intent(action))
            assertTrue("未重排 start：$action", shadowAlarmManager.scheduledAlarms.isNotEmpty())
        }
        val recordedDetails = container.eventLog.readAll().filter { it.type == "BOOT_RESCHEDULED" }.map { it.detail }
        assertEquals(actions.size, recordedDetails.size)
        assertTrue(recordedDetails.any { it.contains("TIMEZONE_CHANGED") })
        assertTrue(recordedDetails.any { it.contains("TIME_SET") })
        assertTrue(recordedDetails.any { it.contains("MY_PACKAGE_REPLACED") })
    }

    @Test
    fun ignores_unregistered_actions() {
        saveEnabledAlarm()

        BootCompletedReceiver().onReceive(application, Intent("com.liyifan.onewake.action.NOT_A_SYSTEM_BROADCAST"))

        assertTrue(shadowAlarmManager.scheduledAlarms.isEmpty())
        assertTrue(container.eventLog.readAll().isEmpty())
    }
}
