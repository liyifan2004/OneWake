// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric（ShadowAlarmManager/ShadowNotificationManager/ShadowLooper）、ActivityScenario、RingActivity、AlarmTriggerReceiver、appContainer()、core 包 Alarm/Mode/LightRamp 与 LightWakeEvents
// [OUTPUT]: 提供 M25 F-10 光唤醒超时测试：超时兜底广播排定在 T_start + 宽限期、宽限期内保留会话并显示即将响铃、超时后自动结束写 END_TIMEOUT 并取消通知、闹钟停用/删除立即退出、光唤醒页宽限期满自动退出
// [POS]: app 测试的 M25 光唤醒确定性终点契约。覆盖 10-设计改版规格 §19.3：Activity 页面超时、监听闹钟变化与 onResume 重新校验、服务侧兜底广播。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.os.PowerManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.rules.LightRamp
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmTriggerReceiver
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.platform.NotificationHelper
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
class M25LightWakeTimeoutTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val keyguardManager: KeyguardManager = application.getSystemService(KeyguardManager::class.java)
    private val powerManager: PowerManager = application.getSystemService(PowerManager::class.java)
    private val shadowNotificationManager: ShadowNotificationManager =
        Shadows.shadowOf(application.getSystemService(NotificationManager::class.java))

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

    private fun alarm(id: String, minutesAhead: Long = 3, leadMinutes: Int = 5): Alarm {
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

    private fun tickIntent(alarmId: String): Intent = Intent(application, AlarmTriggerReceiver::class.java).apply {
        action = AlarmIntents.ACTION_LIGHT_WAKE_TICK
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarmId)
    }

    private fun lightNotification(): Notification? = shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)

    private fun lightActivityIntent(alarm: Alarm, startMillis: Long, totalMillis: Long): Intent = AlarmIntents.lightWakeActivityIntent(application, alarm.id, startMillis, totalMillis)

    @Test
    fun controller_schedules_timeout_tick_at_light_total_plus_grace() {
        val current = alarm("m25-tick-schedule")
        container.alarmRepository.saveAll(listOf(current))
        val total = 5 * 60_000L
        val start = System.currentTimeMillis() - total + 30_000L
        container.lightWake.start(current, start, total)
        val expectedTimeoutAt = LightRamp.ringTimeoutAtMillis(start, total)

        val scheduled = Shadows.shadowOf(application.getSystemService(AlarmManager::class.java))
            .scheduledAlarms
            .map { Shadows.shadowOf(it.operation).savedIntent to it.triggerAtMs }
            .filter { (intent, _) ->
                intent.action == AlarmIntents.ACTION_LIGHT_WAKE_TICK &&
                    intent.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == current.id
            }

        assertNotNull("光唤醒必须排定宽限期终点兜底广播", scheduled.lastOrNull())
        assertEquals(expectedTimeoutAt, scheduled.last().second)
    }

    @Test
    fun tick_inside_grace_keeps_session_and_shows_imminent_notification() {
        val current = alarm("m25-tick-grace")
        container.alarmRepository.saveAll(listOf(current))
        val total = 5 * 60_000L
        val start = System.currentTimeMillis() - total - 10_000L
        container.lightWake.start(current, start, total)
        container.eventLog.clear()

        AlarmTriggerReceiver().onReceive(application, tickIntent(current.id))

        assertEquals(current.id, container.lightWake.activeSession()?.alarmId)
        assertEquals("光唤醒中 · 即将响铃", lightNotification()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertTrue(container.eventLog.readAll().none { it.type == LightWakeEvents.ENDED })
    }

    @Test
    fun tick_after_grace_stops_light_wake_with_timeout_event_and_cancels_notification() {
        val current = alarm("m25-tick-timeout")
        container.alarmRepository.saveAll(listOf(current))
        val total = 5 * 60_000L
        val start = System.currentTimeMillis() - total - LightRamp.RING_GRACE_MILLIS - 1_000L
        container.lightWake.start(current, start, total)

        AlarmTriggerReceiver().onReceive(application, tickIntent(current.id))

        assertNull(container.lightWake.activeSession())
        assertNull(lightNotification())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertNotNull(ended)
        assertEquals(LightWakeEvents.END_TIMEOUT, ended?.detail)
    }

    @Test
    fun tick_stops_light_wake_when_alarm_was_disabled() {
        val current = alarm("m25-tick-disabled")
        container.alarmRepository.saveAll(listOf(current))
        container.lightWake.start(current, System.currentTimeMillis() - 60_000L, 5 * 60_000L)
        container.alarmRepository.upsert(current.copy(enabled = false))

        AlarmTriggerReceiver().onReceive(application, tickIntent(current.id))

        assertNull(container.lightWake.activeSession())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertEquals(LightWakeEvents.END_ALARM_DISABLED, ended?.detail)
    }

    @Test
    fun reconcile_only_times_out_after_grace_not_at_t_start() {
        val current = alarm("m25-reconcile")
        container.alarmRepository.saveAll(listOf(current))
        val total = 5 * 60_000L
        val start = 1_000_000L

        container.lightWake.start(current, start, total)
        container.lightWake.reconcile(listOf(current), start + total + LightRamp.RING_GRACE_MILLIS - 1L)
        assertNotNull("T_start 后宽限期内不得提前结束", container.lightWake.activeSession())

        container.lightWake.reconcile(listOf(current), start + total + LightRamp.RING_GRACE_MILLIS)
        assertNull(container.lightWake.activeSession())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertEquals(LightWakeEvents.END_TIMEOUT, ended?.detail)
    }

    @Test
    fun ring_activity_times_out_after_grace_without_ringing_and_writes_event() {
        val current = alarm("m25-activity-timeout")
        container.alarmRepository.saveAll(listOf(current))
        val total = 5 * 60_000L
        val start = System.currentTimeMillis() - total - LightRamp.RING_GRACE_MILLIS + 1_500L
        container.lightWake.start(current, start, total)

        ActivityScenario.launch<RingActivity>(lightActivityIntent(current, start, total)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("即将响铃").assertIsDisplayed()

            Thread.sleep(1_800L)
            composeRule.mainClock.advanceTimeBy(200L)
            composeRule.waitForIdle()

            scenario.onActivity { activity -> assertTrue("宽限期满未响铃应自动退出", activity.isFinishing) }
        }

        assertNull(container.lightWake.activeSession())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertEquals(LightWakeEvents.END_TIMEOUT, ended?.detail)
    }

    @Test
    fun ring_activity_on_resume_exits_after_grace_timeout() {
        val current = alarm("m25-activity-resume-timeout")
        container.alarmRepository.saveAll(listOf(current))
        val total = 5 * 60_000L
        val start = System.currentTimeMillis() - total - LightRamp.RING_GRACE_MILLIS + 1_500L
        container.lightWake.start(current, start, total)

        ActivityScenario.launch<RingActivity>(lightActivityIntent(current, start, total)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("即将响铃").assertIsDisplayed()

            Thread.sleep(1_800L)
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            composeRule.waitForIdle()

            scenario.onActivity { activity -> assertTrue("onResume 校验超时必须退出", activity.isFinishing) }
        }

        assertNull(container.lightWake.activeSession())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertEquals(LightWakeEvents.END_TIMEOUT, ended?.detail)
    }

    @Test
    fun ring_activity_exits_immediately_when_alarm_disabled_broadcast_arrives() {
        val current = alarm("m25-activity-disabled")
        container.alarmRepository.saveAll(listOf(current))
        val start = System.currentTimeMillis() - 60_000L
        container.lightWake.start(current, start, 5 * 60_000L)

        ActivityScenario.launch<RingActivity>(lightActivityIntent(current, start, 5 * 60_000L)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()

            container.alarmRepository.upsert(current.copy(enabled = false))
            application.sendBroadcast(
                Intent(AlarmIntents.ACTION_ALARMS_CHANGED).setPackage(application.packageName),
            )
            composeRule.waitForIdle()

            scenario.onActivity { activity -> assertTrue("闹钟停用后光唤醒页必须立即退出", activity.isFinishing) }
        }

        assertNull(container.lightWake.activeSession())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertEquals(LightWakeEvents.END_ALARM_DISABLED, ended?.detail)
    }

    @Test
    fun ring_activity_on_resume_exits_when_alarm_was_deleted() {
        val current = alarm("m25-activity-deleted")
        container.alarmRepository.saveAll(listOf(current))
        val start = System.currentTimeMillis() - 60_000L
        container.lightWake.start(current, start, 5 * 60_000L)

        ActivityScenario.launch<RingActivity>(lightActivityIntent(current, start, 5 * 60_000L)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()

            container.alarmRepository.delete(current.id)
            scenario.moveToState(Lifecycle.State.STARTED)
            scenario.moveToState(Lifecycle.State.RESUMED)
            composeRule.waitForIdle()

            scenario.onActivity { activity -> assertTrue("onResume 重新校验发现闹钟已删除必须退出", activity.isFinishing) }
        }

        assertNull(container.lightWake.activeSession())
        val ended = container.eventLog.readAll().lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == current.id }
        assertEquals(LightWakeEvents.END_ALARM_REMOVED, ended?.detail)
    }
}
