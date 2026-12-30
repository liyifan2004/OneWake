// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、AlarmListScreen、PermissionGuideScreen、EventLogScreen、SettingsScreen、样例数据与 UiTestSupport
// [OUTPUT]: 提供 M18 相对边界实测测试：360/400/411dp 与字号 1.15 下的同左缘、时间字号、芯片 40/48/12dp 几何、按钮 48dp 热区、权限汇总换行与事件/设置顶栏不溢出，并打印 M18MEASURE 行供验收表引用
// [POS]: ui 的 M18 布局契约测试。验证真机审计发现的三类问题（宽度溢出、热区、层级）在多配置下不再出现。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.storage.RecordedEvent
import com.liyifan.onewake.ui.components.CHIP_VISUAL_TAG
import com.liyifan.onewake.ui.theme.OneWakeDefaultColors
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val measureWeekdays = setOf(
    java.time.DayOfWeek.MONDAY,
    java.time.DayOfWeek.TUESDAY,
    java.time.DayOfWeek.WEDNESDAY,
    java.time.DayOfWeek.THURSDAY,
    java.time.DayOfWeek.FRIDAY,
)

private val measureAlarms = listOf(
    Alarm(
        id = "m1",
        hour = 7,
        minute = 30,
        days = measureWeekdays,
        enabled = true,
        label = "醒来",
        mode = Mode.FALLBACK,
        lightWakeEnabled = true,
    ),
    Alarm(
        id = "m2",
        hour = 8,
        minute = 0,
        days = emptySet(),
        enabled = true,
        label = "开会",
        mode = Mode.CUSTOM,
        deadlineMinutes = 0,
    ),
    Alarm(
        id = "m3",
        hour = 6,
        minute = 45,
        days = emptySet(),
        enabled = false,
        label = "晨跑",
        mode = Mode.STRICT_SILENT,
    ),
)

private val measureActions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

private val measurePermissionItems = listOf(
    PermissionGuideItem("精确闹钟", "准点响铃", true, "去设置"),
    PermissionGuideItem("通知", "响铃与提醒", false, "去设置"),
    PermissionGuideItem("全屏通知", "未授予时锁屏不弹窗", false, "去设置"),
    PermissionGuideItem("后台运行（电池优化）", "允许后台运行，闹钟不被中断", false, "去设置"),
    PermissionGuideItem("蓝牙耳机", "识别耳机", false, "去设置", required = false),
)

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1000dp-xhdpi")
class M18MeasurementsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1000dp-xhdpi")
    fun home_relative_bounds_w360_f100() = assertHomeLayout(widthDp = 360f, fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1000dp-xhdpi")
    fun home_relative_bounds_w400_f115() = assertHomeLayout(widthDp = 400f, fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1000dp-xhdpi")
    fun home_relative_bounds_w411_f100() = assertHomeLayout(widthDp = 411f, fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1200dp-xhdpi")
    fun permission_relative_bounds_w360_f100() = assertPermissionLayout(widthDp = 360f, fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1200dp-xhdpi")
    fun permission_relative_bounds_w400_f115() = assertPermissionLayout(widthDp = 400f, fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1200dp-xhdpi")
    fun permission_relative_bounds_w411_f100() = assertPermissionLayout(widthDp = 411f, fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1000dp-xhdpi")
    fun event_log_relative_bounds_w360_f115() {
        var density = 1f
        composeRule.setContent {
            WithM18FontScale(1.15f) {
                density = LocalDensity.current.density
                OneWakeTheme {
                    EventLogScreen(
                        events = listOf(
                            RecordedEvent(1_766_380_800_000L, "TRIAL_FINISHED", "m1"),
                            RecordedEvent(1_766_380_600_000L, "CONFIRMED", "m1"),
                            RecordedEvent(1_766_380_560_000L, "DEADLINE_ESCALATED", "m2"),
                        ),
                        onBack = {},
                        alarms = measureAlarms,
                        onClear = {},
                    )
                }
            }
        }
        val rootWidth = composeRule.onAllNodesWithText("事件记录").fetchSemanticsNodes().first().boundsInRoot
        val title = rootWidth
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val clear = composeRule.onNodeWithText("清空记录").fetchSemanticsNode().boundsInRoot
        val rootRight = 360f * density
        val minTouch = 48f * density - 1f
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)
        assertTrue("清空记录热区不足：$clear", clear.height >= minTouch && clear.width >= minTouch)
        assertTrue("清空记录超出屏幕：${clear.right} > $rootRight", clear.right <= rootRight + 0.5f)
        assertTrue("标题与清空记录重叠：titleRight=${title.right} clearLeft=${clear.left}", title.right <= clear.left + 1f)
        assertEquals("返回与标题顶对齐", back.top + (back.height - title.height) / 2f, title.top, 2f)

        val allChip = composeRule.onAllNodesWithTag(CHIP_VISUAL_TAG, useUnmergedTree = true).fetchSemanticsNodes().first()
        assertEquals("事件筛选芯片视觉高应为 40dp", 40f, allChip.boundsInRoot.height / density, 0.5f)
        val allTouch = composeRule.onNodeWithText("全部").fetchSemanticsNode().boundsInRoot
        assertTrue("事件筛选芯片热区不足：$allTouch", allTouch.height >= minTouch)

        println(
            "M18MEASURE|event_w360_f115|back=${dp(back.width, density)}x${dp(back.height, density)}" +
                "|clear=${dp(clear.width, density)}x${dp(clear.height, density)}" +
                "|clearRight=${dp(clear.right, density)}/360|titleRight=${dp(title.right, density)}" +
                "|chipVisualH=${dp(allChip.boundsInRoot.height, density)}|chipTouchH=${dp(allTouch.height, density)}",
        )
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1000dp-xhdpi")
    fun settings_relative_bounds_w360_f115() {
        var density = 1f
        composeRule.setContent {
            WithM18FontScale(1.15f) {
                density = LocalDensity.current.density
                OneWakeTheme {
                    SettingsScreen(
                        snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                        currentVersion = "0.4.0",
                        checking = false,
                        canInstall = false,
                        missingPermissionCount = 2,
                        onBack = {},
                    )
                }
            }
        }
        val rootRight = 360f * density
        val minTouch = 48f * density - 1f
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        val permissionEntry = composeRule.onNodeWithText("权限引导").fetchSemanticsNode().boundsInRoot
        val checkButton = composeRule.onNodeWithText("检查更新").fetchSemanticsNode().boundsInRoot
        val summary = composeRule.onNodeWithText("还差 2 项").fetchSemanticsNode().boundsInRoot
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)
        assertTrue("权限入口热区不足：$permissionEntry", permissionEntry.height >= minTouch)
        assertTrue("检查更新热区不足：$checkButton", checkButton.height >= minTouch && checkButton.width >= minTouch)
        assertTrue("汇总超出屏幕", summary.right <= rootRight + 0.5f)
        assertTrue("检查更新超出屏幕", checkButton.right <= rootRight + 0.5f)
        println(
            "M18MEASURE|settings_w360_f115|back=${dp(back.width, density)}x${dp(back.height, density)}" +
                "|permissionEntryH=${dp(permissionEntry.height, density)}" +
                "|checkButton=${dp(checkButton.width, density)}x${dp(checkButton.height, density)}" +
                "|checkRight=${dp(checkButton.right, density)}/360",
        )
    }

    private fun assertHomeLayout(widthDp: Float, fontScale: Float) {
        var density = 1f
        composeRule.setContent {
            WithM18FontScale(fontScale) {
                density = LocalDensity.current.density
                OneWakeTheme {
                    AlarmListScreen(
                        alarms = measureAlarms,
                        status = BedtimeStatusUi(
                            headphoneConnected = true,
                            nextAlarm = measureAlarms.first(),
                            alarmVolumePercent = 40,
                            exactAlarmDegraded = false,
                            headphoneDeviceName = "AirPods",
                        ),
                        actions = measureActions,
                    )
                }
            }
        }
        val rootRight = widthDp * density
        val contentLeft = 32f * density
        val time = assertHomeTimeHierarchy(contentLeft)
        val chips = assertHomeChips(density, contentLeft)
        val chipGap = (chips[1].boundsInRoot.left - chips[0].boundsInRoot.right) / density
        val targets = assertHomeTouchTargets(widthDp, density, contentLeft)
        println(
            "M18MEASURE|home_w${widthDp.toInt()}_f${fontScaleLabel(fontScale)}" +
                "|statusTime=${timeLabel(time.statusTime, density)}|alarmTime=${timeLabel(time.alarmTime, density)}" +
                "|left=${dp(time.statusTime.boundsInRoot.left, density)}/${dp(time.statusLabel.boundsInRoot.left, density)}" +
                "/${dp(time.alarmTime.boundsInRoot.left, density)}/${dp(time.alarmSummary.left, density)}" +
                "|chipH=${dp(chips.first().boundsInRoot.height, density)}|chipGap=${"%.1f".format(chipGap)}/12" +
                "|trial=${dp(targets.trial.width, density)}x${dp(targets.trial.height, density)}" +
                "|settings=${dp(targets.settings.width, density)}x${dp(targets.settings.height, density)}" +
                "|rightMargin=${dp(rootRight - targets.settings.right, density)}",
        )
    }

    private fun assertHomeTimeHierarchy(contentLeft: Float): HomeTimeNodes {
        val timeNodes = composeRule.onAllNodesWithText("07:30", useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(2, timeNodes.size)
        val statusTime = timeNodes.single { it.textLayoutResult().layoutInput.style.color == OneWakeDefaultColors.brand }
        val alarmTime = timeNodes.single { it.textLayoutResult().layoutInput.style.color == OneWakeDefaultColors.textPrimary }
        assertEquals(40f, statusTime.textLayoutResult().layoutInput.style.fontSize.value, 0.1f)
        assertEquals(24f, alarmTime.textLayoutResult().layoutInput.style.fontSize.value, 0.1f)
        val statusLabel = composeRule.onAllNodesWithText("醒来", useUnmergedTree = true)
            .fetchSemanticsNodes()
            .minBy { it.boundsInRoot.top }
        assertEquals(OneWakeDefaultColors.textPrimary, statusLabel.textLayoutResult().layoutInput.style.color)
        val alarmSummary = composeRule.onNodeWithText("工作日 · 兜底唤醒", useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot
        assertEquals("状态卡时间左缘", contentLeft, statusTime.boundsInRoot.left, 1.5f)
        assertEquals("状态卡备注与时间同左缘", statusTime.boundsInRoot.left, statusLabel.boundsInRoot.left, 1f)
        assertEquals("闹钟卡时间与状态卡时间同左缘", contentLeft, alarmTime.boundsInRoot.left, 1.5f)
        assertEquals("闹钟卡第三行与时间同左缘", alarmTime.boundsInRoot.left, alarmSummary.left, 1.5f)
        return HomeTimeNodes(statusTime, alarmTime, statusLabel, alarmSummary)
    }

    private fun assertHomeChips(density: Float, contentLeft: Float): List<SemanticsNode> {
        val allChips = composeRule.onAllNodesWithTag(CHIP_VISUAL_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(4, allChips.size)
        val chips = allChips.filter { it.boundsInRoot.height > 0f }
        assertTrue("状态芯片可见数应不少于 2：${chips.size}", chips.size >= 2)
        chips.forEach { chip ->
            assertEquals("状态芯片视觉高应为 40dp", 40f, chip.boundsInRoot.height / density, 0.5f)
            assertEquals("状态芯片应与时间同左缘（首枚）", contentLeft, chips.first().boundsInRoot.left, 1.5f)
        }
        val chipTop = chips.first().boundsInRoot.top
        chips.forEach { chip -> assertEquals("状态芯片单行不换行", chipTop, chip.boundsInRoot.top, 1f) }
        val chipGaps = chips.zipWithNext().map { (first, second) ->
            (second.boundsInRoot.left - first.boundsInRoot.right) / density
        }
        assertTrue("状态芯片间距应为 12dp：$chipGaps", chipGaps.isNotEmpty() && chipGaps.all { kotlin.math.abs(it - 12f) <= 0.5f })
        return chips
    }

    private fun assertHomeTouchTargets(widthDp: Float, density: Float, contentLeft: Float): HomeTouchTargets {
        val minTouch = 48f * density - 1f
        val rootRight = widthDp * density
        val settings = composeRule.onNodeWithContentDescription("设置").fetchSemanticsNode().boundsInRoot
        val fab = composeRule.onNodeWithContentDescription("新建闹钟").fetchSemanticsNode().boundsInRoot
        val trial = composeRule.onNodeWithText("试跑").fetchSemanticsNode().boundsInRoot
        assertTrue("设置图标热区不足：$settings", settings.height >= minTouch && settings.width >= minTouch)
        assertTrue("新建按钮热区不足：$fab", fab.height >= minTouch && fab.width >= minTouch)
        assertTrue("试跑按钮热区不足：$trial", trial.height >= minTouch && trial.width >= minTouch)
        assertEquals("试跑按钮与正文同左缘", contentLeft, trial.left, 1.5f)
        assertEquals("设置图标右端距 8dp", widthDp * density - 8f * density, settings.right, 1.5f)
        val switches = composeRule.onAllNodesWithContentDescription("启用闹钟").fetchSemanticsNodes()
        assertEquals(3, switches.size)
        switches.forEach { node ->
            val bounds = node.boundsInRoot
            assertTrue("开关热区不足：$bounds", bounds.height >= minTouch && bounds.width >= minTouch)
            assertTrue("开关超出屏幕", bounds.right <= widthDp * density - 16f * density + 1f)
        }
        assertTrue("设置图标超出屏幕", settings.right <= rootRight + 0.5f)
        assertTrue("新建按钮超出屏幕", fab.right <= rootRight + 0.5f)
        return HomeTouchTargets(settings, trial)
    }

    private fun assertPermissionLayout(widthDp: Float, fontScale: Float) {
        var density = 1f
        composeRule.setContent {
            WithM18FontScale(fontScale) {
                density = LocalDensity.current.density
                OneWakeTheme {
                    PermissionGuideScreen(items = measurePermissionItems, onBack = {}, onAction = {})
                }
            }
        }
        val minTouch = 48f * density - 1f
        val summaryCount = composeRule.onNodeWithText("还差 3 项").fetchSemanticsNode().boundsInRoot
        val summaryNames = composeRule.onNodeWithText("通知、全屏通知、后台运行（电池优化）").fetchSemanticsNode().boundsInRoot
        val notificationTitle = composeRule.onNodeWithText("通知").fetchSemanticsNode().boundsInRoot
        val notificationDesc = composeRule.onNodeWithText("响铃与提醒").fetchSemanticsNode().boundsInRoot
        val buttons = composeRule.onAllNodesWithText("去设置").fetchSemanticsNodes()
        assertEquals(4, buttons.size)
        val firstButton = buttons.first().boundsInRoot
        assertTrue("去设置热区不足：$firstButton", firstButton.height >= minTouch && firstButton.width >= minTouch)
        assertTrue("去设置应为 48dp 次按钮：$firstButton", firstButton.height <= 48f * density + 1f)
        assertEquals("标题与说明同左缘", notificationTitle.left, notificationDesc.left, 1f)
        assertEquals("按钮与说明同左缘", notificationTitle.left, firstButton.left, 1f)
        assertEquals("组标题左缘 16dp", 16f * density, composeRule.onNodeWithText("必需").fetchSemanticsNode().boundsInRoot.left, 1.5f)
        assertEquals("卡片正文左缘 32dp", 32f * density, notificationTitle.left, 1.5f)
        assertEquals("汇总与卡片正文同左缘", 32f * density, summaryCount.left, 1.5f)
        assertEquals("缺失项列表与汇总同左缘", summaryCount.left, summaryNames.left, 1f)
        assertTrue("缺失项列表超出卡片", summaryNames.right <= widthDp * density - 32f * density + 1f)
        val rowGap = firstButton.top - notificationDesc.bottom
        assertTrue("说明与按钮间距应为 6dp：${rowGap / density}dp", kotlin.math.abs(rowGap - 6f * density) <= 1.5f * density)
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)
        assertEquals("可选标记应出现两次（组标题+条目）", 2, composeRule.onAllNodesWithText("可选").fetchSemanticsNodes().size)
        composeRule.onNodeWithText("蓝牙耳机").assertIsDisplayed()

        println(
            "M18MEASURE|permission_w${widthDp.toInt()}_f${fontScaleLabel(fontScale)}" +
                "|summaryLeft=${dp(summaryCount.left, density)}|namesW=${dp(summaryNames.width, density)}" +
                "|namesH=${dp(summaryNames.height, density)}|namesRight=${dp(summaryNames.right, density)}" +
                "/${widthDp - 32}" +
                "|button=${dp(firstButton.width, density)}x${dp(firstButton.height, density)}" +
                "|left=${dp(notificationTitle.left, density)}/${dp(notificationDesc.left, density)}/${dp(firstButton.left, density)}" +
                "|descButtonGap=${dp(rowGap, density)}",
        )
    }

    private fun timeLabel(node: SemanticsNode, density: Float): String {
        val fontSize = node.textLayoutResult().layoutInput.style.fontSize.value
        return "${"%.0f".format(fontSize)}sp@${dp(node.boundsInRoot.left, density)}dp"
    }

    private fun fontScaleLabel(fontScale: Float): String = if (fontScale == 1f) "100" else "115"

    private fun dp(px: Float, density: Float): Float = px / density
}

private data class HomeTimeNodes(
    val statusTime: SemanticsNode,
    val alarmTime: SemanticsNode,
    val statusLabel: SemanticsNode,
    val alarmSummary: androidx.compose.ui.geometry.Rect,
)

private data class HomeTouchTargets(
    val settings: androidx.compose.ui.geometry.Rect,
    val trial: androidx.compose.ui.geometry.Rect,
)

@Composable
private fun WithM18FontScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density = density, fontScale = fontScale)) {
        content()
    }
}
