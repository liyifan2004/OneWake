// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、onNodeWithText、onNodeWithContentDescription）、Robolectric（AndroidJUnit4、@Config、Shadows、RecordingShadowService）、ActivityScenario、RingActivity、AlarmRingingService、appContainer()、AlarmIntents、LightWakeEvents、core 包 Alarm/Mode/OutputChannel
// [OUTPUT]: 提供 M26 光唤醒到响铃交接回归测试：覆盖光唤醒会话结束与响铃会话建立同一时刻 RingActivity 仍在前台且显示响铃页（非 finishing/已销毁）、背景保持光唤醒亮色，真实广播入口到响铃服务的交接空窗，以及真实服务触发 T_start 并把 OPEN_RING 投递到既有 singleInstance Activity 的复用路径
// [POS]: app 测试的 F-09 真实交接路径回归契约。覆盖 M26 真机复验缺陷：光唤醒会话结束先于响铃广播导致光唤醒页误 finish、任务关闭回落首页。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.app.Application
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.PowerManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import com.liyifan.onewake.platform.AlarmRingingService
import com.liyifan.onewake.platform.AlarmTriggerReceiver
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.platform.RecordingShadowService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi", shadows = [RecordingShadowService::class])
class M26LightWakeToRingingHandoffTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private var service: AlarmRingingService? = null

    private val alarm = Alarm(
        id = "m26-handoff",
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        lightWakeEnabled = true,
        lightWakeLeadMinutes = 10,
    )

    @Before
    fun setUp() {
        RecordingShadowService.lifecycleCalls.clear()
        container.ringingMinimized = false
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val keyguardManager: KeyguardManager = application.getSystemService(KeyguardManager::class.java)
        val powerManager: PowerManager = application.getSystemService(PowerManager::class.java)
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(false)
        Shadows.shadowOf(powerManager).setIsInteractive(true)
    }

    @After
    fun tearDown() {
        service?.onDestroy()
        service = null
        container.ringingMinimized = false
    }

    private fun lightIntent(startMillis: Long, totalMillis: Long): Intent = AlarmIntents.lightWakeActivityIntent(
        application,
        alarm.id,
        startMillis,
        totalMillis,
    )

    private fun backgroundCornerPixel(activity: RingActivity): Int {
        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.getPixel(BACKGROUND_MARGIN, BACKGROUND_MARGIN)
    }

    private fun assertBrightBackground(activity: RingActivity, message: String) {
        val pixel = backgroundCornerPixel(activity)
        assertTrue(
            "$message：rgb=${Color.red(pixel)},${Color.green(pixel)},${Color.blue(pixel)}",
            Color.red(pixel) > BRIGHT_CHANNEL_MIN &&
                Color.green(pixel) > BRIGHT_CHANNEL_MIN &&
                Color.blue(pixel) > BRIGHT_BLUE_MIN,
        )
    }

    private fun createRingingService(): AlarmRingingService {
        val created = Robolectric.buildService(AlarmRingingService::class.java).create().get()
        service = created
        return created
    }

    private fun startRingingService(alarm: Alarm): AlarmRingingService {
        val created = createRingingService()
        val trigger = Intent(application, AlarmRingingService::class.java).apply {
            action = AlarmIntents.ACTION_SERVICE_START
            putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        }
        created.onStartCommand(trigger, 0, 1)
        return created
    }

    @Test
    fun light_page_in_foreground_hands_over_to_ringing_page_without_finishing() {
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val totalMillis = 5 * 60_000L
        val startMillis = now - 60_000L
        container.lightWake.start(alarm, startMillis, totalMillis)

        ActivityScenario.launch<RingActivity>(lightIntent(startMillis, totalMillis)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
            lateinit var activityRef: RingActivity
            scenario.onActivity { activity -> activityRef = activity }
            assertTrue("RingActivity 启动后应处于前台", container.foregroundTracker.isAppInForeground())

            val ringingService = startRingingService(alarm)

            assertNull("T_start 到达后光唤醒会话必须结束", container.lightWake.activeSession())
            assertNull(container.lightWake.session.value)
            val ended = container.eventLog.readAll()
                .lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == alarm.id }
            assertEquals(LightWakeEvents.END_RINGING, ended?.detail)
            assertTrue(
                "响铃会话必须已持久化",
                container.sessionStore.activeRingingSessions().any { it.alarmId == alarm.id },
            )
            composeRule.waitForIdle()

            assertFalse("光唤醒结束时响铃页不得被误结束", activityRef.isFinishing)
            assertFalse("光唤醒结束时 RingActivity 不得已销毁", activityRef.isDestroyed)
            composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
            composeRule.onNodeWithText("光唤醒").assertDoesNotExist()

            val openRing = Shadows.shadowOf(ringingService).nextStartedActivity
            assertNotNull("前台点亮时服务必须拉起响铃页", openRing)
            assertEquals(RingActivity::class.java.name, openRing?.component?.className)
            assertEquals(AlarmIntents.ACTION_OPEN_RING, openRing?.action)

            scenario.onActivity { it.onNewIntent(openRing!!) }
            composeRule.waitForIdle()

            assertFalse("复用到已有 RingActivity 时不得结束页面", activityRef.isFinishing)
            assertFalse("复用到已有 RingActivity 时不得销毁页面", activityRef.isDestroyed)
            composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
            assertBrightBackground(activityRef, "光唤醒到响铃复用路径背景必须保持亮色")
            assertTrue(
                "复用路径仍保持响铃态",
                container.sessionStore.activeRingingSessions().any { it.alarmId == alarm.id },
            )
            ringingService.onDestroy()
            service = null
        }
    }

    @Test
    fun receiver_trigger_keeps_light_page_until_service_starts_ringing_session() {
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val totalMillis = 5 * 60_000L
        val startMillis = now - 60_000L
        container.lightWake.start(alarm, startMillis, totalMillis)

        ActivityScenario.launch<RingActivity>(lightIntent(startMillis, totalMillis)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
            lateinit var activityRef: RingActivity
            scenario.onActivity { activity -> activityRef = activity }

            val receiver = AlarmTriggerReceiver()
            receiver.onReceive(
                application,
                Intent(application, AlarmTriggerReceiver::class.java).apply {
                    action = AlarmIntents.ACTION_ALARM_START
                    putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
                },
            )
            val serviceIntent = Shadows.shadowOf(application).nextStartedService
            assertNotNull("T_start 广播必须启动响铃服务", serviceIntent)
            composeRule.waitForIdle()

            assertNotNull("广播入口不得提前结束光唤醒会话", container.lightWake.activeSession())
            assertFalse("响铃服务尚未建立会话时不得结束光唤醒页", activityRef.isFinishing)
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()

            createRingingService().onStartCommand(serviceIntent, 0, 1)
            composeRule.waitForIdle()

            assertNull("响铃服务建立会话时必须结束光唤醒会话", container.lightWake.activeSession())
            assertFalse("响铃服务建立会话后光唤醒页必须原地转入响铃页", activityRef.isFinishing)
            assertFalse("转入响铃页后不得已销毁", activityRef.isDestroyed)
            composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
            composeRule.onNodeWithText("光唤醒").assertDoesNotExist()
        }
    }

    @Test
    fun light_session_ended_with_ringing_session_ready_keeps_ringing_page_before_broadcast() {
        container.alarmRepository.saveAll(listOf(alarm))
        val now = System.currentTimeMillis()
        val totalMillis = 5 * 60_000L
        val startMillis = now - 60_000L
        container.lightWake.start(alarm, startMillis, totalMillis)

        ActivityScenario.launch<RingActivity>(lightIntent(startMillis, totalMillis)).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("光唤醒").assertIsDisplayed()
            lateinit var activityRef: RingActivity
            scenario.onActivity { activity -> activityRef = activity }

            container.lightWake.endForRinging(alarm.id)
            container.sessionStore.startRingingSession(alarm.id, System.currentTimeMillis(), OutputChannel.VIBRATE)
            composeRule.waitForIdle()

            assertFalse("光唤醒会话结束、响铃会话已建立时不得结束响铃页", activityRef.isFinishing)
            assertFalse("光唤醒会话结束、响铃会话已建立时不得销毁响铃页", activityRef.isDestroyed)
            composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
            composeRule.onNodeWithText("光唤醒").assertDoesNotExist()
            assertBrightBackground(activityRef, "光唤醒会话结束转响铃时背景必须保持亮色")
        }
    }

    private companion object {
        const val BACKGROUND_MARGIN = 4
        const val BRIGHT_CHANNEL_MIN = 180
        const val BRIGHT_BLUE_MIN = 150
    }
}
