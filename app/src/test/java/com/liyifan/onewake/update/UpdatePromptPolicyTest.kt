// [INPUT]: 依赖 UpdatePromptPolicy、UpdatePromptDecision、UpdateNotificationPolicy、UpdateProgressThrottle、ForegroundCheckThrottle、UpdateSnapshot/Status/Trigger/ReadyMarker、UpdateConfig 与 UpdateErrorKind
// [OUTPUT]: 提供提示策略（五种状态横幅、就绪弹层、响铃中不弹模态、通知引导、稍后 24h、忽略此版本、AVAILABLE 稍后/忽略后隐藏横幅与到点重现、取消下载）、通知准入、进度节流与前台 60s 节流单测
// [POS]: update 包提示与节流纯策略测试。覆盖稍后/忽略/取消三种语义分开判定。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatePromptPolicyTest {
    private val baseNow = 1_700_000_000_000L

    private fun snapshot(status: UpdateStatus, version: String? = "0.3.0") = UpdateSnapshot(
        status = status,
        availableVersion = version,
        availableTag = version?.let { "v$it" },
        errorKind = if (status == UpdateStatus.ERROR) UpdateErrorKind.TIMEOUT else null,
    )

    @Test
    fun idle_hides_everything() {
        val decision = UpdatePromptPolicy.decide(snapshot(UpdateStatus.IDLE, null), baseNow, false, true)

        assertEquals(UpdatePromptDecision(false, false, false), decision)
    }

    @Test
    fun available_shows_banner_only_and_no_dialog() {
        val decision = UpdatePromptPolicy.decide(snapshot(UpdateStatus.AVAILABLE), baseNow, false, true)

        assertTrue(decision.showBanner)
        assertFalse(decision.showReadyDialog)
        assertFalse(decision.showNotificationGuidance)
    }

    @Test
    fun downloading_and_waiting_wifi_show_banner_and_guidance_without_notification_permission() {
        listOf(UpdateStatus.DOWNLOADING, UpdateStatus.WAITING_WIFI).forEach { status ->
            val denied = UpdatePromptPolicy.decide(snapshot(status), baseNow, false, canPostNotification = false)
            val allowed = UpdatePromptPolicy.decide(snapshot(status), baseNow, false, canPostNotification = true)
            assertTrue("$status 应显示横幅", denied.showBanner)
            assertFalse(denied.showReadyDialog)
            assertTrue("$status 未授权通知时应给引导", denied.showNotificationGuidance)
            assertFalse(allowed.showNotificationGuidance)
        }
    }

    @Test
    fun error_shows_banner_only() {
        val decision = UpdatePromptPolicy.decide(snapshot(UpdateStatus.ERROR), baseNow, false, false)

        assertTrue(decision.showBanner)
        assertFalse(decision.showReadyDialog)
        assertFalse(decision.showNotificationGuidance)
    }

    @Test
    fun ready_shows_banner_dialog_and_guidance_unless_ringing() {
        val ready = UpdateSnapshot(
            status = UpdateStatus.READY,
            availableVersion = "0.3.0",
            ready = UpdateReadyMarker("VERIFIED", "0.3.0", "v0.3.0", "app-release.apk", 10, 20),
        )

        val normal = UpdatePromptPolicy.decide(ready, baseNow, isRinging = false, canPostNotification = false)
        assertEquals(UpdatePromptDecision(true, true, true), normal)

        val ringing = UpdatePromptPolicy.decide(ready, baseNow, isRinging = true, canPostNotification = true)
        assertTrue(ringing.showBanner)
        assertFalse("响铃中不弹模态", ringing.showReadyDialog)
        assertFalse(ringing.showNotificationGuidance)
    }

    @Test
    fun skipped_version_hides_banner_and_dialog() {
        val snapshot = snapshot(UpdateStatus.READY).copy(skippedVersion = "0.3.0")

        val decision = UpdatePromptPolicy.decide(snapshot, baseNow, false, true)

        assertEquals(UpdatePromptDecision(false, false, false), decision)
    }

    @Test
    fun snooze_hides_reminders_for_24_hours_then_prompts_again() {
        val snoozeUntil = UpdatePromptPolicy.snoozeUntilMillis(baseNow)
        assertEquals(baseNow + UpdateConfig.SNOOZE_DURATION_MS, snoozeUntil)
        val snapshot = snapshot(UpdateStatus.READY).copy(
            snoozedVersion = "0.3.0",
            snoozeUntilMillis = snoozeUntil,
        )

        val before = UpdatePromptPolicy.decide(snapshot, snoozeUntil - 1, false, true)
        val atBoundary = UpdatePromptPolicy.decide(snapshot, snoozeUntil, false, true)

        assertEquals(UpdatePromptDecision(false, false, false), before)
        assertTrue(atBoundary.showBanner)
        assertTrue(atBoundary.showReadyDialog)
        assertTrue(UpdatePromptPolicy.isSnoozeActive(snapshot, "0.3.0", baseNow))
        assertFalse(UpdatePromptPolicy.isSnoozeActive(snapshot, "0.3.1", baseNow))
    }

    @Test
    fun available_banner_stays_hidden_after_later_or_ignore() {
        val snoozed = snapshot(UpdateStatus.AVAILABLE).copy(
            snoozedVersion = "0.3.0",
            snoozeUntilMillis = baseNow + 1_000L,
        )
        val skipped = snapshot(UpdateStatus.AVAILABLE).copy(skippedVersion = "0.3.0")

        assertFalse(UpdatePromptPolicy.decide(snoozed, baseNow, false, true).showBanner)
        assertFalse(UpdatePromptPolicy.decide(skipped, baseNow, false, true).showBanner)
        assertTrue("稍后 24 小时后重新提示", UpdatePromptPolicy.decide(snoozed, baseNow + 1_000L, false, true).showBanner)
    }

    @Test
    fun cancelled_download_blocks_only_same_version_auto_download() {
        val snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, cancelledDownloadVersion = "0.3.0")

        assertFalse(UpdatePromptPolicy.shouldAutoDownload(UpdateTrigger.AUTO, "0.3.0", snapshot))
        assertTrue(UpdatePromptPolicy.shouldAutoDownload(UpdateTrigger.AUTO, "0.4.0", snapshot))
        assertTrue(UpdatePromptPolicy.shouldAutoDownload(UpdateTrigger.MANUAL, "0.3.0", snapshot))
    }

    @Test
    fun skipped_version_blocks_auto_surface_and_auto_download() {
        val snapshot = UpdateSnapshot(status = UpdateStatus.AVAILABLE, skippedVersion = "0.3.0")

        assertFalse(UpdatePromptPolicy.autoCheckRespectsSkipped("0.3.0", "0.3.0"))
        assertTrue(UpdatePromptPolicy.autoCheckRespectsSkipped("0.4.0", "0.3.0"))
        assertFalse(UpdatePromptPolicy.shouldAutoDownload(UpdateTrigger.AUTO, "0.3.0", snapshot))
        assertTrue(UpdatePromptPolicy.shouldAutoDownload(UpdateTrigger.MANUAL, "0.3.0", snapshot))
    }

    @Test
    fun notification_admission_requires_permission_only_on_android_13_plus() {
        assertTrue(UpdateNotificationPolicy.canPostNotification(32, granted = false))
        assertTrue(UpdateNotificationPolicy.canPostNotification(34, granted = true))
        assertFalse(UpdateNotificationPolicy.canPostNotification(33, granted = false))
        assertFalse(UpdateNotificationPolicy.canPostNotification(36, granted = false))
    }

    @Test
    fun progress_throttle_reports_on_first_percent_or_one_second() {
        assertTrue(UpdateProgressThrottle.shouldReport(null, 0, percent = 10, nowMillis = 0))
        assertFalse(UpdateProgressThrottle.shouldReport(10, 1_000, percent = 10, nowMillis = 1_500))
        assertTrue(UpdateProgressThrottle.shouldReport(10, 1_000, percent = 11, nowMillis = 1_100))
        assertTrue(UpdateProgressThrottle.shouldReport(10, 1_000, percent = 10, nowMillis = 2_000))
        assertFalse(UpdateProgressThrottle.shouldReport(10, 1_000, percent = null, nowMillis = 1_999))
        assertTrue(UpdateProgressThrottle.shouldReport(10, 1_000, percent = null, nowMillis = 2_000))
    }

    @Test
    fun foreground_check_throttle_waits_sixty_seconds() {
        assertTrue(ForegroundCheckThrottle.shouldCheck(lastCheckAtMillis = 0, nowMillis = baseNow))
        assertFalse(ForegroundCheckThrottle.shouldCheck(baseNow, baseNow + 59_999))
        assertTrue(ForegroundCheckThrottle.shouldCheck(baseNow, baseNow + 60_000))
    }
}
