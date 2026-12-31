// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric、ActivityScenario、RingActivity、appContainer()、AlarmIntents 与 core 包 Alarm
// [OUTPUT]: 提供 RingActivity 的亮屏与锁屏显示标志测试：响铃入口与光唤醒入口均调用 setShowWhenLocked(true) 与 setTurnScreenOn(true)
// [POS]: app 测试的熄屏/锁屏可见性契约。验证全屏页被 full-screen intent 拉起时请求锁屏显示并点亮屏幕。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RingActivityWakeFlagsTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = setOf(DayOfWeek.MONDAY),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        lightWakeEnabled = true,
        lightWakeLeadMinutes = 10,
    )

    private fun assertWakeFlags(activity: RingActivity) {
        val shadow = Shadows.shadowOf(activity)
        assertTrue("必须调用 setShowWhenLocked(true) 以在锁屏上直接显示", shadow.showWhenLocked)
        assertTrue("必须调用 setTurnScreenOn(true) 以在熄屏时点亮屏幕", shadow.turnScreenOn)
    }

    @Test
    fun ringing_entry_sets_show_when_locked_and_turn_screen_on_flags() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val container = application.appContainer()
        val alarm = alarm("wake-flags-ring")
        container.alarmRepository.saveAll(listOf(alarm))
        container.sessionStore.startRingingSession(alarm.id, System.currentTimeMillis())
        val intent = Intent(application, RingActivity::class.java).apply {
            action = AlarmIntents.ACTION_OPEN_RING
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmIntents.EXTRA_CHANNEL, OutputChannel.VIBRATE.name)
        }

        ActivityScenario.launch<RingActivity>(intent).use { scenario ->
            composeRule.waitForIdle()
            scenario.onActivity(::assertWakeFlags)
        }
    }

    @Test
    fun light_wake_entry_sets_show_when_locked_and_turn_screen_on_flags() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val container = application.appContainer()
        val alarm = alarm("wake-flags-light")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        container.lightWake.start(alarm, now, 10 * 60_000L)
        val intent = Intent(application, RingActivity::class.java).apply {
            action = AlarmIntents.ACTION_OPEN_LIGHT_WAKE
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
            putExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, now)
            putExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 10 * 60_000L)
        }

        ActivityScenario.launch<RingActivity>(intent).use { scenario ->
            composeRule.waitForIdle()
            scenario.onActivity(::assertWakeFlags)
        }
    }
}
