// [INPUT]: 依赖 WakePresentationPolicy、WakePresentationMode、NotificationHelper、appContainer()、core 包 Alarm 与 Robolectric
// [OUTPUT]: 提供三态决策纯规则测试与前台静默 / 后台全屏通知构建契约测试（响铃与光唤醒）
// [POS]: app 测试的通知与拉起分支契约。验证前台静默 ongoing 无动作、后台保留 full-screen intent 与「我醒了」动作。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNotificationManager
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class WakePresentationTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val notificationManager: NotificationManager = application.getSystemService(NotificationManager::class.java)
    private val shadowNotificationManager: ShadowNotificationManager = Shadows.shadowOf(notificationManager)

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = setOf(DayOfWeek.MONDAY),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun showLightWakeNotification(
        alarm: Alarm,
        presentationMode: WakePresentationMode,
    ): Notification {
        val now = System.currentTimeMillis()
        application.appContainer().lightWakeNotifier.showLightWakeNotification(
            alarm = alarm,
            lightStartMillis = now,
            lightTotalMillis = 10 * 60_000L,
            presentationMode = presentationMode,
        )
        return shadowNotificationManager.getNotification(NotificationHelper.RINGING_NOTIFICATION_ID)
            ?: error("missing light wake notification")
    }

    @Test
    fun policy_chooses_foreground_direct_only_when_visible_and_unlocked() {
        assertEquals(WakePresentationMode.FOREGROUND_DIRECT, WakePresentationPolicy.decide(appInForeground = true, keyguardLocked = false))
        assertEquals(WakePresentationMode.BACKGROUND_FULL_SCREEN, WakePresentationPolicy.decide(appInForeground = false, keyguardLocked = false))
        assertEquals(WakePresentationMode.BACKGROUND_FULL_SCREEN, WakePresentationPolicy.decide(appInForeground = false, keyguardLocked = true))
        assertEquals(WakePresentationMode.BACKGROUND_FULL_SCREEN, WakePresentationPolicy.decide(appInForeground = true, keyguardLocked = true))
    }

    @Test
    fun foreground_ringing_notification_is_ongoing_silent_without_fullscreen_or_action() {
        val notification = application.appContainer().notifications.buildRingingNotification(
            alarm = alarm("fg-ring"),
            channel = OutputChannel.VIBRATE,
            presentationMode = WakePresentationMode.FOREGROUND_DIRECT,
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNull(notification.fullScreenIntent)
        assertTrue(notification.actions.isNullOrEmpty())
    }

    @Test
    fun background_ringing_notification_keeps_fullscreen_and_confirm_action() {
        val notification = application.appContainer().notifications.buildRingingNotification(
            alarm = alarm("bg-ring"),
            channel = OutputChannel.SPEAKER,
            presentationMode = WakePresentationMode.BACKGROUND_FULL_SCREEN,
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(notification.fullScreenIntent)
        assertEquals(1, notification.actions?.size ?: 0)
        assertEquals("我醒了", notification.actions?.first()?.title?.toString())
    }

    @Test
    fun foreground_light_wake_notification_is_ongoing_silent_without_fullscreen_or_action() {
        val notification = showLightWakeNotification(
            alarm = alarm("fg-light"),
            presentationMode = WakePresentationMode.FOREGROUND_DIRECT,
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNull(notification.fullScreenIntent)
        assertTrue(notification.actions.isNullOrEmpty())
    }

    @Test
    fun background_light_wake_notification_keeps_fullscreen_entry() {
        val notification = showLightWakeNotification(
            alarm = alarm("bg-light"),
            presentationMode = WakePresentationMode.BACKGROUND_FULL_SCREEN,
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(notification.fullScreenIntent)
        assertTrue(notification.actions.isNullOrEmpty())
    }
}
