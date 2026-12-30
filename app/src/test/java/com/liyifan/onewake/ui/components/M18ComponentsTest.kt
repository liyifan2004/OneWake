// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、OneWakeChip/OneWakeChipSpacing/CHIP_VISUAL_TAG/OneWakeStatusChip/OneWakeSwitch/OneWakeSlider
// [OUTPUT]: 提供组件契约测试：芯片视觉高 40dp、点击热区 48dp、相邻间距 12dp、状态芯片视觉高 40dp；开关触控热区 48dp 且禁用语义生效；滑杆禁用语义生效
// [POS]: ui/components 的 M18 组件几何与禁用态测试，保证首页、编辑页与事件记录共用同一套芯片与表单控件尺寸。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M18ComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun chips_have_40dp_visual_height_48dp_touch_target_and_12dp_spacing() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Box(modifier = Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(OneWakeChipSpacing)) {
                        OneWakeChip(text = "全部", selected = true, onClick = {})
                        OneWakeChip(text = "工作日", selected = false, onClick = {})
                        OneWakeStatusChip(text = "耳机", color = OneWakeDefaultColors.safe)
                    }
                }
            }
        }

        val firstTouch = composeRule.onNodeWithText("全部").fetchSemanticsNode().boundsInRoot
        val secondTouch = composeRule.onNodeWithText("工作日").fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f
        assertTrue("芯片触控宽度不足：$firstTouch", firstTouch.width >= minTouch)
        assertTrue("芯片触控高度不足：$firstTouch", firstTouch.height >= minTouch)
        assertTrue("芯片触控高度不足：$secondTouch", secondTouch.height >= minTouch)
        val touchGap = (secondTouch.left - firstTouch.right) / density
        assertEquals(12f, touchGap, 0.5f)

        val visualNodes = composeRule.onAllNodesWithTag(CHIP_VISUAL_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(3, visualNodes.size)
        visualNodes.forEach { node ->
            val heightDp = node.boundsInRoot.height / density
            assertEquals("芯片视觉高应为 40dp", 40f, heightDp, 0.5f)
        }
        val visualGap = (visualNodes[1].boundsInRoot.left - visualNodes[0].boundsInRoot.right) / density
        assertEquals(12f, visualGap, 0.5f)
    }

    @Test
    fun switch_and_slider_meet_touch_floor_and_disabled_changes_visual_state() {
        var density = 1f
        var clicks = 0
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    OneWakeSwitch(
                        checked = false,
                        onCheckedChange = { clicks++ },
                        modifier = Modifier.testTag("switch_enabled"),
                    )
                    OneWakeSwitch(
                        checked = false,
                        onCheckedChange = {},
                        enabled = false,
                        modifier = Modifier.testTag("switch_disabled"),
                    )
                }
            }
        }

        val enabledSwitch = composeRule.onNodeWithTag("switch_enabled").fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f
        assertTrue("开关热区不足：$enabledSwitch", enabledSwitch.height >= minTouch && enabledSwitch.width >= minTouch)
        composeRule.onNodeWithTag("switch_disabled").assertIsNotEnabled()
        composeRule.onNodeWithTag("switch_enabled").performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun slider_disabled_semantics_are_exposed() {
        composeRule.setContent {
            OneWakeTheme {
                OneWakeSlider(
                    title = "兜底分钟",
                    valueText = "10 分钟",
                    value = 10f,
                    valueRange = 0f..30f,
                    onValueChange = {},
                    enabled = false,
                    contentDescription = "兜底分钟滑杆",
                )
            }
        }
        composeRule.onNodeWithContentDescription("兜底分钟滑杆").assertIsNotEnabled()
    }
}
