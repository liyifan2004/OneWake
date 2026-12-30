// [INPUT]: 依赖 AlarmTriggerReceiver、AlarmIntents、AlarmRingingService、RingActivity、MainActivity、appContainer()、core 包 Alarm、Robolectric ShadowPowerManager/ShadowKeyguardManager
// [OUTPUT]: 提供响铃广播入口的分支测试：后台点亮在广播临时白名单内 best-effort 直接拉起 RingActivity 并仍启动响铃服务；前台点亮与熄屏/锁屏由服务分支处理；直拉被系统拦截时不崩溃且服务继续启动
// [POS]: app 测试的 M21 广播入口直拉契约。验证后台点亮路径与横幅兜底共存，不阻塞响铃。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.platform

import android.app.Application
import android.app.KeyguardManager
import android.content.ContextWrapper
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
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class AlarmTriggerReceiverPresentationTest {
    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()
    private val keyguardManager: KeyguardManager = application.getSystemService(KeyguardManager::class.java)
    private val powerManager: PowerManager = application.getSystemService(PowerManager::class.java)
    private var foregroundController: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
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

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = setOf(DayOfWeek.MONDAY),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun triggerIntent(
        alarm: Alarm,
        action: String = AlarmIntents.ACTION_ALARM_START,
    ): Intent = Intent(application, AlarmTriggerReceiver::class.java).apply {
        this.action = action
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
    }

    private fun enterForeground() {
        foregroundController = Robolectric.buildActivity(MainActivity::class.java).setup()
    }

    @Test
    fun background_screen_on_attempts_direct_ring_launch_and_starts_service() {
        val alarm = alarm("receiver-bg-screen-on")
        container.alarmRepository.saveAll(listOf(alarm))

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm))

        val started = Shadows.shadowOf(application).nextStartedActivity
        assertNotNull("后台点亮应在广播白名单内 best-effort 直接拉起响铃页", started)
        assertEquals(RingActivity::class.java.name, started?.component?.className)
        assertEquals(AlarmIntents.ACTION_OPEN_RING, started?.action)
        assertEquals(alarm.id, started?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID))
        val serviceIntent = Shadows.shadowOf(application).nextStartedService
        assertNotNull("响铃服务必须继续启动", serviceIntent)
        assertEquals(AlarmRingingService::class.java.name, serviceIntent?.component?.className)
        assertEquals(AlarmIntents.ACTION_SERVICE_START, serviceIntent?.action)
        assertEquals(alarm.id, serviceIntent?.getStringExtra(AlarmIntents.EXTRA_ALARM_ID))
    }

    @Test
    fun foreground_screen_on_leaves_direct_launch_to_service_and_starts_service() {
        val alarm = alarm("receiver-fg-screen-on")
        container.alarmRepository.saveAll(listOf(alarm))
        enterForeground()

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm))

        assertNull("前台直拉由响铃服务在会话建立后执行", Shadows.shadowOf(application).nextStartedActivity)
        val serviceIntent = Shadows.shadowOf(application).nextStartedService
        assertNotNull(serviceIntent)
        assertEquals(AlarmRingingService::class.java.name, serviceIntent?.component?.className)
    }

    @Test
    fun screen_off_does_not_attempt_direct_launch_and_starts_service() {
        val alarm = alarm("receiver-screen-off")
        container.alarmRepository.saveAll(listOf(alarm))
        Shadows.shadowOf(powerManager).setIsInteractive(false)

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm))

        assertNull("熄屏走 full-screen intent，不直接 startActivity", Shadows.shadowOf(application).nextStartedActivity)
        val serviceIntent = Shadows.shadowOf(application).nextStartedService
        assertNotNull(serviceIntent)
        assertEquals(AlarmRingingService::class.java.name, serviceIntent?.component?.className)
    }

    @Test
    fun lockscreen_does_not_attempt_direct_launch_and_starts_service() {
        val alarm = alarm("receiver-locked")
        container.alarmRepository.saveAll(listOf(alarm))
        Shadows.shadowOf(keyguardManager).setKeyguardLocked(true)

        AlarmTriggerReceiver().onReceive(application, triggerIntent(alarm))

        assertNull("锁屏走 full-screen intent，不直接 startActivity", Shadows.shadowOf(application).nextStartedActivity)
        val serviceIntent = Shadows.shadowOf(application).nextStartedService
        assertNotNull(serviceIntent)
        assertEquals(AlarmRingingService::class.java.name, serviceIntent?.component?.className)
    }

    @Test
    fun blocked_direct_launch_does_not_crash_and_service_still_starts() {
        val alarm = alarm("receiver-blocked")
        container.alarmRepository.saveAll(listOf(alarm))
        val blockedContext = object : ContextWrapper(application) {
            override fun startActivity(intent: Intent) = throw SecurityException("background activity start blocked")
        }

        AlarmTriggerReceiver().onReceive(blockedContext, triggerIntent(alarm))

        val serviceIntent = Shadows.shadowOf(application).nextStartedService
        assertNotNull("直拉被拦截时响铃服务仍必须启动", serviceIntent)
        assertEquals(AlarmRingingService::class.java.name, serviceIntent?.component?.className)
    }
}
