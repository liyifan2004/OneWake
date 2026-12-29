// [INPUT]: 依赖 Compose UI Test（createAndroidComposeRule<ComponentActivity>）、Robolectric、OneWakeTheme、TrialRoute 与 Lifecycle
// [OUTPUT]: 提供评审 19 的测试：试跑页进入后台（ON_STOP）立即停止并返回
// [POS]: app 测试的试跑生命周期测试。把 Activity 移到 CREATED 触发 ON_STOP，验证 stopFromBackground 接线与事件记录。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class TrialRouteLifecycleTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun on_stop_stops_trial_and_exits() {
        val application: Application = ApplicationProvider.getApplicationContext()
        val alarm = Alarm(
            id = "trial-lifecycle-a1",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "试跑",
            mode = Mode.FALLBACK,
        )
        var exited = false
        composeRule.setContent {
            OneWakeTheme {
                TrialRoute(alarm = alarm, onExit = { exited = true })
            }
        }

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.waitForIdle()

        assertTrue(exited)
        assertTrue(application.appContainer().eventLog.readAll().any { it.type == "TRIAL_STOPPED" && it.alarmId == alarm.id })
    }

    @Test
    fun trial_auto_finishes_after_countdown_and_ten_second_simulation() {
        val alarm = Alarm(
            id = "trial-auto-finish",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "试跑",
            mode = Mode.FALLBACK,
        )
        composeRule.setContent {
            OneWakeTheme {
                TrialRoute(alarm = alarm, onExit = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(21_000)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("试跑完成").assertIsDisplayed()
    }
}
