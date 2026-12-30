// [INPUT]: 依赖 AlarmRingingService、AlarmIntents、MainActivity、RingActivity、appContainer()、core 包 Alarm、Robolectric ShadowNotificationManager/ShadowKeyguardManager/ActivityController
// [OUTPUT]: 提供响铃服务四态（前台点亮 / 前台熄屏 / 后台点亮 / 后台熄屏 / 锁屏）的通知与拉起分支测试：前台点亮直接 startActivity 且通知静默无动作，其余依赖 full-screen intent 与「我醒了」动作
// [POS]: app 测试的 M21 三态呈现契约。用真实 MainActivity 生命周期驱动前台可见状态，用 PowerManager 阴影驱动屏幕亮灭。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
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
@Config(sdk = [34], shadows = [RecordingShadowService::class])
class AlarmRingingServicePresentationTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val notificationManager: NotificationManager = application.getSystemService(NotificationManager::class.java)
    private val shadowNotificationManager: ShadowNotificationManager = Shadows.shadowOf(notificationManager)
    private val keyguardManager: KeyguardManager = application.getSystemService(KeyguardManager::class.java)
    private val powerManager: PowerManager = application.getSystemService(PowerManager::class.java)
    private lateinit var service: AlarmRingingService
    private var foregroundController: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
        RecordingShadowService.lifecycleCalls.clear()
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
        service = Robolectric.buildService(AlarmRingingService::class.java).create().get()
    }

    @After
    fun tearDown() {
        foregroundController?.pause()?.stop()?.destroy()
        foregroundController = null
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
        service.onDestroy()
    }

    private fun setScreenInteractive(interactive: Boolean) {
        Shadows.shadowOf(powerManager).setIsInteractive(interactive)
    }

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = setOf(DayOfWeek.MONDAY),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun startRinging(alarm: Alarm) {
        container.alarmRepository.saveAll(listOf(alarm))
        val intent = Intent(application, AlarmRingingService::class.java).apply {
            action = AlarmIntents.ACTION_SERVICE_START
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        }
        service.onStartCommand(intent, 0, 1)
    }

    private fun enterForeground() {
        foregroundController = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    private fun ringingNotification(): Notification? = shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)

    @Test
    fun foreground_launches_ring_activity_directly_and_mutes_notification() {
        val alarm = alarm("fg-presentation")
        enterForeground()

        startRinging(alarm)

        val started = Shadows.shadowOf(service).nextStartedActivity
        assertNotNull("前台应由服务直接拉起响铃页", started)
        assertEquals(RingActivity::class.java.name, started?.component?.className)
        assertEquals(AlarmIntents.ACTION_OPEN_RING, started?.action)
        assertEquals(alarm.id, started?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID))
        val notification = ringingNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, notification?.channelId)
        assertTrue(notification!!.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNull(notification.fullScreenIntent)
        assertTrue(notification.actions.isNullOrEmpty())
    }

    @Test
    fun background_screen_on_relies_on_heads_up_fullscreen_fallback_with_confirm_action() {
        val alarm = alarm("bg-presentation")

        startRinging(alarm)

        assertNull("后台直拉由闹钟广播入口负责，服务不重复拉起", Shadows.shadowOf(service).nextStartedActivity)
        val notification = ringingNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertEquals(1, notification?.actions?.size ?: 0)
        assertEquals("我醒了", notification?.actions?.first()?.title?.toString())
    }

    @Test
    fun foreground_with_screen_off_falls_back_to_fullscreen_notification_without_direct_launch() {
        val alarm = alarm("fg-screen-off-presentation")
        enterForeground()
        setScreenInteractive(false)

        startRinging(alarm)

        assertNull("熄屏时前台分支必须改走 full-screen intent 路径", Shadows.shadowOf(service).nextStartedActivity)
        val notification = ringingNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertEquals(1, notification?.actions?.size ?: 0)
    }

    @Test
    fun background_screen_off_relies_on_fullscreen_notification_without_direct_launch() {
        val alarm = alarm("bg-screen-off-presentation")
        setScreenInteractive(false)

        startRinging(alarm)

        assertNull("熄屏后台不应直接 startActivity", Shadows.shadowOf(service).nextStartedActivity)
        val notification = ringingNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertEquals(1, notification?.actions?.size ?: 0)
    }

    @Test
    fun lockscreen_relies_on_fullscreen_notification_with_confirm_action() {
        val alarm = alarm("locked-presentation")
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(true)

        startRinging(alarm)

        assertNull("锁屏不应直接 startActivity", Shadows.shadowOf(service).nextStartedActivity)
        val notification = ringingNotification()
        assertNotNull(notification)
        assertEquals(NotificationHelper.CHANNEL_RINGING, notification?.channelId)
        assertNotNull(notification?.fullScreenIntent)
        assertEquals(1, notification?.actions?.size ?: 0)
        assertEquals("我醒了", notification?.actions?.first()?.title?.toString())
    }
}
