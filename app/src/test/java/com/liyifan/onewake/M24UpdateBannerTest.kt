// [INPUT]: 依赖 Compose UI Test（createEmptyComposeRule、onNodeWithTag、onAllNodesWithText、performSemanticsAction）、Robolectric（AndroidJUnit4、@Config）、ActivityScenario、MainActivity、appContainer()、core 包 Alarm/Mode、update 包 UpdateSnapshot/UpdateStatus/UpdatePromptPolicy、AlarmEditScreen.EDIT_HEADER_TAG/EDIT_SCROLL_TAG 与 UpdateBanner.UPDATE_BANNER_TAG
// [OUTPUT]: 提供 M24 F-01 测试：横幅存在时编辑页保存/返回不被遮挡且可点保存、首页 FAB 不被遮挡、横幅出现消失不引起编辑页重排、AVAILABLE 态可用「稍后」「忽略此版本」关闭且关闭后重开不再自动弹出、横幅可见时滚动内容末尾追加等于横幅高度的内边距使最后一项滚到横幅上方
// [POS]: app 测试的 M24 更新横幅回归契约。覆盖 10-设计改版规格 §18.1 的底部队列浮层、AVAILABLE 关闭语义与末尾内边距。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import android.app.Application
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
import com.liyifan.onewake.ui.EDIT_HEADER_TAG
import com.liyifan.onewake.ui.EDIT_SCROLL_TAG
import com.liyifan.onewake.ui.UPDATE_BANNER_TAG
import com.liyifan.onewake.update.UpdatePromptPolicy
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M24UpdateBannerTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val application: Application = ApplicationProvider.getApplicationContext()
    private val container = application.appContainer()

    private fun availableSnapshot(version: String = "0.3.0"): UpdateSnapshot = UpdateSnapshot(
        status = UpdateStatus.AVAILABLE,
        availableVersion = version,
        availableTag = "v$version",
    )

    @Test
    fun banner_on_edit_keeps_save_and_back_visible_clickable_and_home_fab_clear() {
        container.updateStore.replace(availableSnapshot())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("新建闹钟").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertIsDisplayed()

        val banner = composeRule.onNodeWithTag(UPDATE_BANNER_TAG).fetchSemanticsNode().boundsInRoot
        val save = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("保存被横幅遮挡：save=$save banner=$banner", save.bottom <= banner.top)
        assertTrue("返回被横幅遮挡：back=$back banner=$banner", back.bottom <= banner.top)

        composeRule.onNodeWithText("保存").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
        assertEquals(1, container.alarmRepository.loadAll().size)

        val fab = composeRule.onNodeWithContentDescription("新建闹钟").fetchSemanticsNode().boundsInRoot
        val homeBanner = composeRule.onNodeWithTag(UPDATE_BANNER_TAG).fetchSemanticsNode().boundsInRoot
        assertTrue("首页新建按钮被横幅遮挡：fab=$fab banner=$homeBanner", homeBanner.bottom <= fab.top)
        scenario.close()
    }

    @Test
    fun banner_appearance_and_disappearance_do_not_reflow_edit_page() {
        container.updateStore.replace(UpdateSnapshot(status = UpdateStatus.IDLE))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("新建闹钟").performClick()
        composeRule.waitForIdle()

        val headerBefore = composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot
        val saveBefore = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        val hintBefore = composeRule.onNodeWithText("点击修改").fetchSemanticsNode().boundsInRoot

        composeRule.runOnIdle { container.updateStore.replace(availableSnapshot()) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertIsDisplayed()
        assertEquals(headerBefore, composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot)
        assertEquals(saveBefore, composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot)
        assertEquals(hintBefore, composeRule.onNodeWithText("点击修改").fetchSemanticsNode().boundsInRoot)

        composeRule.runOnIdle { container.updateStore.replace(UpdateSnapshot(status = UpdateStatus.IDLE)) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertDoesNotExist()
        assertEquals(headerBefore, composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot)
        assertEquals(saveBefore, composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot)
        assertEquals(hintBefore, composeRule.onNodeWithText("点击修改").fetchSemanticsNode().boundsInRoot)
        scenario.close()
    }

    @Test
    fun visible_banner_adds_trailing_content_padding_so_last_item_clears_banner() {
        val alarm = Alarm(
            id = "m24-inset",
            hour = 7,
            minute = 30,
            days = emptySet(),
            enabled = true,
            label = "起床",
            mode = Mode.FALLBACK,
        )
        container.alarmRepository.saveAll(listOf(alarm))
        container.updateStore.replace(UpdateSnapshot(status = UpdateStatus.IDLE))
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("%02d:%02d".format(alarm.hour, alarm.minute))[1].performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("编辑闹钟").assertIsDisplayed()
        scrollEditToEnd()
        val deleteWithoutBanner = composeRule.onNodeWithText("删除闹钟").fetchSemanticsNode().boundsInRoot

        composeRule.runOnIdle { container.updateStore.replace(availableSnapshot()) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertIsDisplayed()
        scrollEditToEnd()
        val banner = composeRule.onNodeWithTag(UPDATE_BANNER_TAG).fetchSemanticsNode().boundsInRoot
        val deleteWithBanner = composeRule.onNodeWithText("删除闹钟").fetchSemanticsNode().boundsInRoot
        assertTrue("滚动末尾内容被横幅遮挡：delete=$deleteWithBanner banner=$banner", deleteWithBanner.bottom <= banner.top)
        val bannerHeight = banner.bottom - banner.top
        val shiftedUp = deleteWithoutBanner.bottom - deleteWithBanner.bottom
        val density = application.resources.displayMetrics.density
        assertTrue(
            "末尾内边距应等于横幅高度：上移 ${shiftedUp / density}dp，横幅高 ${bannerHeight / density}dp",
            kotlin.math.abs(shiftedUp - bannerHeight) <= 2f * density,
        )
        scenario.close()
    }

    private fun scrollEditToEnd() {
        composeRule.onNodeWithTag(EDIT_SCROLL_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        composeRule.waitForIdle()
    }

    @Test
    fun available_banner_later_and_ignore_dismiss_and_stay_dismissed_after_reopen() {
        container.updateStore.replace(availableSnapshot())
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("稍后").assertIsDisplayed()
        composeRule.onNodeWithText("忽略此版本").assertIsDisplayed()
        composeRule.onNodeWithText("稍后").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertDoesNotExist()
        val snoozed = container.updateStore.current()
        assertEquals("0.3.0", snoozed.snoozedVersion)
        assertFalse(UpdatePromptPolicy.decide(snoozed, System.currentTimeMillis(), false, true).showBanner)

        composeRule.runOnIdle { container.updateStore.replace(availableSnapshot()) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("忽略此版本").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertDoesNotExist()
        val ignored = container.updateStore.current()
        assertEquals("0.3.0", ignored.skippedVersion)
        assertFalse(UpdatePromptPolicy.decide(ignored, System.currentTimeMillis(), false, true).showBanner)
        assertFalse(UpdatePromptPolicy.autoCheckRespectsSkipped("0.3.0", ignored.skippedVersion))
        scenario.close()

        val reopened = ActivityScenario.launch(MainActivity::class.java)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发现新版本 0.3.0").assertDoesNotExist()
        reopened.close()
    }
}
