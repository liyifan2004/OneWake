// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、SemanticsActions、mainClock）、Robolectric、ActivityScenario、MainActivity、RingActivity、appContainer()、AlarmIntents、core 包 Alarm/Mode/OutputChannel/SessionRecovery 与 java.time
// [OUTPUT]: 提供 M25 界面级会话健壮性测试：过期会话丢弃后的首页无幻影响铃、时效内会话重新拉起 RESUME 服务并在响铃页显示真实外放秒数、无活动会话时「我醒了」可清除首页响铃态、多闹钟合并展示与全部确认、RingActivity onNewIntent 完整重置状态
// [POS]: app 测试的 M25 界面契约。覆盖 10-设计改版规格 §19.1 与 §19.2 的首页、响铃页与 onNewIntent 行为。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.engine.SessionRecovery
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.platform.AlarmIntents
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M25SessionUiTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private fun alarm(
        id: String,
        hour: Int = 7,
        minute: Int = 30,
        label: String = "起床",
        days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
        mode: Mode = Mode.FALLBACK,
    ): Alarm = Alarm(
        id = id,
        hour = hour,
        minute = minute,
        days = days,
        enabled = true,
        label = label,
        mode = mode,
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
    fun expired_session_is_discarded_before_home_renders_without_phantom_ringing() {
        val expiredAlarm = alarm("m25-expired", hour = 22, minute = 15, label = "该起床了", days = emptySet())
        container.alarmRepository.saveAll(listOf(expiredAlarm))
        val oldStart = System.currentTimeMillis() - (10 + SessionRecovery.FALLBACK_GRACE_MINUTES + 2) * 60_000L
        container.sessionStore.startRingingSession(expiredAlarm.id, oldStart, OutputChannel.SPEAKER)
        container.sessionStore.recordSpeakerStarted(expiredAlarm.id, oldStart + 10 * 60_000L)
        drainStartedServices()

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()

            composeRule.onAllNodesWithText("正在响铃").assertCountEquals(0)
            composeRule.onAllNodesWithText("正在外放").assertCountEquals(0)
            val expiredEvents = container.eventLog.readAll().filter { it.type == SessionRecovery.EVENT_SESSION_EXPIRED }
            assertEquals(1, expiredEvents.size)
            assertEquals(expiredAlarm.id, expiredEvents.single().alarmId)
            assertEquals(SessionRecovery.EXPIRED_FALLBACK_PASSED, expiredEvents.single().detail)
            assertNull(container.sessionStore.activeRingingSessions().firstOrNull { it.alarmId == expiredAlarm.id })
            assertFalse(container.alarmRepository.loadAll().single().enabled)
            assertTrue(
                "过期会话不得再拉起响铃服务",
                drainStartedServices().none { it.action == AlarmIntents.ACTION_SERVICE_RESUME },
            )
        }
    }

    @Test
    fun fresh_session_restarts_service_and_ringing_page_shows_recovered_speaker_state() {
        val current = alarm("m25-fresh", days = emptySet())
        container.alarmRepository.saveAll(listOf(current))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(current.id, now - 60_000L, OutputChannel.SPEAKER)
        container.sessionStore.recordSpeakerStarted(current.id, now - 12_000L)
        drainStartedServices()

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()

            composeRule.onNodeWithText("正在响铃").assertIsDisplayed()
            composeRule.onNodeWithText("正在外放").assertIsDisplayed()
            val resumed = drainStartedServices().filter { it.action == AlarmIntents.ACTION_SERVICE_RESUME }
            assertEquals(1, resumed.size)
            assertEquals(current.id, resumed.single().getStringExtra(AlarmIntents.EXTRA_ALARM_ID))
        }

        val ringIntent = AlarmIntents.ringActivityIntent(application, current.id, OutputChannel.SPEAKER.name)
        ActivityScenario.launch<RingActivity>(ringIntent).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("正在外放").assertIsDisplayed()
            composeRule.onNodeWithText("已外放", substring = true).assertIsDisplayed()
            composeRule.onNodeWithContentDescription("我醒了").assertIsDisplayed()
        }
    }

    @Test
    fun confirm_without_active_session_still_clears_home_ringing_state() {
        val current = alarm("m25-confirm-clears")
        container.alarmRepository.saveAll(listOf(current))
        container.sessionStore.startRingingSession(current.id, System.currentTimeMillis() - 30_000L, OutputChannel.VIBRATE)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("正在响铃").assertIsDisplayed()
            drainStartedServices()

            container.sessionStore.clearRingingSession()

            holdOneSecond("我醒了")

            composeRule.onAllNodesWithText("正在响铃").assertCountEquals(0)
            composeRule.onAllNodesWithText("只震动，不出声").assertCountEquals(0)
            val started = drainStartedServices()
            assertTrue(started.any { it.action == AlarmIntents.ACTION_SERVICE_CONFIRM && it.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == current.id })
        }
    }

    @Test
    fun home_merges_overlapping_alarms_and_confirm_all_uses_service_action() {
        val first = alarm("m25-a", hour = 7, minute = 30, label = "起床")
        val second = alarm("m25-b", hour = 7, minute = 35, label = "开会")
        container.alarmRepository.saveAll(listOf(first, second))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(first.id, now - 120_000L, OutputChannel.SPEAKER)
        container.sessionStore.startRingingSession(second.id, now - 60_000L, OutputChannel.VIBRATE)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()

            composeRule.onNodeWithText("正在响铃").assertIsDisplayed()
            composeRule.onNodeWithText("还有 1 个闹钟在响").assertIsDisplayed()
            composeRule.onNodeWithText("07:35 · 开会 · 只震动，不出声").assertIsDisplayed()
            drainStartedServices()

            holdOneSecond("全部确认")

            val started = drainStartedServices()
            assertTrue(started.any { it.action == AlarmIntents.ACTION_SERVICE_CONFIRM_ALL })
        }
    }

    @Test
    fun ring_activity_merges_alarms_and_confirm_all_finishes_with_service_action() {
        val first = alarm("m25-ra", hour = 7, minute = 30, label = "起床")
        val second = alarm("m25-rb", hour = 7, minute = 35, label = "开会")
        container.alarmRepository.saveAll(listOf(first, second))
        val now = System.currentTimeMillis()
        container.sessionStore.startRingingSession(first.id, now - 120_000L, OutputChannel.VIBRATE)
        container.sessionStore.startRingingSession(second.id, now - 60_000L, OutputChannel.SPEAKER)
        drainStartedServices()

        val intent = Intent(application, RingActivity::class.java).apply {
            action = AlarmIntents.ACTION_OPEN_RING
            putExtra(AlarmIntents.EXTRA_ALARM_ID, first.id)
            putExtra(AlarmIntents.EXTRA_CHANNEL, OutputChannel.VIBRATE.name)
        }
        ActivityScenario.launch<RingActivity>(intent).use { scenario ->
            composeRule.waitForIdle()

            composeRule.onNodeWithText("07:30").assertIsDisplayed()
            composeRule.onNodeWithText("还有 1 个闹钟在响").assertIsDisplayed()
            composeRule.onNodeWithText("07:35 · 开会 · 正在外放").assertIsDisplayed()

            holdOneSecond("全部确认")

            scenario.onActivity { activity -> assertTrue("全部确认后响铃页必须结束", activity.isFinishing) }
            val started = drainStartedServices()
            assertTrue(started.any { it.action == AlarmIntents.ACTION_SERVICE_CONFIRM_ALL })
        }
    }

    @Test
    fun ring_activity_on_new_intent_resets_previous_alarm_state() {
        val first = alarm("m25-new-a", hour = 7, minute = 30, label = "起床")
        val second = alarm("m25-new-b", hour = 7, minute = 35, label = "开会")
        container.alarmRepository.saveAll(listOf(first, second))
        container.sessionStore.startRingingSession(first.id, System.currentTimeMillis() - 60_000L, OutputChannel.VIBRATE)
        val firstIntent = Intent(application, RingActivity::class.java).apply {
            action = AlarmIntents.ACTION_OPEN_RING
            putExtra(AlarmIntents.EXTRA_ALARM_ID, first.id)
            putExtra(AlarmIntents.EXTRA_CHANNEL, OutputChannel.VIBRATE.name)
        }

        ActivityScenario.launch<RingActivity>(firstIntent).use { scenario ->
            composeRule.waitForIdle()
            composeRule.onNodeWithText("07:30").assertIsDisplayed()
            composeRule.onNodeWithText("只震动，不出声").assertIsDisplayed()

            container.sessionStore.clearRingingSession(first.id)
            container.sessionStore.startRingingSession(second.id, System.currentTimeMillis() - 5_000L, OutputChannel.SPEAKER)
            scenario.onActivity { activity ->
                activity.onNewIntent(AlarmIntents.ringActivityIntent(application, second.id, OutputChannel.SPEAKER.name))
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithText("07:35").assertIsDisplayed()
            composeRule.onNodeWithText("正在外放").assertIsDisplayed()
            composeRule.onAllNodesWithText("只震动，不出声").assertCountEquals(0)
        }
    }
}
