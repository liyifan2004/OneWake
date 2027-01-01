// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、onNodeWithTag、fetchSemanticsNode）、Robolectric（AndroidJUnit4、@Config、Shadows）、ActivityScenario、MainActivity、appContainer()、core 包 Alarm/Mode、ui 包 EDIT_HEADER_TAG/LIGHT_WAKE_STATUS_BAR_TAG、LightWakeEvents 与 android.provider.Settings
// [OUTPUT]: 提供 M24 光唤醒进行中页内状态条测试：设置页、编辑页、权限页与事件记录页显示「光唤醒中 · 还有 N 分钟响铃」与「停止光唤醒」、不遮挡返回/保存/去设置/清空记录且可点、状态条出现与消失不引起编辑页重排、停止后状态条消失且会话结束
// [POS]: app 测试的 M24 光唤醒页内状态条回归契约。覆盖 10-设计改版规格 §18.3 的设置页/编辑页/权限页/事件记录页紧凑状态条。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.platform.LightWakeEvents
import com.liyifan.onewake.ui.EDIT_HEADER_TAG
import com.liyifan.onewake.ui.LIGHT_WAKE_STATUS_BAR_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M24LightWakeBarTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    @Before
    fun setUp() {
        Shadows.shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun alarmStartingInMinutes(id: String, minutesAhead: Long, leadMinutes: Int = 5): Alarm {
        val target = Instant.ofEpochMilli(System.currentTimeMillis() + minutesAhead * 60_000L)
            .atZone(ZoneId.systemDefault())
        return Alarm(
            id = id,
            hour = target.hour,
            minute = target.minute,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
            lightWakeEnabled = true,
            lightWakeLeadMinutes = leadMinutes,
        )
    }

    private fun alarmClock(alarm: Alarm): String = "%02d:%02d".format(alarm.hour, alarm.minute)

    private fun startSession(alarm: Alarm) {
        container.lightWake.start(alarm, System.currentTimeMillis() - 60_000L, 5 * 60_000L)
    }

    @Test
    fun settings_shows_compact_light_wake_bar_clear_of_back_and_stop_ends_session() {
        val alarm = alarmStartingInMinutes("m24-bar-settings", minutesAhead = 3)
        container.alarmRepository.saveAll(listOf(alarm))
        startSession(alarm)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()

        composeRule.onNodeWithText("光唤醒中 · 还有", substring = true).assertIsDisplayed()
        val bar = composeRule.onNodeWithTag(LIGHT_WAKE_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("设置页返回被状态条遮挡：back=$back bar=$bar", back.bottom <= bar.top)

        composeRule.onNodeWithText("停止光唤醒").performClick()
        composeRule.waitForIdle()
        assertNull(container.lightWake.activeSession())
        composeRule.onNodeWithText("光唤醒中", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()
        val ended = container.eventLog.readAll()
            .lastOrNull { it.type == LightWakeEvents.ENDED && it.alarmId == alarm.id }
        assertEquals(LightWakeEvents.END_STOPPED, ended?.detail)

        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
        scenario.close()
    }

    @Test
    fun edit_shows_compact_light_wake_bar_without_reflow_or_covering_save() {
        val alarm = alarmStartingInMinutes("m24-bar-edit", minutesAhead = 3)
        container.alarmRepository.saveAll(listOf(alarm))

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText(alarmClock(alarm))[1].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("编辑闹钟").assertIsDisplayed()

        val headerBefore = composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot
        val saveBefore = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot

        startSession(alarm)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒中 · 还有", substring = true).assertIsDisplayed()
        val bar = composeRule.onNodeWithTag(LIGHT_WAKE_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
        assertEquals("状态条出现不得引起编辑页重排", headerBefore, composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot)
        assertEquals("状态条出现不得移动保存按钮", saveBefore, composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot)
        val save = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("编辑页保存被状态条遮挡：save=$save bar=$bar", save.bottom <= bar.top)
        assertTrue("编辑页返回被状态条遮挡：back=$back bar=$bar", back.bottom <= bar.top)

        container.lightWake.stop(alarm.id, LightWakeEvents.END_STOPPED)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒中", substring = true).assertDoesNotExist()
        assertEquals("状态条消失不得引起编辑页重排", headerBefore, composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot)
        assertEquals(saveBefore, composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot)

        startSession(alarm)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("光唤醒中 · 还有", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("保存").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
        assertEquals(1, container.alarmRepository.loadAll().size)
        scenario.close()
    }

    @Test
    fun permissions_shows_compact_light_wake_bar_clear_of_back_and_settings_action() {
        val alarm = alarmStartingInMinutes("m24-bar-permissions", minutesAhead = 3)
        container.alarmRepository.saveAll(listOf(alarm))
        startSession(alarm)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("权限引导").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("光唤醒中 · 还有", substring = true).assertIsDisplayed()
        val bar = composeRule.onNodeWithTag(LIGHT_WAKE_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val action = composeRule.onAllNodesWithText("去设置")[0].fetchSemanticsNode().boundsInRoot
        assertTrue("权限页返回被状态条遮挡：back=$back bar=$bar", back.bottom <= bar.top)
        assertTrue("权限页去设置被状态条遮挡：action=$action bar=$bar", action.bottom <= bar.top)

        composeRule.onAllNodesWithText("去设置")[0].performClick()
        scenario.onActivity { activity ->
            val intent = Shadows.shadowOf(activity).nextStartedActivity
            assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, intent?.action)
        }
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()
        scenario.close()
    }

    @Test
    fun events_shows_compact_light_wake_bar_clear_of_back_and_clear_action() {
        val alarm = alarmStartingInMinutes("m24-bar-events", minutesAhead = 3)
        container.alarmRepository.saveAll(listOf(alarm))
        startSession(alarm)

        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("事件记录").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("光唤醒中 · 还有", substring = true).assertIsDisplayed()
        val bar = composeRule.onNodeWithTag(LIGHT_WAKE_STATUS_BAR_TAG).fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val clear = composeRule.onNodeWithText("清空记录").fetchSemanticsNode().boundsInRoot
        assertTrue("事件页返回被状态条遮挡：back=$back bar=$bar", back.bottom <= bar.top)
        assertTrue("事件页清空记录被状态条遮挡：clear=$clear bar=$bar", clear.bottom <= bar.top)

        composeRule.onNodeWithText("清空记录").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("清空事件记录？").assertIsDisplayed()
        composeRule.onNodeWithText("取消").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("返回").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("软件更新").assertIsDisplayed()
        scenario.close()
    }
}
