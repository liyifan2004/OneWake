// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric、ActivityScenario、RingActivity、appContainer()、AlarmIntents 与 core 包 Alarm
// [OUTPUT]: 提供光唤醒页结束事件（LIGHT_WAKE_ENDED，含终止原因）与到达响铃结束原因测试
// [POS]: app 测试的光唤醒事件契约。验证活动页面关闭与 T_start 到达响铃均写 LIGHT_WAKE_ENDED。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.LightWakeEvents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LightWakeActivityEventTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        lightWakeEnabled = true,
        lightWakeLeadMinutes = 10,
    )

    private fun lightIntent(application: Application, alarm: Alarm, startMillis: Long): Intent = Intent(application, RingActivity::class.java).apply {
        action = AlarmIntents.ACTION_OPEN_LIGHT_WAKE
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        putExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, startMillis)
        putExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 10 * 60_000L)
    }

    @Test
    fun closing_light_page_records_ended_event_with_reason() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val container = application.appContainer()
        val alarm = alarm("light-ended-close")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()

        ActivityScenario.launch<RingActivity>(lightIntent(application, alarm, now)).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
        }

        val ended = container.eventLog.readAll()
            .singleOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == alarm.id }
        assertEquals(LightWakeEvents.END_CLOSED, ended?.detail)
    }

    @Test
    fun t_start_ring_state_ends_light_wake_with_arrival_reason() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val container = application.appContainer()
        val alarm = alarm("light-ended-ring")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(alarm.id, now)

        ActivityScenario.launch<RingActivity>(lightIntent(application, alarm, now)).use {
            composeRule.waitForIdle()
            application.sendBroadcast(
                Intent(AlarmIntents.ACTION_RING_STATE_CHANGED).apply {
                    setPackage(application.packageName)
                    putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
                    putExtra(AlarmIntents.EXTRA_CHANNEL, OutputChannel.VIBRATE.name)
                    putExtra(AlarmIntents.EXTRA_RINGING, true)
                },
            )
            composeRule.waitForIdle()
        }

        val events = container.eventLog.readAll().filter { it.alarmId == alarm.id }
        assertTrue(
            "到达响铃应结束光唤醒：$events",
            events.any { it.type == LightWakeEvents.ENDED && it.detail == LightWakeEvents.END_RINGING },
        )
    }
}
