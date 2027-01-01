// [INPUT]: 依赖 Compose UI Test、Robolectric、OneWakeTheme、UpdateBanner、update 包 UpdateSnapshot/UpdateStatus/UpdateErrorKind/UpdateReadyMarker 与 formatUpdateBytes
// [OUTPUT]: 提供更新横幅五态文案、动作回调、左对齐、48dp 热区（取消为次按钮）、AVAILABLE 态主按钮「下载」/次按钮「稍后」/文字按钮「忽略此版本」动作层级、关闭回调、下载已下载/总量、失败单行原因收敛为网络/校验/存储与字节格式化测试
// [POS]: ui 组件测试。验证 10-设计改版规格 §5.8 的更新横幅五态统一与下载/失败展示。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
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
class UpdateBannerTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun setBanner(
        snapshot: UpdateSnapshot,
        canInstall: Boolean = false,
        onDownload: () -> Unit = {},
        onCancelDownload: () -> Unit = {},
        onRetry: () -> Unit = {},
        onUseMobile: () -> Unit = {},
        onInstall: () -> Unit = {},
        onSnooze: () -> Unit = {},
        onIgnore: () -> Unit = {},
    ) {
        composeRule.setContent {
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = snapshot,
                        showNotificationGuide = false,
                        canInstall = canInstall,
                        onDownload = onDownload,
                        onCancelDownload = onCancelDownload,
                        onRetry = onRetry,
                        onUseMobile = onUseMobile,
                        onInstall = onInstall,
                        onSnooze = onSnooze,
                        onIgnore = onIgnore,
                    )
                }
            }
        }
    }

    @Test
    fun available_state_exposes_later_and_ignore_close_actions() {
        var downloads = 0
        var snoozes = 0
        var ignores = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.3.0"),
                        showNotificationGuide = false,
                        canInstall = false,
                        onDownload = { downloads++ },
                        onSnooze = { snoozes++ },
                        onIgnore = { ignores++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText("稍后").assertIsDisplayed()
        composeRule.onNodeWithText("忽略此版本").assertIsDisplayed()
        val snoozeBounds = composeRule.onNodeWithText("稍后").fetchSemanticsNode().boundsInRoot
        val ignoreBounds = composeRule.onNodeWithText("忽略此版本").fetchSemanticsNode().boundsInRoot
        val downloadBounds = composeRule.onNodeWithText("下载").fetchSemanticsNode().boundsInRoot
        listOf("稍后" to snoozeBounds, "忽略此版本" to ignoreBounds, "下载" to downloadBounds).forEach { (label, bounds) ->
            assertTrue("$label 热区不足：$bounds", bounds.height >= 48f * density - 1f && bounds.width >= 48f * density - 1f)
        }
        composeRule.onNodeWithText("稍后").performClick()
        composeRule.onNodeWithText("忽略此版本").performClick()
        composeRule.onNodeWithText("下载").performClick()
        assertEquals(1, snoozes)
        assertEquals(1, ignores)
        assertEquals(1, downloads)
    }

    @Test
    fun available_actions_use_primary_secondary_and_text_hierarchy() {
        var downloads = 0
        var snoozes = 0
        var ignores = 0
        setBanner(
            snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.3.0"),
            onDownload = { downloads++ },
            onSnooze = { snoozes++ },
            onIgnore = { ignores++ },
        )

        composeRule.onNodeWithTag(UPDATE_PRIMARY_ACTION_TAG).assertTextEquals("下载")
        composeRule.onNodeWithTag(UPDATE_SECONDARY_ACTION_TAG).assertTextEquals("稍后")
        composeRule.onNodeWithTag(UPDATE_TEXT_ACTION_TAG).assertTextEquals("忽略此版本")
        composeRule.onNodeWithTag(UPDATE_PRIMARY_ACTION_TAG).performClick()
        composeRule.onNodeWithTag(UPDATE_SECONDARY_ACTION_TAG).performClick()
        composeRule.onNodeWithTag(UPDATE_TEXT_ACTION_TAG).performClick()
        assertEquals(1, downloads)
        assertEquals(1, snoozes)
        assertEquals(1, ignores)
    }

    @Test
    fun available_state_uses_primary_download_action_aligned_with_title() {
        var downloads = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, availableVersion = "0.3.0"),
                        showNotificationGuide = false,
                        canInstall = false,
                        onDownload = { downloads++ },
                    )
                }
            }
        }

        val title = composeRule.onNodeWithText("发现新版本 0.3.0").fetchSemanticsNode().boundsInRoot
        val action = composeRule.onNodeWithText("下载").fetchSemanticsNode().boundsInRoot
        assertEquals(title.left, action.left, 0.5f)
        assertTrue("下载按钮热区不足：$action", action.height >= 48f * density - 1f)
        composeRule.onNodeWithText("下载").performClick()
        assertEquals(1, downloads)
    }

    @Test
    fun downloading_state_shows_tracked_progress_bytes_and_cancel_secondary_button() {
        var cancels = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = UpdateSnapshot(
                            status = UpdateStatus.DOWNLOADING,
                            availableVersion = "0.3.0",
                            downloadedBytes = 4_404_100,
                            totalBytes = 10_485_760,
                        ),
                        showNotificationGuide = false,
                        canInstall = false,
                        onCancelDownload = { cancels++ },
                    )
                }
            }
        }

        val title = composeRule.onNodeWithText("下载中 42%").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithText("已下载 4.2 MB / 10 MB").assertIsDisplayed()
        val action = composeRule.onNodeWithText("取消").fetchSemanticsNode().boundsInRoot
        assertEquals(title.left, action.left, 0.5f)
        assertTrue("取消次按钮热区不足：$action", action.height >= 48f * density - 1f)
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun waiting_wifi_state_separates_mobile_and_cancel_secondary_buttons() {
        var mobile = 0
        var cancels = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = UpdateSnapshot(status = UpdateStatus.WAITING_WIFI, availableVersion = "0.3.0"),
                        showNotificationGuide = false,
                        canInstall = false,
                        onUseMobile = { mobile++ },
                        onCancelDownload = { cancels++ },
                    )
                }
            }
        }

        val title = composeRule.onNodeWithText("等待 Wi-Fi").fetchSemanticsNode().boundsInRoot
        val mobileBounds = composeRule.onNodeWithText("用流量下载").fetchSemanticsNode().boundsInRoot
        val cancelBounds = composeRule.onNodeWithText("取消").fetchSemanticsNode().boundsInRoot
        assertEquals(title.left, mobileBounds.left, 0.5f)
        assertTrue("用流量下载按钮热区不足：$mobileBounds", mobileBounds.height >= 48f * density - 1f)
        assertTrue("取消次按钮热区不足：$cancelBounds", cancelBounds.height >= 48f * density - 1f)
        assertTrue("次按钮之间需有间距：${cancelBounds.left - mobileBounds.right}", cancelBounds.left >= mobileBounds.right + 7f * density)
        composeRule.onNodeWithText("用流量下载").performClick()
        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, mobile)
        assertEquals(1, cancels)
    }

    @Test
    fun error_state_shows_single_reason_without_duplicate_failure_copy() {
        var retries = 0
        var density = 1f
        composeRule.setContent {
            density = LocalDensity.current.density
            OneWakeTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(16.dp),
                ) {
                    UpdateBanner(
                        snapshot = UpdateSnapshot(
                            status = UpdateStatus.ERROR,
                            availableVersion = "0.3.0",
                            errorKind = UpdateErrorKind.DOWNLOAD_FAILED,
                        ),
                        showNotificationGuide = false,
                        canInstall = false,
                        onRetry = { retries++ },
                    )
                }
            }
        }

        val title = composeRule.onNodeWithText("更新失败").fetchSemanticsNode().boundsInRoot
        composeRule.onNodeWithText("存储").assertIsDisplayed()
        composeRule.onAllNodesWithText("下载中断").assertCountEquals(0)
        composeRule.onAllNodesWithText("下载失败").assertCountEquals(0)
        composeRule.onAllNodesWithText("失败", substring = true).assertCountEquals(1)
        val action = composeRule.onNodeWithText("重试").fetchSemanticsNode().boundsInRoot
        assertEquals(title.left, action.left, 0.5f)
        assertTrue("重试按钮热区不足：$action", action.height >= 48f * density - 1f)
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun error_reason_covers_network_and_verification_kinds() {
        setBanner(UpdateSnapshot(status = UpdateStatus.ERROR, errorKind = UpdateErrorKind.NETWORK_UNAVAILABLE))
        composeRule.onNodeWithText("更新失败").assertIsDisplayed()
        composeRule.onNodeWithText("网络").assertIsDisplayed()
        composeRule.onAllNodesWithText("失败", substring = true).assertCountEquals(1)
    }

    @Test
    fun verification_failure_reason_uses_verify_wording() {
        setBanner(UpdateSnapshot(status = UpdateStatus.ERROR, errorKind = UpdateErrorKind.INCOMPATIBLE_SIGNATURE))
        composeRule.onNodeWithText("更新失败").assertIsDisplayed()
        composeRule.onNodeWithText("校验").assertIsDisplayed()
        composeRule.onAllNodesWithText("失败", substring = true).assertCountEquals(1)
    }

    @Test
    fun ready_state_uses_unified_wording_and_secondary_install_action() {
        var installs = 0
        setBanner(
            snapshot = UpdateSnapshot(
                status = UpdateStatus.READY,
                availableVersion = "0.3.0",
                ready = UpdateReadyMarker("VERIFIED", "0.3.0", "v0.3.0", "app-release.apk", 100, 200),
            ),
            canInstall = true,
            onInstall = { installs++ },
        )

        composeRule.onNodeWithText("更新就绪 0.3.0").assertIsDisplayed()
        composeRule.onNodeWithText("立即更新").assertIsDisplayed()
        composeRule.onNodeWithText("立即更新").performClick()
        assertEquals(1, installs)
    }

    @Test
    fun update_bytes_format_readable_units() {
        assertEquals("42 B", formatUpdateBytes(42))
        assertEquals("4.2 MB", formatUpdateBytes(4_404_100))
        assertEquals("10 MB", formatUpdateBytes(10_485_760))
        assertEquals("1 KB", formatUpdateBytes(1024))
    }
}
