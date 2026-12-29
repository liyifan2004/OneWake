// [INPUT]: 依赖 Compose UI Test（createAndroidComposeRule<MainActivity>）、Robolectric、MainActivity 与 ActivityScenario.recreate
// [OUTPUT]: 提供测试：配置变更（重建 Activity）后当前页面（经设置进入权限引导）与编辑草稿（空状态新建入口）保留
// [POS]: app 测试的旋转/配置变更状态保留测试。通过 ActivityScenario.recreate 模拟屏幕旋转。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ConfigChangeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun current_screen_is_retained_after_recreation() {
        composeRule.onNodeWithContentDescription("设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("权限引导").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("还差", substring = true).assertExists()

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("还差", substring = true).assertExists()
    }

    @Test
    fun editing_draft_is_retained_after_recreation() {
        composeRule.onNodeWithText("新建闹钟").performClick()
        composeRule.onNodeWithText("新建闹钟").assertExists()
        composeRule.onNode(hasSetTextAction()).performTextInput("旋转保留草稿")

        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("新建闹钟").assertExists()
        composeRule.onNodeWithText("旋转保留草稿").assertExists()
    }
}
