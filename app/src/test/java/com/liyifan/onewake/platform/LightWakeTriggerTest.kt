// [INPUT]: 依赖 AlarmTriggerReceiver、AlarmIntents、NotificationHelper、MainActivity、RingActivity、appContainer()、core 包 Alarm、Robolectric ShadowNotificationManager/ShadowKeyguardManager
// [OUTPUT]: 提供光唤醒三态（前台 / 后台 / 锁屏）的拉起与通知分支测试，以及提前量事件、时段已过跳过事件与光唤醒关闭跳过事件测试
// [POS]: app 测试的 M20 光唤醒触发契约。验证前台直接 startActivity 且通知静默，后台/锁屏走 full-screen intent，跳过必须写 LIGHT_WAKE_SKIPPED。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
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
    private var foregroundController: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
    }

    @After
    fun tearDown() {
        foregroundController?.pause()?.stop()?.destroy()
        foregroundController = null
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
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
        assertTrue(notification.actions.isNullOrEmpty())
        val startedEvent = container.eventLog.readAll().singleOrNull { it.type == LightWakeEvents.STARTED }
        assertNotNull(startedEvent)
        assertEquals(alarm.id, startedEvent?.alarmId)
        assertEquals(LightWakeEvents.startedDetail(10), startedEvent?.detail)
    }

    @Test
    fun background_posts_fullscreen_light_notification_and_logs_started() {
        val alarm = alarm("light-bg")
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm, lightStartMillis = now))

        assertNull("后台不应直接 startActivity", Shadows.shadowOf(application).nextStartedActivity)
        val notification = lightNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertTrue(container.eventLog.readAll().any { it.type == LightWakeEvents.STARTED && it.alarmId == alarm.id })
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
