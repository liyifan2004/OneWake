// [INPUT]: 无外部依赖
// [OUTPUT]: 提供 UpdateStatus、UpdateTrigger、UpdateReadyMarker、UpdateSnapshot 与 VerificationFailure/VerificationResult 数据模型
// [POS]: update 包的数据模型。UpdateStore 持久化 UpdateSnapshot；策略纯函数与 UI 都读取它。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

enum class UpdateStatus { IDLE, AVAILABLE, DOWNLOADING, WAITING_WIFI, READY, ERROR }

enum class UpdateTrigger { AUTO, MANUAL }

data class UpdateReadyMarker(
    val state: String,
    val versionName: String,
    val tag: String,
    val fileName: String,
    val fileLength: Long,
    val lastModified: Long,
)

data class UpdateSnapshot(
    val status: UpdateStatus = UpdateStatus.IDLE,
    val availableVersion: String? = null,
    val availableTag: String? = null,
    val downloadedBytes: Long = 0,
    val totalBytes: Long? = null,
    val errorKind: UpdateErrorKind? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val ready: UpdateReadyMarker? = null,
    val skippedVersion: String? = null,
    val snoozedVersion: String? = null,
    val snoozeUntilMillis: Long = 0,
    val cancelledDownloadVersion: String? = null,
    val pendingInstall: Boolean = false,
    val lastCheckAtMillis: Long = 0,
    val downloadTriggerManual: Boolean = false,
)

enum class VerificationFailure {
    EMPTY,
    UNPARSEABLE,
    PACKAGE_MISMATCH,
    VERSION_CODE_NOT_NEWER,
    VERSION_NAME_MISMATCH,
    SIGNATURE_MISMATCH,
}

sealed interface VerificationResult {
    data object Valid : VerificationResult
    data class Invalid(val failure: VerificationFailure) : VerificationResult
}
