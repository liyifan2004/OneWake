// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、AlarmListScreen、AlarmEditScreen、PermissionGuideScreen 与样例数据
// [OUTPUT]: 导出 MultiConfigScreenshotTest：首页、编辑页、权限页在 360dp/400dp/411dp 三种宽度与字号 1.0/1.15 两档下的 18 张深色合成基线（m18_<page>_w<width>_f<scale>.png）
// [POS]: ui/screenshots 的多配置 Roborazzi 截图测试（10-设计改版规格 §15.3）。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.ui.AlarmEditScreen
import com.liyifan.onewake.ui.AlarmListActions
import com.liyifan.onewake.ui.AlarmListScreen
import com.liyifan.onewake.ui.BedtimeStatusUi
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.theme.OneWakeTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek

private val m18Weekdays = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.TUESDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.THURSDAY,
    DayOfWeek.FRIDAY,
)

private val m18Alarms = listOf(
    Alarm(
        id = "a1",
        hour = 7,
        minute = 30,
        days = m18Weekdays,
        enabled = true,
        label = "起床",
        mode = Mode.FALLBACK,
        lightWakeEnabled = true,
    ),
    Alarm(
        id = "a2",
        hour = 8,
        minute = 0,
        days = emptySet(),
        enabled = true,
        label = "开会",
        mode = Mode.CUSTOM,
        deadlineMinutes = 0,
    ),
    Alarm(
        id = "a3",
        hour = 6,
        minute = 45,
        days = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        enabled = false,
        label = "晨跑",
        mode = Mode.STRICT_SILENT,
    ),
)

private val m18NoOpActions = AlarmListActions(
    onToggleEnabled = { _, _ -> },
    onAdd = {},
    onEdit = {},
    onOpenPermissions = {},
    onStartTrial = {},
)

private val m18PermissionItems = listOf(
    PermissionGuideItem("精确闹钟", "准点响铃", true, "去设置"),
    PermissionGuideItem("通知", "响铃与提醒", false, "去设置"),
    PermissionGuideItem("全屏通知", "未授予时锁屏不弹窗", false, "去设置"),
    PermissionGuideItem("后台运行（电池优化）", "允许后台运行，闹钟不被中断", false, "去设置"),
    PermissionGuideItem("蓝牙耳机", "识别耳机", false, "去设置", required = false),
)

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class MultiConfigScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1000dp-xhdpi")
    fun home_w360_f100() = captureHome("m18_home_w360_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1000dp-xhdpi")
    fun home_w360_f115() = captureHome("m18_home_w360_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1000dp-xhdpi")
    fun home_w400_f100() = captureHome("m18_home_w400_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1000dp-xhdpi")
    fun home_w400_f115() = captureHome("m18_home_w400_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1000dp-xhdpi")
    fun home_w411_f100() = captureHome("m18_home_w411_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1000dp-xhdpi")
    fun home_w411_f115() = captureHome("m18_home_w411_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1100dp-xhdpi")
    fun edit_w360_f100() = captureEdit("m18_edit_w360_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1100dp-xhdpi")
    fun edit_w360_f115() = captureEdit("m18_edit_w360_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1100dp-xhdpi")
    fun edit_w400_f100() = captureEdit("m18_edit_w400_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1100dp-xhdpi")
    fun edit_w400_f115() = captureEdit("m18_edit_w400_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1100dp-xhdpi")
    fun edit_w411_f100() = captureEdit("m18_edit_w411_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1100dp-xhdpi")
    fun edit_w411_f115() = captureEdit("m18_edit_w411_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1200dp-xhdpi")
    fun permission_w360_f100() = capturePermission("m18_permission_w360_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w360dp-h1200dp-xhdpi")
    fun permission_w360_f115() = capturePermission("m18_permission_w360_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1200dp-xhdpi")
    fun permission_w400_f100() = capturePermission("m18_permission_w400_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1200dp-xhdpi")
    fun permission_w400_f115() = capturePermission("m18_permission_w400_f115.png", fontScale = 1.15f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1200dp-xhdpi")
    fun permission_w411_f100() = capturePermission("m18_permission_w411_f100.png", fontScale = 1f)

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w411dp-h1200dp-xhdpi")
    fun permission_w411_f115() = capturePermission("m18_permission_w411_f115.png", fontScale = 1.15f)

    private fun captureHome(file: String, fontScale: Float) {
        setContent(fontScale) {
            AlarmListScreen(
                alarms = m18Alarms,
                status = BedtimeStatusUi(
                    headphoneConnected = true,
                    nextAlarm = m18Alarms.first(),
                    alarmVolumePercent = 80,
                    exactAlarmDegraded = false,
                    headphoneDeviceName = "AirPods",
                ),
                actions = m18NoOpActions,
            )
        }
        composeRule.onRoot().captureRoboImage(file)
    }

    private fun captureEdit(file: String, fontScale: Float) {
        setContent(fontScale) {
            AlarmEditScreen(
                initialAlarm = null,
                onBack = {},
                onSave = {},
                onDelete = {},
            )
        }
        composeRule.onRoot().captureRoboImage(file)
    }

    private fun capturePermission(file: String, fontScale: Float) {
        setContent(fontScale) {
            PermissionGuideScreen(
                items = m18PermissionItems,
                onBack = {},
                onAction = {},
            )
        }
        composeRule.onRoot().captureRoboImage(file)
    }

    private fun setContent(fontScale: Float, content: @Composable () -> Unit) {
        composeRule.setContent {
            WithFontScale(fontScale) {
                OneWakeTheme {
                    content()
                }
            }
        }
    }
}

@Composable
private fun WithFontScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density = density, fontScale = fontScale)) {
        content()
    }
}
