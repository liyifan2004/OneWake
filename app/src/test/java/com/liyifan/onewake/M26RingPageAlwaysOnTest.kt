// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、SemanticsActions、mainClock）、Robolectric、ActivityScenario、RingActivity、appContainer()、AlarmIntents、core 包 Alarm/Mode/OutputChannel 与 android.view.WindowManager
// [OUTPUT]: 提供 M26 响铃页常亮测试：耳机/只震动/兜底外放/未知通道展示期间窗口带 FLAG_KEEP_SCREEN_ON，确认/贪睡/停用后移除常亮并结束页面，多闹钟确认主闹钟后页面继续响铃时保持常亮
// [POS]: app 测试的 M26 F-04 响铃页常亮契约。覆盖 10-设计改版规格 §20.1 的全通道常亮与确认/贪睡/停用移除常亮。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M26RingPageAlwaysOnTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private fun alarm(id: String, days: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY)): Alarm = Alarm(
        id = id,
        hour = 7,
        minute = 30,
        days = days,
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun ringingIntent(alarm: Alarm, channel: OutputChannel): Intent = Intent(application, RingActivity::class.java).apply {
        action = AlarmIntents.ACTION_OPEN_RING
        putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
        putExtra(AlarmIntents.EXTRA_CHANNEL, channel.name)
    }

    private fun startSession(alarm: Alarm, channel: OutputChannel) {
        container.sessionStore.startRingingSession(alarm.id, System.currentTimeMillis(), channel)
    }

    private fun keepsScreenOn(activity: RingActivity): Boolean =
        activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    private fun holdOneSecond(contentDescription: String) {
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithContentDescription(contentDescription).performSemanticsAction(SemanticsActions.OnClick)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.mainClock.advanceTimeBy(700)
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
    }

    @Test
    fun ringing_page_keeps_screen_on_for_every_output_channel() {
        OutputChannel.entries.forEach { channel ->
            val current = alarm("m26-on-${channel.name.lowercase()}")
            container.alarmRepository.saveAll(listOf(current))
            startSession(current, channel)
            ActivityScenario.launch<RingActivity>(ringingIntent(current, channel)).use { scenario ->
                composeRule.waitForIdle()
                scenario.onActivity { activity ->
                    assertTrue("通道 $channel 响铃页必须保持屏幕常亮", keepsScreenOn(activity))
                }
            }
        }
    }

    @Test
    fun confirm_removes_keep_screen_on_and_finishes_ringing_page() {
        assertActionRemovesKeepScreenOn("m26-on-confirm") {
            holdOneSecond("我醒了")
        }
    }

    @Test
    fun snooze_removes_keep_screen_on_and_finishes_ringing_page() {
        assertActionRemovesKeepScreenOn("m26-on-snooze") {
            composeRule.onNodeWithText("再睡 5 分钟（剩 3 次）").performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun disarm_removes_keep_screen_on_and_finishes_ringing_page() {
        assertActionRemovesKeepScreenOn("m26-on-disarm") {
            composeRule.onNodeWithText("停用这个闹钟").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("停用").performClick()
            composeRule.waitForIdle()
        }
    }

    private fun assertActionRemovesKeepScreenOn(id: String, action: () -> Unit) {
        val current = alarm(id)
        container.alarmRepository.saveAll(listOf(current))
        startSession(current, OutputChannel.VIBRATE)
        lateinit var activityRef: RingActivity
        val scenario = ActivityScenario.launch<RingActivity>(ringingIntent(current, OutputChannel.VIBRATE))
        composeRule.waitForIdle()
        scenario.onActivity { activity ->
            activityRef = activity
            assertTrue("响铃页展示期间必须先常亮", keepsScreenOn(activity))
        }

        action()
        composeRule.waitForIdle()

        assertTrue("动作后应结束响铃页", activityRef.isFinishing)
        assertFalse("确认/贪睡/停用后必须移除常亮", keepsScreenOn(activityRef))
        scenario.close()
    }

    @Test
    fun confirming_primary_with_remaining_alarm_keeps_screen_on_until_all_end() {
        val first = alarm("m26-on-multi-a")
        val second = alarm("m26-on-multi-b")
        container.alarmRepository.saveAll(listOf(first, second))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(first.id, now - 60_000L, OutputChannel.VIBRATE)
        container.sessionStore.startRingingSession(second.id, now, OutputChannel.SPEAKER)
        lateinit var activityRef: RingActivity
        val scenario = ActivityScenario.launch<RingActivity>(ringingIntent(first, OutputChannel.VIBRATE))
        composeRule.waitForIdle()
        scenario.onActivity { activityRef = it }

        holdOneSecond("我醒了")

        assertFalse("仍有其他闹钟在响时响铃页不得结束", activityRef.isFinishing)
        assertTrue("仍有其他闹钟在响时保持屏幕常亮", keepsScreenOn(activityRef))
        scenario.close()
    }
}
