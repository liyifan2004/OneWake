// [INPUT]: 依赖 AlarmRingingService、NotificationHelper、AlarmIntents、MainActivity、RingActivity、appContainer()、core 包 Alarm、Robolectric（ShadowNotificationManager/ShadowPendingIntent/ActivityController）与 RecordingShadowService
// [OUTPUT]: 提供 M26 最小化后通知动作测试：前台静默通知在响铃页最小化后保留静默渠道与 ongoing 且带「我醒了」动作（打开响铃页），最小化后不再自动拉起响铃页（含后续新闹钟触发），全部确认结束后状态复位、新的响铃恢复直拉
// [POS]: app 测试的 M26 F-07 最小化通知与不反复拉起契约。覆盖 10-设计改版规格 §20.2 的通知动作与自动拉起抑制。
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
import org.junit.Assert.assertFalse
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
class M26MinimizedNotificationTest {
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
        container.ringingMinimized = false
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
        container.ringingMinimized = false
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

    private fun startRinging(alarm: Alarm, startId: Int) {
        val intent = Intent(application, AlarmRingingService::class.java).apply {
            action = AlarmIntents.ACTION_SERVICE_START
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        }
        service.onStartCommand(intent, 0, startId)
    }

    private fun minimize(alarm: Alarm, startId: Int) {
        val intent = Intent(application, AlarmRingingService::class.java).apply {
            action = AlarmIntents.ACTION_SERVICE_RING_MINIMIZED
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        }
        service.onStartCommand(intent, 0, startId)
    }

    private fun ringingNotification(): Notification? = shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)

    @Test
    fun minimized_ringing_keeps_silent_notification_with_open_ring_page_action() {
        foregroundController = Robolectric.buildActivity(MainActivity::class.java).setup()
        val first = alarm("m26-min-notify-a")
        val second = alarm("m26-min-notify-b")
        val third = alarm("m26-min-notify-c")
        container.alarmRepository.saveAll(listOf(first))
        startRinging(first, startId = 1)
        assertNotNull(Shadows.shadowOf(service).nextStartedActivity)
        val initial = ringingNotification()
        assertNotNull(initial)
        assertTrue("最小化前前台静默通知保持无动作", initial!!.actions.isNullOrEmpty())

        minimize(first, startId = 2)
        val minimized = ringingNotification()
        assertNotNull(minimized)
        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, minimized?.channelId)
        assertTrue(minimized!!.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNull(minimized.fullScreenIntent)
        assertEquals(1, minimized.actions?.size ?: 0)
        assertEquals("我醒了", minimized.actions?.first()?.title?.toString())
        val actionIntent = Shadows.shadowOf(minimized.actions?.first()?.actionIntent).savedIntent
        assertEquals("「我醒了」动作必须打开响铃页", RingActivity::class.java.name, actionIntent.component?.className)
        assertNull("最小化后不得自动再次拉起响铃页", Shadows.shadowOf(service).nextStartedActivity)

        container.alarmRepository.saveAll(listOf(first, second))
        startRinging(second, startId = 3)
        assertNull("最小化后新闹钟触发也不得反复拉起响铃页", Shadows.shadowOf(service).nextStartedActivity)
        val afterSecond = ringingNotification()
        assertEquals(1, afterSecond?.actions?.size ?: 0)

        service.onStartCommand(AlarmIntents.ringingServiceIntent(application, AlarmIntents.ACTION_SERVICE_CONFIRM_ALL), 0, 4)
        assertFalse("响铃全部结束后最小化状态必须复位", container.ringingMinimized)

        container.alarmRepository.saveAll(listOf(third))
        startRinging(third, startId = 5)
        assertNotNull("新一轮响铃在前台应恢复直接拉起响铃页", Shadows.shadowOf(service).nextStartedActivity)
        val fresh = ringingNotification()
        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, fresh?.channelId)
        assertTrue("新一轮未最小化的前台静默通知不带动作", fresh?.actions.isNullOrEmpty() == true)
    }
}
