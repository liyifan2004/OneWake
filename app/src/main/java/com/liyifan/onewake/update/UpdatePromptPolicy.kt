// [INPUT]: 依赖 UpdateConfig、UpdateModels 与 UpdateErrorPolicy
// [OUTPUT]: 提供 UpdatePromptDecision 与 UpdatePromptPolicy（横幅/就绪弹层/通知引导、稍后 24h、忽略此版本、取消下载同版本自动不再下载、响铃中不弹模态）、UpdateNotificationPolicy（通知准入）、UpdateProgressThrottle 与 ForegroundCheckThrottle
// [POS]: update 包的提示与节流纯策略。MainActivity/UI/Worker 只读取决策，不在界面里散落判断。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

data class UpdatePromptDecision(
    val showBanner: Boolean,
    val showReadyDialog: Boolean,
    val showNotificationGuidance: Boolean,
)

object UpdatePromptPolicy {
    private val DOWNLOADING_STATUSES = setOf(UpdateStatus.DOWNLOADING, UpdateStatus.WAITING_WIFI)

    fun isSuppressedForVersion(snapshot: UpdateSnapshot, version: String?, nowMillis: Long): Boolean {
        if (version == null) {
            return false
        }
        if (version == snapshot.skippedVersion) {
            return true
        }
        return version == snapshot.snoozedVersion && nowMillis < snapshot.snoozeUntilMillis
    }

    fun decide(
        snapshot: UpdateSnapshot,
        nowMillis: Long,
        isRinging: Boolean,
        canPostNotification: Boolean,
    ): UpdatePromptDecision {
        if (snapshot.status == UpdateStatus.IDLE) {
            return UpdatePromptDecision(showBanner = false, showReadyDialog = false, showNotificationGuidance = false)
        }
        val version = snapshot.availableVersion ?: snapshot.ready?.versionName
        if (isSuppressedForVersion(snapshot, version, nowMillis)) {
            return UpdatePromptDecision(showBanner = false, showReadyDialog = false, showNotificationGuidance = false)
        }
        val showBanner = true
        val showDialog = snapshot.status == UpdateStatus.READY && !isRinging
        val needsNotification = snapshot.status == UpdateStatus.READY || snapshot.status in DOWNLOADING_STATUSES
        val showGuidance = showBanner && needsNotification && !canPostNotification
        return UpdatePromptDecision(
            showBanner = showBanner,
            showReadyDialog = showDialog,
            showNotificationGuidance = showGuidance,
        )
    }

    fun shouldAutoDownload(trigger: UpdateTrigger, version: String, snapshot: UpdateSnapshot): Boolean {
        if (trigger == UpdateTrigger.MANUAL) {
            return true
        }
        if (version == snapshot.skippedVersion) {
            return false
        }
        return version != snapshot.cancelledDownloadVersion
    }

    fun autoCheckRespectsSkipped(latestVersion: String, skippedVersion: String?): Boolean = skippedVersion == null || latestVersion != skippedVersion

    fun snoozeUntilMillis(nowMillis: Long): Long = nowMillis + UpdateConfig.SNOOZE_DURATION_MS

    fun isSnoozeActive(snapshot: UpdateSnapshot, version: String, nowMillis: Long): Boolean = snapshot.snoozedVersion == version && nowMillis < snapshot.snoozeUntilMillis
}

object UpdateNotificationPolicy {
    private const val NOTIFICATION_PERMISSION_SDK = 33

    fun canPostNotification(sdkInt: Int, granted: Boolean): Boolean = sdkInt < NOTIFICATION_PERMISSION_SDK || granted
}

object UpdateProgressThrottle {
    fun shouldReport(lastPercent: Int?, lastAtMillis: Long, percent: Int?, nowMillis: Long): Boolean {
        if (lastPercent == null) {
            return true
        }
        if (percent == null) {
            return nowMillis - lastAtMillis >= UpdateConfig.PROGRESS_TIME_STEP_MS
        }
        val delta = kotlin.math.abs(percent - lastPercent)
        return delta >= UpdateConfig.PROGRESS_PERCENT_STEP ||
            nowMillis - lastAtMillis >= UpdateConfig.PROGRESS_TIME_STEP_MS
    }
}

object ForegroundCheckThrottle {
    fun shouldCheck(lastCheckAtMillis: Long, nowMillis: Long): Boolean {
        if (lastCheckAtMillis <= 0) {
            return true
        }
        return nowMillis - lastCheckAtMillis >= UpdateConfig.FOREGROUND_CHECK_INTERVAL_MS
    }
}
