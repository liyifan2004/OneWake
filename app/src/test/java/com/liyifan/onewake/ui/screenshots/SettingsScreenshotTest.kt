// [INPUT]: 依赖 Compose UI Test（createComposeRule、onRoot）、Robolectric（AndroidJUnit4、@Config、@GraphicsMode）、Roborazzi（captureRoboImage）、OneWakeTheme、PermissionGuideScreen、SettingsScreen、UpdateSettingsCard 与 update 包 UpdateSnapshot/UpdateStatus
// [OUTPUT]: 导出 SettingsScreenshotTest：记录权限页（部分授予、全部授予）、设置页与软件更新卡的深色截图
// [POS]: ui/screenshots 的 Roborazzi 截图测试。仅在 recordRoborazzi/verifyRoborazzi 任务下执行；图片输出到 app/src/test/screenshots。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui.screenshots

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.liyifan.onewake.ui.PermissionGuideItem
import com.liyifan.onewake.ui.PermissionGuideScreen
import com.liyifan.onewake.ui.SettingsScreen
import com.liyifan.onewake.ui.UpdateSettingsCard
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class SettingsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h1200dp-xhdpi")
    fun permission_guide_dark() {
        val items = listOf(
            PermissionGuideItem("精确闹钟", "准点响铃", true, "去设置"),
            PermissionGuideItem("通知", "响铃与提醒", false, "去设置"),
            PermissionGuideItem("全屏通知", "未授予时锁屏不弹窗", false, "去设置"),
            PermissionGuideItem("后台运行（电池优化）", "允许后台运行，闹钟不被中断", false, "去设置"),
            PermissionGuideItem("蓝牙耳机", "识别耳机", true, "去设置", required = false),
        )
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(items = items, onBack = {}, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage("permission_guide_dark.png")
    }

    @Test
    fun permission_guide_all_granted_dark() {
        val items = listOf(
            PermissionGuideItem("精确闹钟", "准点响铃", true, "去设置"),
            PermissionGuideItem("通知", "响铃与提醒", true, "去设置"),
            PermissionGuideItem("全屏通知", "未授予时锁屏不弹窗", true, "去设置"),
            PermissionGuideItem("后台运行（电池优化）", "允许后台运行，闹钟不被中断", true, "去设置"),
            PermissionGuideItem("蓝牙耳机", "识别耳机", true, "去设置", required = false),
        )
        composeRule.setContent {
            OneWakeTheme {
                PermissionGuideScreen(items = items, onBack = {}, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage("permission_guide_all_granted_dark.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h360dp-xhdpi")
    fun update_settings_card_dark() {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateSettingsCard(
                        snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.4.0"),
                        currentVersion = "0.3.0",
                        checking = false,
                        canInstall = false,
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("update_settings_card_dark.png")
    }

    @Test
    fun settings_dark() {
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.4.0"),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    missingPermissionCount = 2,
                    onBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("settings_dark.png")
    }
}
