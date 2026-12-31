// [INPUT]: 依赖 AlarmTriggerReceiver、AlarmIntents、NotificationHelper、MainActivity、RingActivity、appContainer()、core 包 Alarm、Robolectric ShadowNotificationManager/ShadowKeyguardManager
// [OUTPUT]: 提供光唤醒四态（前台点亮 / 前台熄屏 / 后台点亮 / 后台熄屏 / 锁屏）的拉起与通知分支测试、系统拦截直拉时的兜底测试、同闹钟同开始时刻重复广播不重复拉起测试，以及提前量事件、时段已过跳过事件与光唤醒关闭跳过事件测试
// [POS]: app 测试的 M21 光唤醒触发契约。验证前台点亮直接 startActivity 且通知静默，后台点亮 best-effort 直拉并保留 full-screen intent 兜底，熄屏/锁屏走 full-screen intent，跳过必须写 LIGHT_WAKE_SKIPPED。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.MainActivity
import com.liyifan.onewake.RingActivity
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LightWakeTriggerTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val notificationManager: NotificationManager = application.getSystemService(NotificationManager::class.java)
    private val shadowNotificationManager: ShadowNotificationManager = Shadows.shadowOf(notificationManager)
    private val keyguardManager: KeyguardManager = application.getSystemService(KeyguardManager::class.java)
    private val powerManager: PowerManager = application.getSystemService(PowerManager::class.java)
    private var foregroundController: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
    }

    @After
    fun tearDown() {
        foregroundController?.pause()?.stop()?.destroy()
        foregroundController = null
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
    }

    private fun setScreenInteractive(interactive: Boolean) {
        Shadows.shadowOf(powerManager).setIsInteractive(interactive)
    }

    private fun alarm(
        id: String,
        enabled: Boolean = true,
        lightWakeEnabled: Boolean = true,
        lightWakeLeadMinutes: Int = 10,
    ): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = setOf(DayOfWeek.MONDAY),
        enabled = enabled,
        label = "起床",
        mode = Mode.FALLBACK,
        lightWakeEnabled = lightWakeEnabled,
        lightWakeLeadMinutes = lightWakeLeadMinutes,
    )

    private fun triggerIntent(
        alarm: Alarm,
        lightStartMillis: Long,
        lightTotalMillis: Long = 10 * 60_000L,
    ): Intent = Intent(application, AlarmTriggerReceiver::class.java).apply {
        action = AlarmIntents.ACTION_OPEN_LIGHT_WAKE
        data = Uri.parse("onewake://alarm/${alarm.id}/light")
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        putExtra(AlarmIntents.EXTRA_LIGHT_START_MILLIS, lightStartMillis)
        putExtra(AlarmIntents.EXTRA_LIGHT_TOTAL_MILLIS, lightTotalMillis)
    }

    private fun lightNotification(): Notification? = shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)

    private fun enterForeground() {
        foregroundController = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    @Test
    fun foreground_starts_light_activity_directly_and_logs_started_with_lead() {
        val alarm = alarm("light-fg")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        enterForeground()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        val started = Shadows.shadowOf(application).nextStartedActivity
        assertNotNull("前台应直接拉起光唤醒页", started)
        assertEquals(RingActivity::class.java.name, started?.component?.className)
        assertEquals(AlarmIntents.ACTION_OPEN_LIGHT_WAKE, started?.action)
        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, notification?.channelId)
        assertTrue(notification!!.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNull(notification.fullScreenIntent)
        assertEquals(1, notification.actions?.size ?: 0)
        assertEquals("停止光唤醒", notification.actions?.first()?.title?.toString())
        assertEquals("光唤醒中 · 还有 10 分钟响铃", notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertEquals(alarm.id, container.lightWake.activeSession()?.alarmId)
        val startedEvent = container.eventLog.readAll().singleOrNull { it.type == LightWakeEvents.STARTED }
        assertNotNull(startedEvent)
        assertEquals(alarm.id, startedEvent?.alarmId)
        assertEquals(LightWakeEvents.startedDetail(10), startedEvent?.detail)
    }

    @Test
    fun background_screen_on_attempts_direct_start_and_keeps_fullscreen_fallback() {
        val alarm = alarm("light-bg-screen-on")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        val started = Shadows.shadowOf(application).nextStartedActivity
        assertNotNull("后台点亮应 best-effort 直接拉起光唤醒页", started)
        assertEquals(RingActivity::class.java.name, started?.component?.className)
        assertEquals(AlarmIntents.ACTION_OPEN_LIGHT_WAKE, started?.action)
        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull("被系统拦截时保留 full-screen intent / 横幅兜底", notification?.fullScreenIntent)
        assertTrue(container.eventLog.readAll().any { it.type == LightWakeEvents.STARTED && it.alarmId == alarm.id })
    }

    @Test
    fun background_screen_off_posts_fullscreen_without_direct_start() {
        val alarm = alarm("light-bg-screen-off")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        setScreenInteractive(false)

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        assertNull("熄屏不应直接 startActivity", Shadows.shadowOf(application).nextStartedActivity)
        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertTrue(container.eventLog.readAll().any { it.type == LightWakeEvents.STARTED && it.alarmId == alarm.id })
    }

    @Test
    fun foreground_screen_off_posts_fullscreen_without_direct_start() {
        val alarm = alarm("light-fg-screen-off")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        enterForeground()
        setScreenInteractive(false)

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        assertNull("前台熄屏也必须改走 full-screen intent 路径", Shadows.shadowOf(application).nextStartedActivity)
        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
    }

    @Test
    fun lockscreen_posts_fullscreen_light_notification() {
        val alarm = alarm("light-locked")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(true)

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        assertNull("锁屏不应直接 startActivity", Shadows.shadowOf(application).nextStartedActivity)
        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
    }

    @Test
    fun notification_text_reflects_remaining_minutes_of_active_session() {
        val alarm = alarm("light-remaining-minutes")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        enterForeground()

        AlarmTriggerReceiver().onReceive(
            application,
            triggerIntent(alarm, lightStartMillis = now - 2 * 60_000L, lightTotalMillis = 10 * 60_000L),
        )

        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals("光唤醒中 · 还有 8 分钟响铃", notification?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString())
    }

    @Test
    fun direct_start_blocked_by_system_still_posts_fallback_and_logs_started() {
        val alarm = alarm("light-blocked")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val blockedContext = object : ContextWrapper(application) {
            override fun startActivity(intent: Intent) = throw SecurityException("background activity start blocked")
        }

        AlarmTriggerReceiver().onReceive(blockedContext, triggerIntent(alarm, lightStartMillis = now))

        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertTrue(container.eventLog.readAll().any { it.type == LightWakeEvents.STARTED && it.alarmId == alarm.id })
    }

    @Test
    fun duplicate_trigger_for_same_start_does_not_launch_again_or_duplicate_events() {
        val alarm = alarm("light-duplicate")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        enterForeground()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))
        assertNotNull(Shadows.shadowOf(application).nextStartedActivity)
        Shadows.shadowOf(application).clearNextStartedActivities()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        assertNull("同一开始时刻重复触发不得再次拉起光唤醒页", Shadows.shadowOf(application).nextStartedActivity)
        val startedEvents = container.eventLog.readAll().filter { it.type == LightWakeEvents.STARTED && it.alarmId == alarm.id }
        assertEquals(1, startedEvents.size)
    }

    @Test
    fun passed_light_window_records_skipped_event_with_reason_and_does_not_launch() {
        val alarm = alarm("light-skip-window")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()

        AlarmTriggerReceiver().onReceive(
            application,
            triggerIntent(
                alarm = alarm,
                lightStartMillis = now - 15 * 60_000L,
                lightTotalMillis = 10 * 60_000L,
            ),
        )

        assertNull(Shadows.shadowOf(application).nextStartedActivity)
        assertNull(lightNotification())
        val events = container.eventLog.readAll()
        assertTrue(events.none { it.type == LightWakeEvents.STARTED })
        val skipped = events.singleOrNull { it.type == LightWakeEvents.SKIPPED }
        assertNotNull(skipped)
        assertEquals(LightWakeEvents.SKIP_WINDOW_PASSED, skipped?.detail)
    }

    @Test
    fun light_wake_disabled_records_skipped_event_with_reason() {
        val alarm = alarm("light-skip-off", lightWakeEnabled = false)
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        val skipped = container.eventLog.readAll().singleOrNull { it.type == LightWakeEvents.SKIPPED }
        assertNotNull(skipped)
        assertEquals(LightWakeEvents.SKIP_LIGHT_OFF, skipped?.detail)
    }
}
