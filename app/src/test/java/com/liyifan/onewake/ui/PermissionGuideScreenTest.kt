// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、PermissionGuideScreen 与 PermissionGuideItem
// [OUTPUT]: 提供权限页测试：汇总只统计必需项并写明缺失项名称、可选项标「可选」且不计入「还差 N 项」、必需项全授予完成态「必需权限已全部授予」、必需/可选分组、已授予项显示 ✓ 且不显示按钮、未授予项显示「去设置」次按钮（48dp 高）且与标题/说明同左缘
// [POS]: ui 组件测试。验证 10-设计改版规格 §15.1 E 的权限页汇总语义与触达门槛。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class PermissionGuideScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun partial_grant_counts_required_only_names_missing_and_marks_optional() {
        var actionIndex = -1
        var density = 1f
        val items = listOf(
            item("精确闹钟", "准点响铃", granted = true),
            item("通知", "响铃与提醒", granted = false),
            item("全屏通知", "未授予时锁屏不弹窗", granted = false),
            item("后台运行（电池优化）", "允许后台运行，闹钟不被中断", granted = false),
            item("蓝牙耳机", "识别耳机", granted = false, required = false),
        )
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                PermissionGuideScreen(
                    items = items,
                    onBack = {},
                    onAction = { actionIndex = it },
                )
            }
        }

        composeRule.onNodeWithText("还差 3 项").assertIsDisplayed()
        composeRule.onNodeWithText("通知、全屏通知、后台运行（电池优化）").assertIsDisplayed()
        composeRule.onAllNodesWithText("蓝牙耳机").assertCountEquals(1)
        composeRule.onNodeWithText("必需").assertIsDisplayed()
        composeRule.onAllNodesWithText("可选").assertCountEquals(2)
        composeRule.onNodeWithText("未授予时锁屏不弹窗").assertIsDisplayed()
        composeRule.onNodeWithText("允许后台运行，闹钟不被中断").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescription("已授予").assertCountEquals(1)
        composeRule.onAllNodesWithText("未授予").assertCountEquals(4)
        composeRule.onAllNodesWithText("去设置").assertCountEquals(4)

        val buttons = composeRule.onAllNodesWithText("去设置")
        val firstButton = buttons[0].fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f
        assertTrue("去设置热区不足：$firstButton", firstButton.height >= minTouch && firstButton.width >= minTouch)
        assertTrue("去设置应为 48dp 次按钮：$firstButton", firstButton.height <= 48f * density + 1f)
        val titleLeft = composeRule.onNodeWithText("通知").fetchSemanticsNode().boundsInRoot.left
        val descLeft = composeRule.onNodeWithText("响铃与提醒").fetchSemanticsNode().boundsInRoot.left
        assertEquals(titleLeft, descLeft)
        assertEquals(titleLeft, firstButton.left)
        val descBottom = composeRule.onNodeWithText("响铃与提醒").fetchSemanticsNode().boundsInRoot.bottom
        val rowGap = firstButton.top - descBottom
        assertTrue("说明与按钮间距应为 6dp：${rowGap / density}dp", kotlin.math.abs(rowGap - 6f * density) <= 1.5f * density)
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)
        buttons[0].performClick()
        assertEquals(1, actionIndex)
    }

    @Test
    fun optional_missing_is_not_counted_and_required_all_granted_shows_complete_state() {
        val items = listOf(
            item("精确闹钟", "准点响铃", granted = true),
            item("通知", "响铃与提醒", granted = true),
            item("全屏通知", "未授予时锁屏不弹窗", granted = true),
            item("后台运行（电池优化）", "允许后台运行，闹钟不被中断", granted = true),
            item("蓝牙耳机", "识别耳机", granted = false, required = false),
        )
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(items = items, onBack = {}, onAction = {})
            }
        }

        composeRule.onNodeWithText("必需权限已全部授予").assertIsDisplayed()
        composeRule.onAllNodesWithText("还差", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("去设置").assertCountEquals(1)
        composeRule.onAllNodesWithText("未授予").assertCountEquals(1)
        composeRule.onAllNodesWithContentDescription("已授予").assertCountEquals(4)
    }

    @Test
    fun all_granted_shows_complete_state_and_no_buttons() {
        val items = listOf(
            item("精确闹钟", "准点响铃", granted = true),
            item("通知", "响铃与提醒", granted = true),
            item("全屏通知", "未授予时锁屏不弹窗", granted = true),
            item("后台运行（电池优化）", "允许后台运行，闹钟不被中断", granted = true),
            item("蓝牙耳机", "识别耳机", granted = true, required = false),
        )
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(items = items, onBack = {}, onAction = {})
            }
        }

        composeRule.onNodeWithText("必需权限已全部授予").assertIsDisplayed()
        composeRule.onAllNodesWithText("还差", substring = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("去设置").assertCountEquals(0)
        composeRule.onAllNodesWithContentDescription("已授予").assertCountEquals(5)
    }

    private fun item(
        title: String,
        description: String,
        granted: Boolean,
        required: Boolean = true,
    ): PermissionGuideItem = PermissionGuideItem(
        title = title,
        description = description,
        granted = granted,
        actionLabel = "去设置",
        required = required,
    )
}
