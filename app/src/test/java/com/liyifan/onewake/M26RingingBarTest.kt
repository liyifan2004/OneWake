// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、SemanticsActions、mainClock）、Robolectric、ActivityScenario、MainActivity、appContainer()、AlarmIntents、core 包 Alarm/Mode/OutputChannel 与 ui 包 RINGING_STATUS_BAR_TAG/EDIT_HEADER_TAG
// [OUTPUT]: 提供 M26 二级页响铃状态条测试：设置页、编辑页、权限页与事件记录页在响铃期间显示对应通道文案与「我醒了」、不遮挡返回/保存/去设置/清空记录、出现消失不重排编辑页、长按 1 秒「我醒了」发送确认并清除响铃态，首页不显示重复状态条
// [POS]: app 测试的 M26 F-07 二级页状态条契约。覆盖 10-设计改版规格 §20.2 的任意二级页可见响铃条与确认入口。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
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
import com.liyifan.onewake.ui.EDIT_HEADER_TAG
import com.liyifan.onewake.ui.RINGING_STATUS_BAR_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.DayOfWeek

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M26RingingBarTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private fun alarm(id: String, hour: Int = 7, minute: Int = 30): Alarm = Alarm(
        id = id,
        hour = hour,
        minute = minute,
        days = setOf(DayOfWeek.MONDAY),
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
    )

    private fun alarmClock(alarm: Alarm): String = "%02d:%02d".format(alarm.hour, alarm.minute)

    private fun startSession(alarm: Alarm, channel: OutputChannel) {
        container.sessionStore.startRingingSession(alarm.id, System.currentTimeMillis() - 30_000L, channel)
    }

    private fun broadcastRingStateChanged(alarm: Alarm, channel: OutputChannel) {
        application.sendBroadcast(
            Intent(AlarmIntents.ACTION_RING_STATE_CHANGED).apply {
                setPackage(application.packageName)
                putExtra(AlarmIntents.EXTRA_ALARM_ID, alarm.id)
                putExtra(AlarmIntents.EXTRA_CHANNEL, channel.name)
                putExtra(AlarmIntents.EXTRA_RINGING, true)
            },
        )
    }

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

    private fun assertConfirmWorksAndClearsBar(alarm: Alarm) {
        drainStartedServices()
        container.sessionStore.clearRingingSession(alarm.id)
        holdOneSecond("我醒了")
        val started = drainStartedServices()
        assertTrue(
            "响铃条「我醒了」必须发送确认动作：$started",
            started.any {
                it.action == AlarmIntents.ACTION_SERVICE_CONFIRM &&
                    it.getStringExtra(AlarmIntents.EXTRA_ALARM_ID) == alarm.id
            },
        )
        assertTrue(composeRule.onAllNodesWithText("正在响铃 ·", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun settings_shows_ringing_bar_clear_of_back_and_confirm_is_usable() {
        val current = alarm("m26-bar-settings")
        container.alarmRepository.saveAll(listOf(current))
        startSession(current, OutputChannel.VIBRATE)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("设置").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("软件更新").assertIsDisplayed()

            composeRule.onNodeWithText("正在响铃 · 只震动").assertIsDisplayed()
            val bar = composeRule.onNodeWithTag(RINGING_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
            val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
            assertTrue("设置页返回被响铃条遮挡：back=$back bar=$bar", back.bottom <= bar.top)

            assertConfirmWorksAndClearsBar(current)
            composeRule.onNodeWithText("软件更新").assertIsDisplayed()
        }
    }

    @Test
    fun edit_shows_ringing_bar_without_reflow_or_covering_save_and_confirm_is_usable() {
        val current = alarm("m26-bar-edit")
        container.alarmRepository.saveAll(listOf(current))

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onAllNodesWithText(alarmClock(current))[1].performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("编辑闹钟").assertIsDisplayed()

            val headerBefore = composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot
            val saveBefore = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot

            startSession(current, OutputChannel.SPEAKER)
            broadcastRingStateChanged(current, OutputChannel.SPEAKER)
            composeRule.waitForIdle()

            composeRule.onNodeWithText("正在响铃 · 正在外放").assertIsDisplayed()
            val bar = composeRule.onNodeWithTag(RINGING_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
            assertEquals(
                "响铃条出现不得引起编辑页重排",
                headerBefore,
                composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot,
            )
            assertEquals(
                "响铃条出现不得移动保存按钮",
                saveBefore,
                composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot,
            )
            val save = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
            val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
            assertTrue("编辑页保存被响铃条遮挡：save=$save bar=$bar", save.bottom <= bar.top)
            assertTrue("编辑页返回被响铃条遮挡：back=$back bar=$bar", back.bottom <= bar.top)

            assertConfirmWorksAndClearsBar(current)
            composeRule.onNodeWithText("编辑闹钟").assertIsDisplayed()
            assertEquals(
                "响铃条消失不得引起编辑页重排",
                headerBefore,
                composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot,
            )
        }
    }

    @Test
    fun permissions_shows_ringing_bar_clear_of_back_and_settings_action() {
        val current = alarm("m26-bar-permissions")
        container.alarmRepository.saveAll(listOf(current))
        startSession(current, OutputChannel.HEADPHONE)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("设置").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("权限引导").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithText("正在响铃 · 耳机").assertIsDisplayed()
            val bar = composeRule.onNodeWithTag(RINGING_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
            val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
            val action = composeRule.onAllNodesWithText("去设置")[0].fetchSemanticsNode().boundsInRoot
            assertTrue("权限页返回被响铃条遮挡：back=$back bar=$bar", back.bottom <= bar.top)
            assertTrue("权限页去设置被响铃条遮挡：action=$action bar=$bar", action.bottom <= bar.top)

            assertConfirmWorksAndClearsBar(current)
        }
    }

    @Test
    fun events_shows_ringing_bar_clear_of_back_and_clear_action() {
        val current = alarm("m26-bar-events")
        container.alarmRepository.saveAll(listOf(current))
        container.eventLog.record("ALARM_SAVED", current.id)
        startSession(current, OutputChannel.SPEAKER)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("设置").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("事件记录").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithText("正在响铃 · 正在外放").assertIsDisplayed()
            val bar = composeRule.onNodeWithTag(RINGING_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
            val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
            val clear = composeRule.onNodeWithText("清空记录").fetchSemanticsNode().boundsInRoot
            assertTrue("事件页返回被响铃条遮挡：back=$back bar=$bar", back.bottom <= bar.top)
            assertTrue("事件页清空记录被响铃条遮挡：clear=$clear bar=$bar", clear.bottom <= bar.top)

            assertConfirmWorksAndClearsBar(current)
        }
    }

    @Test
    fun home_uses_ringing_card_instead_of_status_bar() {
        val current = alarm("m26-bar-home")
        container.alarmRepository.saveAll(listOf(current))
        startSession(current, OutputChannel.VIBRATE)

        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("正在响铃").assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithText("正在响铃 ·", substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(
                "首页不应叠出二级页状态条",
                runCatching { composeRule.onNodeWithTag(RINGING_STATUS_BAR_TAG).fetchSemanticsNode() }.isFailure,
            )
        }
    }
}
