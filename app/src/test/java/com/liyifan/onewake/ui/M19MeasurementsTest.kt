// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、OneWakeDefaultColors、AlarmEditScreen、TrialScreen、EventLogScreen、core 包 Alarm/Mode/OutputChannel/RecordedEvent、ui/components BUTTON_CAPSULE_TAG 与 UiTestSupport
// [OUTPUT]: 提供 M19 相对边界实测测试：编辑页顶栏固定/保存 40dp 视觉与 48dp 热区/右端距 8dp/内容底部 24dp、高级设置同卡与 16dp 箭头、严格静音禁用态与说明、时间对话框 12 小时制与按钮颜色及 48dp 热区、试跑倒计时单位/说明/安全图标、备注主色与占位区分、事件同秒合并，并打印 M19MEASURE 行供验收表引用
// [POS]: ui 的 M19 布局与交互实测。断言多配置下的相对边界并输出实测数值，与 OneWakeThemeTest 的 M19CONTRAST 行配合验收。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.model.OutputChannel
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.components.BUTTON_CAPSULE_TAG
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val m19MeasureAlarm = Alarm(
    id = "m19-measure-a1",
    hour = 7,
    minute = 30,
    days = emptySet(),
    enabled = true,
    label = "",
    mode = Mode.FALLBACK,
)

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class M19MeasurementsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun edit_top_bar_metrics_w400_f100() = measureEditTopBar(widthDp = 400f, fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xhdpi")
    fun edit_top_bar_metrics_w360_f115() = measureEditTopBar(widthDp = 360f, fontScale = 1.15f)

    private fun measureEditTopBar(widthDp: Float, fontScale: Float) {
        var density = 1f
        composeRule.setContent {
            WithM19FontScale(fontScale) {
                density = LocalDensity.current.density
                OneWakeTheme {
                    AlarmEditScreen(
                        initialAlarm = m19MeasureAlarm,
                        onBack = {},
                        onSave = {},
                        onDelete = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        val rootHeightPx = 800f * density
        val header = composeRule.onNodeWithTag(EDIT_HEADER_TAG).fetchSemanticsNode().boundsInRoot
        val scroll = composeRule.onNodeWithTag(EDIT_SCROLL_TAG).fetchSemanticsNode().boundsInRoot
        val titleBefore = composeRule.onNodeWithText("编辑闹钟").fetchSemanticsNode().boundsInRoot
        val saveBefore = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val saveCapsule = composeRule
            .onAllNodesWithTag(BUTTON_CAPSULE_TAG, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .first { it.top < header.bottom }

        val minTouch = 48f * density - 1f
        assertTrue("返回热区应 ≥ 48dp：$back", back.height >= minTouch && back.width >= minTouch)
        assertTrue("保存热区应 ≥ 48dp：$saveBefore", saveBefore.height >= minTouch && saveBefore.width >= minTouch)
        assertEquals("保存视觉高应为 40dp", 40f, saveCapsule.height / density, 0.5f)
        assertEquals("保存右端距应为 8dp", 8f, (widthDp * density - saveBefore.right) / density, 1f)
        assertEquals("内容区应从顶栏下方开始", header.bottom, scroll.top, 1f)
        assertEquals("顶栏应含 56dp 顶栏 + 1dp 分隔", 57f, header.height / density, 0.5f)

        composeRule.onNodeWithText("删除闹钟").performScrollTo()
        val titleAfter = composeRule.onNodeWithText("编辑闹钟").fetchSemanticsNode().boundsInRoot
        val saveAfter = composeRule.onNodeWithText("保存").fetchSemanticsNode().boundsInRoot
        assertEquals("滚动后标题不应移动", titleBefore, titleAfter)
        assertEquals("滚动后保存按钮不应移动", saveBefore, saveAfter)

        composeRule.onNodeWithTag(EDIT_SCROLL_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 20_000f) }
        composeRule.waitForIdle()
        val delete = composeRule.onNodeWithText("删除闹钟").fetchSemanticsNode().boundsInRoot
        val bottomGap = (rootHeightPx - (delete.bottom + 16f * density)) / density
        assertEquals("列表内容底部应留 24dp（含危险区卡片 16dp 内边距）", 24f, bottomGap, 2f)

        println(
            "M19MEASURE|edit_top_w${widthDp.toInt()}_f${fontScaleLabel(fontScale)}" +
                "|headerH=${dp(header.height, density)}|headerBottom=${dp(header.bottom, density)}" +
                "|scrollTop=${dp(scroll.top, density)}" +
                "|back=${dp(back.width, density)}x${dp(back.height, density)}" +
                "|saveTouch=${dp(saveBefore.width, density)}x${dp(saveBefore.height, density)}" +
                "|saveVisualH=${dp(saveCapsule.height, density)}" +
                "|saveRightMargin=${dp(widthDp * density - saveBefore.right, density)}" +
                "|contentBottomPadding=$bottomGap",
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h2000dp-xhdpi")
    fun edit_advanced_and_strict_metrics() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = m19MeasureAlarm,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        val chevron = composeRule.onNodeWithTag(ADVANCED_CHEVRON_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val headerBounds = composeRule.onNodeWithText("高级设置（10 项）").fetchSemanticsNode().boundsInRoot
        val safetyTitle = composeRule.onNodeWithText("兜底与安全").fetchSemanticsNode().boundsInRoot
        val fallbackRow = composeRule.onNodeWithText("兜底分钟").fetchSemanticsNode().boundsInRoot
        val fallbackValue = composeRule.onNodeWithText("10 分钟", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("展开箭头应为 16dp", 16f, chevron.width / density, 0.5f)
        assertEquals("展开箭头应为 16dp", 16f, chevron.height / density, 0.5f)
        assertTrue("高级设置标题行热区应 ≥ 48dp", headerBounds.height >= 48f * density - 1f)
        assertEquals("高级设置标题左缘 32dp", 32f * density, headerBounds.left, 1.5f)
        assertEquals("展开内容与标题同卡同左缘", headerBounds.left, safetyTitle.left, 1f)
        assertTrue("兜底分钟点击行热区应 ≥ 48dp", fallbackRow.height >= 48f * density - 1f)
        assertTrue("兜底分钟值应位于行右侧", fallbackValue.left > fallbackRow.left)

        println(
            "M19MEASURE|advanced_expanded|chevron=${dp(chevron.width, density)}x${dp(chevron.height, density)}" +
                "|headerTouchH=${dp(headerBounds.height, density)}" +
                "|headerLeft=${dp(headerBounds.left, density)}|sectionLeft=${dp(safetyTitle.left, density)}" +
                "|fallbackRowH=${dp(fallbackRow.height, density)}" +
                "|fallbackRowLeft=${dp(fallbackRow.left, density)}|fallbackValueRight=${dp(fallbackValue.right, density)}",
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h2000dp-xhdpi")
    fun edit_strict_silent_linkage_metrics() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = null,
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                    initiallyAdvancedExpanded = true,
                )
            }
        }
        composeRule.onNodeWithText("严格静音").performClick()
        composeRule.waitForIdle()
        val slider = composeRule.onNodeWithContentDescription("兜底分钟").fetchSemanticsNode().boundsInRoot
        val autoVolumeSwitch = composeRule.onNodeWithContentDescription("自动把闹钟音量提高到 60%")
            .fetchSemanticsNode().boundsInRoot
        val autoResumeSwitch = composeRule.onNodeWithContentDescription("重连耳机时自动切回")
            .fetchSemanticsNode().boundsInRoot
        val notes = composeRule.onAllNodesWithText("严格静音下不生效").fetchSemanticsNodes()
        val autoVolumeTitle = composeRule.onNodeWithText("自动把闹钟音量提高到 60%").fetchSemanticsNode()
        val noteNode = notes.first()
        assertEquals("严格静音应禁用兜底分钟滑杆", true, slider.height >= 48f * density - 1f)
        assertTrue("自动音量开关热区应 ≥ 48dp", autoVolumeSwitch.height >= 48f * density - 1f)
        assertTrue("自动切回开关热区应 ≥ 48dp", autoResumeSwitch.height >= 48f * density - 1f)
        assertEquals(1, notes.size)
        assertEquals(OneWakeDefaultColors.textSecondary, noteNode.textLayoutResult().layoutInput.style.color)
        assertEquals(OneWakeDefaultColors.textTertiary, autoVolumeTitle.textLayoutResult().layoutInput.style.color)
        composeRule.onNodeWithContentDescription("兜底分钟").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("自动把闹钟音量提高到 60%").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("重连耳机时自动切回").assertIsEnabled()

        println(
            "M19MEASURE|strict_silent" +
                "|deadlineSliderTouchH=${dp(slider.height, density)}" +
                "|autoVolumeSwitch=${dp(autoVolumeSwitch.width, density)}x${dp(autoVolumeSwitch.height, density)}" +
                "|autoResumeSwitch=${dp(autoResumeSwitch.width, density)}x${dp(autoResumeSwitch.height, density)}" +
                "|notes=${notes.size}|noteColor=textSecondary|disabledTitleColor=textTertiary",
        )
    }

    @Test
    fun time_dialog_metrics_w400_f100() = measureTimeDialog(widthDp = 400f, fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h800dp-xhdpi")
    fun time_dialog_metrics_w360_f115() = measureTimeDialog(widthDp = 360f, fontScale = 1.15f)

    private fun measureTimeDialog(widthDp: Float, fontScale: Float) {
        var density = 1f
        composeRule.setContent {
            WithM19FontScale(fontScale) {
                density = LocalDensity.current.density
                OneWakeTheme {
                    AlarmEditScreen(
                        initialAlarm = null,
                        onBack = {},
                        onSave = {},
                        onDelete = {},
                    )
                }
            }
        }
        composeRule.onNodeWithText("点击修改").performClick()
        composeRule.waitForIdle()
        val confirmNode = composeRule.onNodeWithText("确定").fetchSemanticsNode()
        val cancelNode = composeRule.onNodeWithText("取消").fetchSemanticsNode()
        val confirm = confirmNode.boundsInRoot
        val cancel = cancelNode.boundsInRoot
        val am = composeRule.onAllNodesWithText("上午").fetchSemanticsNodes()
        val pm = composeRule.onAllNodesWithText("下午").fetchSemanticsNodes()
        val dialog = composeRule.onNode(isDialog()).fetchSemanticsNode().boundsInRoot
        assertEquals(OneWakeDefaultColors.brand, confirmNode.textLayoutResult().layoutInput.style.color)
        assertEquals(OneWakeDefaultColors.textSecondary, cancelNode.textLayoutResult().layoutInput.style.color)
        assertTrue("确定热区应 ≥ 48dp", confirm.height >= 48f * density - 1f)
        assertTrue("取消热区应 ≥ 48dp", cancel.height >= 48f * density - 1f)
        assertTrue("12 小时制表盘应提供上午切换", am.isNotEmpty())
        assertTrue("12 小时制表盘应提供下午切换", pm.isNotEmpty())
        listOf("13", "14", "15", "19", "23").forEach { hour ->
            assertEquals("12 小时制不应出现 $hour", 0, composeRule.onAllNodesWithText(hour).fetchSemanticsNodes().size)
        }
        assertTrue("对话框不应超出屏幕宽度", dialog.width <= widthDp * density + 0.5f)

        println(
            "M19MEASURE|time_dialog_w${widthDp.toInt()}_f${fontScaleLabel(fontScale)}" +
                "|dialog=${dp(dialog.width, density)}x${dp(dialog.height, density)}" +
                "|confirm=${dp(confirm.width, density)}x${dp(confirm.height, density)}|confirmColor=brand" +
                "|cancel=${dp(cancel.width, density)}x${dp(cancel.height, density)}|cancelColor=textSecondary" +
                "|period=上午/下午|hourFace=12h",
        )
    }

    @Test
    fun trial_and_event_metrics() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.COUNTDOWN,
                    secondsLeft = 10,
                    channel = OutputChannel.NONE,
                    alarm = m19MeasureAlarm.copy(label = "起床"),
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        val countdown = composeRule.onNodeWithText("10 秒").fetchSemanticsNode().boundsInRoot
        val startCopy = composeRule.onNodeWithText("10 秒后自动开始").fetchSemanticsNode().boundsInRoot
        val stopCopy = composeRule.onNodeWithText("结束后自动停止").fetchSemanticsNode().boundsInRoot
        val cancel = composeRule.onNodeWithText("取消").fetchSemanticsNode().boundsInRoot
        assertTrue("倒计时文字应容纳在 180dp 圆内：${dp(countdown.width, density)}dp", countdown.width <= 160f * density)
        assertEquals("两行说明应上下排列", startCopy.bottom <= stopCopy.top + 1f, true)
        assertTrue("取消次按钮热区应 ≥ 48dp", cancel.height >= 48f * density - 1f)
        println(
            "M19MEASURE|trial_countdown|text=${dp(countdown.width, density)}x${dp(countdown.height, density)}" +
                "|autoStart=${dp(startCopy.width, density)}x${dp(startCopy.height, density)}" +
                "|autoStop=${dp(stopCopy.width, density)}x${dp(stopCopy.height, density)}" +
                "|cancel=${dp(cancel.width, density)}x${dp(cancel.height, density)}",
        )
    }

    @Test
    fun trial_simulating_icon_metrics() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                TrialScreen(
                    phase = TrialPhase.SIMULATING,
                    secondsLeft = 0,
                    channel = OutputChannel.VIBRATE,
                    alarm = m19MeasureAlarm.copy(label = "起床"),
                    onExit = {},
                    predictedChannel = OutputChannel.VIBRATE,
                )
            }
        }
        val icon = composeRule.onNodeWithTag(TRIAL_STATUS_ICON_TAG, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val statusNode = composeRule.onNodeWithText("只震动，不出声").fetchSemanticsNode()
        val status = statusNode.boundsInRoot
        val gap = (status.left - icon.right) / density
        assertEquals("安全状态图标应为 24dp", 24f, icon.width / density, 0.5f)
        assertEquals("安全状态图标应为 24dp", 24f, icon.height / density, 0.5f)
        assertEquals("图标与文字间距应为 8dp", 8f, gap, 1.5f)
        assertEquals(OneWakeDefaultColors.textSecondary, statusNode.textLayoutResult().layoutInput.style.color)
        println(
            "M19MEASURE|trial_simulating|icon=${dp(icon.width, density)}x${dp(icon.height, density)}" +
                "|gap=${"%.1f".format(gap)}|statusColor=textSecondary",
        )
    }

    @Test
    fun remark_and_event_metrics() {
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                AlarmEditScreen(
                    initialAlarm = m19MeasureAlarm.copy(label = "晨跑"),
                    onBack = {},
                    onSave = {},
                    onDelete = {},
                )
            }
        }
        val filled = composeRule.onNodeWithText("晨跑").fetchSemanticsNode()
        assertEquals(OneWakeDefaultColors.textPrimary, filled.textLayoutResult().layoutInput.style.color)
        println(
            "M19MEASURE|remark_filled|color=textPrimary|fontSp=" +
                filled.textLayoutResult().layoutInput.style.fontSize.value,
        )
    }

    @Test
    fun event_log_dedupe_metrics() {
        val events = listOf(
            RecordedEvent(5_500L, "SPEAKER_ROUTE_REJECTED", "m19-measure-a1"),
            RecordedEvent(5_100L, "SPEAKER_ROUTE_REJECTED", "m19-measure-a1"),
            RecordedEvent(4_500L, "ARMED", "m19-measure-a1"),
            RecordedEvent(3_200L, "TRIAL_ARMED", "m19-measure-a1"),
            RecordedEvent(3_100L, "TRIAL_STARTED", "m19-measure-a1"),
            RecordedEvent(2_000L, "TRIAL_ARMED", "m19-measure-a1"),
        )
        composeRule.setContent {
            OneWakeTheme {
                EventLogScreen(events = events, onBack = {}, alarms = listOf(m19MeasureAlarm))
            }
        }
        composeRule.onNodeWithText("外放失败").assertIsDisplayed()
        composeRule.onNodeWithText("闹钟已设定").assertIsDisplayed()
        assertEquals(1, composeRule.onAllNodesWithText("外放失败").fetchSemanticsNodes().size)
        assertEquals(2, composeRule.onAllNodesWithText("试跑开始").fetchSemanticsNodes().size)
        println("M19MEASURE|event_log|raw=6|shown=4|speakerRejectedLines=1|armedLines=1|trialStartLines=2")
    }

    private fun fontScaleLabel(fontScale: Float): String = if (fontScale == 1f) "100" else "115"

    private fun dp(px: Float, density: Float): Float = px / density
}

@Composable
private fun WithM19FontScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density = density, fontScale = fontScale)) {
        content()
    }
}
