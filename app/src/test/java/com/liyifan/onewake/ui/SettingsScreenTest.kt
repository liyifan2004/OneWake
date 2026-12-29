// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、SettingsScreen 与 update 包 UpdateSnapshot/UpdateStatus/UpdateReadyMarker/UpdateErrorKind
// [OUTPUT]: 提供设置页测试：权限/软件更新/诊断/关于分组与入口回调、GitHub 来源可点并与版本行同左缘、48dp 热区，以及六种更新状态下动作与状态一致（发现新版本主动作「下载」）
// [POS]: ui 组件测试。验证 10-设计改版规格 §5.6 的分组、入口与更新卡动作一致性。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.liyifan.onewake.ui.theme.OneWakeTheme
import com.liyifan.onewake.update.UpdateErrorKind
import com.liyifan.onewake.update.UpdateReadyMarker
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "zh-rCN-w400dp-h800dp-xhdpi")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun groups_entries_and_about_are_direct_and_meet_touch_floor() {
        var permissionsCount = 0
        var eventsCount = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    missingPermissionCount = 2,
                    onOpenPermissions = { permissionsCount++ },
                    onOpenEvents = { eventsCount++ },
                )
            }
        }

        listOf(
            "权限",
            "权限引导",
            "还差 2 项",
            "软件更新",
            "检查更新",
            "诊断",
            "事件记录",
            "关于",
            "版本",
            "0.3.0",
            "来源",
            "GitHub",
        ).forEach { text ->
            composeRule.onNodeWithText(text).assertIsDisplayed()
        }

        val minTouch = 48f * density - 1f
        val permissionEntry = composeRule.onNodeWithText("权限引导").fetchSemanticsNode().boundsInRoot
        assertTrue("权限入口热区不足：$permissionEntry", permissionEntry.height >= minTouch)
        val eventsEntry = composeRule.onNodeWithText("事件记录").fetchSemanticsNode().boundsInRoot
        assertTrue("事件记录入口热区不足：$eventsEntry", eventsEntry.height >= minTouch)
        val back = composeRule.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInRoot
        assertTrue("返回热区不足：$back", back.height >= minTouch && back.width >= minTouch)

        composeRule.onNodeWithText("权限引导").performClick()
        assertEquals(1, permissionsCount)
        composeRule.onNodeWithText("事件记录").performClick()
        assertEquals(1, eventsCount)
    }

    @Test
    fun source_github_is_clickable_meets_touch_floor_and_aligns_with_about_rows() {
        var sourceCount = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    onOpenSource = { sourceCount++ },
                )
            }
        }

        composeRule.onNodeWithText("GitHub").performScrollTo()
        val github = composeRule.onNodeWithText("GitHub").fetchSemanticsNode().boundsInRoot
        val minTouch = 48f * density - 1f
        assertTrue("来源热区不足：$github", github.height >= minTouch && github.width >= minTouch)
        val versionBounds = composeRule.onNodeWithText("版本").fetchSemanticsNode().boundsInRoot
        assertEquals(versionBounds.left, github.left)
        val sourceGap = github.top - versionBounds.bottom
        assertTrue(
            "版本与来源行间距应约 12dp（含行高差）：${sourceGap / density}dp",
            sourceGap >= 9f * density && sourceGap <= 15f * density,
        )
        composeRule.onNodeWithText("GitHub").performClick()
        assertEquals(1, sourceCount)
    }

    @Test
    fun all_granted_summary_shows_complete_state() {
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    missingPermissionCount = 0,
                )
            }
        }

        composeRule.onNodeWithText("全部已授予").assertIsDisplayed()
        composeRule.onAllNodesWithText("还差", substring = true).assertCountEquals(0)
    }

    @Test
    fun available_update_prompts_download_not_check() {
        var downloadCount = 0
        var checkCount = 0
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.4.0"),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    onCheckUpdate = { checkCount++ },
                    onDownload = { downloadCount++ },
                )
            }
        }

        composeRule.onNodeWithText("发现新版本 0.4.0").assertIsDisplayed()
        composeRule.onAllNodesWithText("检查更新").assertCountEquals(0)
        composeRule.onNodeWithText("下载").performClick()
        assertEquals(1, downloadCount)
        assertEquals(0, checkCount)
    }

    @Test
    fun idle_update_prompts_check() {
        var checkCount = 0
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.IDLE),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    onCheckUpdate = { checkCount++ },
                )
            }
        }

        composeRule.onAllNodesWithText("下载").assertCountEquals(0)
        composeRule.onNodeWithText("检查更新").performClick()
        assertEquals(1, checkCount)
    }

    @Test
    fun downloading_update_offers_cancel() {
        var cancelCount = 0
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(
                        status = UpdateStatus.DOWNLOADING,
                        availableVersion = "0.4.0",
                        downloadedBytes = 42,
                        totalBytes = 100,
                    ),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    onCancelDownload = { cancelCount++ },
                )
            }
        }

        composeRule.onNodeWithText("下载中 42%").assertIsDisplayed()
        composeRule.onAllNodesWithText("检查更新").assertCountEquals(0)
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, cancelCount)
    }

    @Test
    fun waiting_wifi_offers_mobile_download_and_cancel() {
        var mobileCount = 0
        var cancelCount = 0
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(status = UpdateStatus.WAITING_WIFI, availableVersion = "0.4.0"),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    onUseMobile = { mobileCount++ },
                    onCancelDownload = { cancelCount++ },
                )
            }
        }

        composeRule.onNodeWithText("用流量下载").performClick()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, mobileCount)
        assertEquals(1, cancelCount)
    }

    @Test
    fun ready_update_offers_install_and_error_offers_retry() {
        var installCount = 0
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(
                        status = UpdateStatus.READY,
                        availableVersion = "0.4.0",
                        ready = UpdateReadyMarker("VERIFIED", "0.4.0", "v0.4.0", "app-release.apk", 100, 200),
                    ),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = true,
                    onInstall = { installCount++ },
                )
            }
        }

        composeRule.onNodeWithText("立即更新").performClick()
        assertEquals(1, installCount)
    }

    @Test
    fun ready_update_without_install_permission_offers_enable() {
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(
                        status = UpdateStatus.READY,
                        availableVersion = "0.4.0",
                        ready = UpdateReadyMarker("VERIFIED", "0.4.0", "v0.4.0", "app-release.apk", 100, 200),
                    ),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                )
            }
        }

        composeRule.onNodeWithText("去开启安装权限").assertIsDisplayed()
    }

    @Test
    fun error_update_offers_retry() {
        var retryCount = 0
        composeRule.setContent {
            OneWakeTheme {
                SettingsScreen(
                    snapshot = UpdateSnapshot(
                        status = UpdateStatus.ERROR,
                        availableVersion = "0.4.0",
                        errorKind = UpdateErrorKind.DOWNLOAD_FAILED,
                    ),
                    currentVersion = "0.3.0",
                    checking = false,
                    canInstall = false,
                    onRetry = { retryCount++ },
                )
            }
        }

        composeRule.onNodeWithText("更新失败 · 下载失败").assertIsDisplayed()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retryCount)
    }
}
