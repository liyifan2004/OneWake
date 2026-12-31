// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric、ActivityScenario、MainActivity、RingActivity、AlarmTriggerReceiver、AlarmScheduler、appContainer()、core 包 Alarm/Mode/LightRamp/AlarmSchedule、LightWakeEvents、LightWakeBrightness、ui 包 textLayoutResult 与 Android Settings/PowerManager/KeyguardManager
// [OUTPUT]: 提供 M23 光唤醒测试：离开光唤醒页后进入设置/编辑连续 5 次导航不被跳回且不登记过去的光唤醒触发；关闭闹钟立即停止、调整时间按新时间重算、通知停止动作写结束事件；熄屏与锁屏均走 full-screen intent 并可拉起带唤醒标志的 RingActivity；窗口亮度从当前值随时间上升
// [POS]: app 测试的 M23 光唤醒回归契约。覆盖 10-设计改版规格 §17 的导航不劫持、后台继续、停止与重算、锁屏熄屏可用与亮度渐升。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Intent
import android.os.PowerManager
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.core.schedule.AlarmSchedule
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmTriggerReceiver
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.platform.NotificationHelper
import com.liyifan.onewake.platform.readCurrentScreenBrightness
import com.liyifan.onewake.platform.windowBrightnessFor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager
import java.time.Instant
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class LightWakeM23Test {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val keyguardManager: KeyguardManager = application.getSystemService(KeyguardManager::class.java)
    private val powerManager: PowerManager = application.getSystemService(PowerManager::class.java)
    private val shadowNotificationManager: ShadowNotificationManager =
        Shadows.shadowOf(application.getSystemService(android.app.NotificationManager::class.java))

    @Before
    fun setUp() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
    }

    @After
    fun tearDown() {
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
    }

    private fun alarmStartingInMinutes(id: String, minutesAhead: Long, leadMinutes: Int = 5): Alarm {
        val target = Instant.ofEpochMilli(System.currentTimeMillis() + minutesAhead * 60_000L)
            .atZone(ZoneId.systemDefault())
        return Alarm(
            id = id,
            hour = target.hour,
            minute = target.minute,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            lightWakeEnabled = true,
            lightWakeLeadMinutes = leadMinutes,
        )
    }

    private fun alarmClock(alarm: Alarm): String = "%02d:%02d".format(alarm.hour, alarm.minute)

    private fun lightWakeIntent(alarm: Alarm, startMillis: Long, totalMillis: Long): Intent = AlarmIntents.lightWakeActivityIntent(application, alarm.id, startMillis, totalMillis)

    private fun assertNoRingActivityStarted(activity: MainActivity? = null) {
        val fromApplication = Shadows.shadowOf(application).nextStartedActivity
        if (fromApplication != null) {
            assertTrue(
                "导航时不得拉起 RingActivity：${fromApplication.component}",
                fromApplication.component?.className != RingActivity::class.java.name,
            )
        }
        if (activity != null) {
            val fromActivity = Shadows.shadowOf(activity).nextStartedActivity
            if (fromActivity != null) {
                assertTrue(
                    "导航时不得拉起 RingActivity：${fromActivity.component}",
                    fromActivity.component?.className != RingActivity::class.java.name,
                )
            }
        }
    }

    private fun assertNoPastLightAlarmScheduled(alarmId: String) {
        val alarmManager = application.getSystemService(AlarmManager::class.java)
        val now = System.currentTimeMillis()
        Shadows.shadowOf(alarmManager).scheduledAlarms.forEach { scheduled ->
            val intent = Shadows.shadowOf(scheduled.operation).savedIntent
            if (intent.action == AlarmIntents.ACTION_OPEN_LIGHT_WAKE &&
                intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == alarmId
            ) {
                assertTrue(
                    "不得登记已过去的光唤醒触发：${scheduled.triggerAtMs} <= $now",
                    scheduled.triggerAtMs > now,
                )
            }
        }
    }

    @Test
    fun leaving_light_page_then_navigating_five_times_never_relaunches_or_hijacks() {
        val alarm = alarmStartingInMinutes("m23-nav", minutesAhead = 3, leadMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val startMillis = now - 60_000L
        val totalMillis = 5 * 60_000L
        container.lightWake.start(alarm, startMillis, totalMillis)
        Shadows.shadowOf(application).clearNextStartedActivities()

        val ringScenario = ActivityScenario.launch<RingActivity>(lightWakeIntent(alarm, startMillis, totalMillis))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
        ringScenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        ringScenario.close()

        assertNotNull("离开光唤醒页后会话必须继续", container.lightWake.activeSession())
        assertTrue(container.eventLog.readAll().none { it.type == LightWakeEvents.ENDED && it.alarmId == alarm.id })

        val homeScenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒中", substring = true).assertIsDisplayed()
        assertNoPastLightAlarmScheduled(alarm.id)
        assertNoRingActivityStarted()

        // 第 1 次：进入设置页
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()
        assertNoPastLightAlarmScheduled(alarm.id)
        assertNoRingActivityStarted()

        // 第 2 次：返回首页并进入编辑页
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(alarmClock(alarm))[1].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("编辑闹钟").assertIsDisplayed()
        assertNoPastLightAlarmScheduled(alarm.id)
        assertNoRingActivityStarted()

        // 第 3 次：返回首页再进入设置
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()
        assertNoRingActivityStarted()

        // 第 4 次：设置 → 权限引导
        composeRule.onNodeWithText("权限引导").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("去设置")[0].assertIsDisplayed()
        assertNoRingActivityStarted()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()

        // 第 5 次：设置 → 事件记录（能看到光唤醒开始事件）
        composeRule.onNodeWithText("事件记录").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒开始").assertIsDisplayed()
        assertNoRingActivityStarted()

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒中", substring = true).assertIsDisplayed()
        assertNoRingActivityStarted()

        homeScenario.onActivity { assertNoRingActivityStarted(it) }
        homeScenario.close()
    }

    @Test
    fun home_status_card_opens_light_page_and_stops_light_wake() {
        val alarm = alarmStartingInMinutes("m23-home-actions", minutesAhead = 3, leadMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        container.lightWake.start(alarm, now - 60_000L, 5 * 60_000L)
        Shadows.shadowOf(application).clearNextStartedActivities()

        val homeScenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒中", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("回到光唤醒").performClick()
        composeRule.waitForIdle()
        val opened = Shadows.shadowOf(application).nextStartedActivity
        assertNotNull("状态卡必须能回到光唤醒页", opened)
        assertEquals(RingActivity::class.java.name, opened?.component?.className)
        assertEquals(AlarmIntents.ACTION_OPEN_LIGHT_WAKE, opened?.action)

        composeRule.onNodeWithText("停止光唤醒").performClick()
        composeRule.waitForIdle()
        assertNull(container.lightWake.activeSession())
        composeRule.onAllNodesWithText("光唤醒中", substring = true)[0].assertDoesNotExist()
        homeScenario.close()
    }

    @Test
    fun disabling_alarm_stops_light_wake_immediately_with_ended_event() {
        val alarm = alarmStartingInMinutes("m23-disable", minutesAhead = 3, leadMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        container.lightWake.start(alarm, System.currentTimeMillis() - 60_000L, 5 * 60_000L)
        assertNotNull(shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID))

        container.lightWake.onAlarmSaved(alarm.copy(enabled = false))

        assertNull("关闭闹钟时光唤醒必须立即停止", container.lightWake.activeSession())
        assertNull(shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID))
        val ended = container.eventLog.readAll()
            .lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == alarm.id }
        assertEquals(LightWakeEvents.END_ALARM_DISABLED, ended?.detail)
    }

    @Test
    fun adjusting_alarm_time_recalculates_light_wake_session_from_new_start() {
        val alarm = alarmStartingInMinutes("m23-reschedule", minutesAhead = 3, leadMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        val oldStart = System.currentTimeMillis() - 90_000L
        container.lightWake.start(alarm, oldStart, 5 * 60_000L)

        val newAlarm = alarmStartingInMinutes("m23-reschedule", minutesAhead = 4, leadMinutes = 5)
        val now = System.currentTimeMillis()
        val expectedStart = AlarmSchedule.nextTriggerMillis(newAlarm, now) - 5 * 60_000L
        container.lightWake.onAlarmSaved(newAlarm, now)

        val active = container.lightWake.activeSession()
        assertNotNull("新时间仍在窗口内时按新时间重算会话", active)
        assertEquals(expectedStart, active?.lightStartMillis)
        assertEquals(5 * 60_000L, active?.lightTotalMillis)
        val events = container.eventLog.readAll().filter { it.alarmId == newAlarm.id }
        assertTrue(events.any { it.type == LightWakeEvents.ENDED && it.detail == LightWakeEvents.END_RESCHEDULED })
        assertEquals(2, events.count { it.type == LightWakeEvents.STARTED })
    }

    @Test
    fun notification_stop_action_stops_light_wake_and_records_ended() {
        val alarm = alarmStartingInMinutes("m23-stop-action", minutesAhead = 3, leadMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        container.lightWake.start(alarm, System.currentTimeMillis() - 60_000L, 5 * 60_000L)
        assertNotNull(container.lightWake.activeSession())

        val stopIntent = Intent(application, AlarmTriggerReceiver::class.java).apply {
            action = AlarmIntents.ACTION_STOP_LIGHT_WAKE
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        }
        AlarmTriggerReceiver().onReceive(application, stopIntent)

        assertNull(container.lightWake.activeSession())
        assertNull(shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID))
        val ended = container.eventLog.readAll()
            .lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == alarm.id }
        assertEquals(LightWakeEvents.END_STOPPED, ended?.detail)
    }

    @Test
    fun screen_off_and_locked_light_wake_use_fullscreen_branch_and_wake_flags() {
        val scenarios = listOf(
            "screen-off" to {
                Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
                Shadows.shadowOf(powerManager).setIsInteractive(false)
            },
            "locked" to {
                Shadows.shadowOf(powerManager).setIsInteractive(true)
                Shadows.shadowOf(keyguardManager).setKeyguardLocked(true)
            },
        )
        scenarios.forEach { (kind, arrange) ->
            arrange()
            val alarm = alarmStartingInMinutes("m23-fsi-$kind", minutesAhead = 3, leadMinutes = 5)
            container.alarmRepository.saveAll(listOf(alarm))
            Shadows.shadowOf(application).clearNextStartedActivities()
            val now = System.currentTimeMillis()
            val trigger = Intent(application, AlarmTriggerReceiver::class.java).apply {
                action = AlarmIntents.ACTION_OPEN_LIGHT_WAKE
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
                putExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, now)
                putExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, 5 * 60_000L)
            }

            AlarmTriggerReceiver().onReceive(application, trigger)

            assertNull("$kind 不得直接 startActivity，必须走 full-screen intent", Shadows.shadowOf(application).nextStartedActivity)
            val notification = shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)
            assertNotNull(notification)
            assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
            val fullScreenIntent = notification?.fullScreenIntent
            assertNotNull("$kind 必须携带 full-screen intent", fullScreenIntent)
            val saved = Shadows.shadowOf(fullScreenIntent).savedIntent
            assertEquals(AlarmIntents.ACTION_OPEN_LIGHT_WAKE, saved.action)
            assertEquals(RingActivity::class.java.name, saved.component?.className)

            ActivityScenario.launch<RingActivity>(saved).use { scenario ->
                composeRule.waitForIdle()
                composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
                scenario.onActivity { activity ->
                    val shadow = Shadows.shadowOf(activity)
                    assertTrue("$kind 必须 setShowWhenLocked(true)", shadow.showWhenLocked)
                    assertTrue("$kind 必须 setTurnScreenOn(true)", shadow.turnScreenOn)
                }
            }
            container.lightWake.stop(alarm.id, LightWakeEvents.END_STOPPED)
            application.getSystemService(NotificationManager::class.java).cancel(NotificationHelper.RINGING_NOTIFICATION_ID)
        }
    }

    @Test
    fun window_brightness_rises_from_current_value_over_progress() {
        val base = readCurrentScreenBrightness(application)
        val early = windowBrightnessFor(base, LightRamp.progress(30_000L, 300_000L))
        val mid = windowBrightnessFor(base, LightRamp.progress(150_000L, 300_000L))
        val late = windowBrightnessFor(base, LightRamp.progress(270_000L, 300_000L))
        assertTrue("窗口亮度必须随时间上升：$early < $mid < $late", early < mid && mid < late)
        assertTrue("早期亮度不得低于当前亮度", early >= base)
        assertEquals(1f, windowBrightnessFor(base, 1f), 0.0001f)

        val alarm = alarmStartingInMinutes("m23-brightness", minutesAhead = 3, leadMinutes = 5)
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val start = now - 150_000L
        container.lightWake.start(alarm, start, 300_000L)
        val expected = windowBrightnessFor(base, LightRamp.progress(150_000L, 300_000L))

        ActivityScenario.launch<RingActivity>(lightWakeIntent(alarm, start, 300_000L)).use { scenario ->
            composeRule.waitForIdle()
            scenario.onActivity { activity ->
                val screenBrightness = activity.window.attributes.screenBrightness
                assertTrue(
                    "光唤醒页必须写入有效窗口亮度：$screenBrightness",
                    screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE,
                )
                assertTrue("窗口亮度必须高于起始值：$screenBrightness vs $base", screenBrightness > base)
                assertEquals(expected, screenBrightness, 0.05f)
                assertTrue("窗口亮度不得超过 1.0", screenBrightness <= 1f)
            }
        }
    }
}
