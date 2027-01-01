// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule）、Robolectric（AndroidJUnit4、@Config、Shadows）、ActivityScenario、RingActivity、MainActivity、appContainer()、AlarmIntents 与 core 包 Alarm
// [OUTPUT]: 提供 M26 响铃页返回最小化测试：系统返回不丢失确认入口而是切到首页（保留响铃会话与常亮移除），服务收到最小化动作；MainActivity 收到回家意图时从任意二级页回到首页
// [POS]: app 测试的 M26 F-07 返回最小化契约。覆盖 10-设计改版规格 §20.2 的最小化到首页与不直接消失。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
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
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M26RingPageMinimizeTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private fun alarm(id: String): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = emptySet(),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun drainStartedServices(): List<Intent> {
        val shadow = Shadows.shadowOf(application)
        val started = mutableListOf<Intent>()
        while (true) {
            val next = shadow.nextStartedService ?: break
            started += next
        }
        return started
    }

    @Test
    fun system_back_on_ringing_page_minimizes_to_home_and_keeps_ringing() {
        container.ringingMinimized = false
        val current = alarm("m26-minimize-back")
        container.alarmRepository.saveAll(listOf(current))
        container.sessionStore.startRingingSession(current.id, System.currentTimeMillis(), OutputChannel.VIBRATE)
        val intent = AlarmIntents.ringActivityIntent(application, current.id, OutputChannel.VIBRATE.name)
        drainStartedServices()

        ActivityScenario.launch<RingActivity>(intent).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
            lateinit var activityRef: RingActivity
            scenario.onActivity { activity -> activityRef = activity }
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitForIdle()

            assertTrue("返回必须最小化到首页而不是直接结束", activityRef.isFinishing)
            val homeIntent = Shadows.shadowOf(activityRef).nextStartedActivity
            assertNotNull("返回必须拉起首页", homeIntent)
            assertEquals(MainActivity::class.java.name, homeIntent.component?.className)
            assertTrue(
                "回家意图必须要求 MainActivity 回到首页",
                homeIntent.getBooleanExtra(AlarmIntents.EXTRA_NAVIGATE_HOME, false),
            )
            val minimized = drainStartedServices()
            assertTrue(
                "必须通知响铃服务页面已最小化：$minimized",
                minimized.any {
                    it.action == AlarmIntents.ACTION_SERVICE_RING_MINIMIZED &&
                        it.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == current.id
                },
            )
            assertTrue("最小化后响铃会话必须保留", container.ringingMinimized)
            assertTrue(
                "最小化后仍应保留响铃会话",
                container.sessionStore.activeRingingSessions().any { it.alarmId == current.id },
            )
            assertFalse(
                "最小化后移除常亮",
                activityRef.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0,
            )
        }
    }

    @Test
    fun home_intent_from_minimize_returns_main_activity_to_home_from_settings() {
        container.alarmRepository.saveAll(listOf(alarm("m26-minimize-home")))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()

        scenario.onActivity { it.onNewIntent(AlarmIntents.homeActivityIntent(application)) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("软件更新").fetchSemanticsNodes().isEmpty())
        scenario.close()
    }
}
