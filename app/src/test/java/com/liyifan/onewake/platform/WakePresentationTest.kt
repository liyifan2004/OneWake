// [INPUT]: 依赖 WakePresentationPolicy、WakePresentationMode、NotificationHelper、appContainer()、core 包 Alarm 与 Robolectric
// [OUTPUT]: 提供屏幕亮灭 × 锁屏 × App 前台后台的呈现决策矩阵测试与前台静默 / 后台点亮兜底 / 熄屏锁屏全屏通知构建契约测试（响铃与光唤醒；光唤醒通知正文为进行中状态并带「停止光唤醒」动作）
// [POS]: app 测试的通知与拉起分支契约。验证前台静默 ongoing 无动作、后台点亮保留 heads-up 兜底与 full-screen intent、熄屏与锁屏保留 full-screen intent 与「我醒了」动作，以及占位通知在后台携带 full-screen intent。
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
    fun policy_matrix_covers_screen_foreground_and_keyguard_states() {
        for (appInForeground in listOf(true, false)) {
            for (keyguardLocked in listOf(true, false)) {
                assertEquals(
                    "熄屏一律走 full-screen intent",
                    WakePresentationMode.BACKGROUND_FULL_SCREEN,
                    WakePresentationPolicy.decide(
                        appInForeground = appInForeground,
                        screenInteractive = false,
                        keyguardLocked = keyguardLocked,
                    ),
                )
            }
            assertEquals(
                "锁屏一律走 full-screen intent",
                WakePresentationMode.BACKGROUND_FULL_SCREEN,
                WakePresentationPolicy.decide(
                    appInForeground = appInForeground,
                    screenInteractive = true,
                    keyguardLocked = true,
                ),
            )
        }
        assertEquals(
            "前台点亮直接拉起",
            WakePresentationMode.FOREGROUND_DIRECT,
            WakePresentationPolicy.decide(
                appInForeground = true,
                screenInteractive = true,
                keyguardLocked = false,
            ),
        )
        assertEquals(
            "后台点亮 best-effort 直拉并保留横幅兜底",
            WakePresentationMode.BACKGROUND_DIRECT_FALLBACK,
            WakePresentationPolicy.decide(
                appInForeground = false,
                screenInteractive = true,
                keyguardLocked = false,
            ),
        )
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
    fun background_screen_on_ringing_notification_keeps_heads_up_fallback_with_fullscreen_and_action() {
        val notification = application.appContainer().notifications.buildRingingNotification(
            alarm = alarm("bg-screen-on-ring"),
            channel = OutputChannel.VIBRATE,
            presentationMode = WakePresentationMode.BACKGROUND_DIRECT_FALLBACK,
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(notification.fullScreenIntent)
        assertEquals(1, notification.actions?.size ?: 0)
        assertEquals("我醒了", notification.actions?.first()?.title?.toString())
    }

    @Test
    fun background_placeholder_ringing_notification_carries_fullscreen_intent_for_alarm() {
        val notification = application.appContainer().notifications.buildPlaceholderRingingNotification(
            presentationMode = WakePresentationMode.BACKGROUND_FULL_SCREEN,
            alarmId = "placeholder-bg",
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING, notification.channelId)
        assertNotNull(notification.fullScreenIntent)
    }

    @Test
    fun foreground_placeholder_ringing_notification_stays_silent_without_fullscreen_intent() {
        val notification = application.appContainer().notifications.buildPlaceholderRingingNotification(
            presentationMode = WakePresentationMode.FOREGROUND_DIRECT,
            alarmId = "placeholder-fg",
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING_SILENT, notification.channelId)
        assertNull(notification.fullScreenIntent)
        assertTrue(notification.actions.isNullOrEmpty())
    }

    @Test
    fun background_screen_on_light_wake_notification_keeps_fullscreen_fallback() {
        val notification = showLightWakeNotification(
            alarm = alarm("bg-screen-on-light"),
            presentationMode = WakePresentationMode.BACKGROUND_DIRECT_FALLBACK,
        )

        assertEquals(NotificationHelper.CHANNEL_RINGING, notification.channelId)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertNotNull(notification.fullScreenIntent)
        assertEquals(1, notification.actions?.size ?: 0)
        assertEquals("停止光唤醒", notification.actions?.first()?.title?.toString())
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
        assertEquals(1, notification.actions?.size ?: 0)
        assertEquals("停止光唤醒", notification.actions?.first()?.title?.toString())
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
        assertEquals(1, notification.actions?.size ?: 0)
        assertEquals("停止光唤醒", notification.actions?.first()?.title?.toString())
    }
}
