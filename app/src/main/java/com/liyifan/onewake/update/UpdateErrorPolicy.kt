// [INPUT]: 依赖 UpdateConfig 与 UpdateModels
// [OUTPUT]: 提供 UpdateErrorKind、ErrorDisposition、错误分级（可重试/永久/不兼容）、HTTP 状态归类、校验失败映射与重试次数判定纯函数
// [POS]: update 包的错误分级纯逻辑。CheckPolicy、ResumePolicy、Worker 与管理器共用，决定是否重试与是否静默清理。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

enum class UpdateErrorKind {
    NETWORK_UNAVAILABLE,
    TIMEOUT,
    CONNECTION_FAILED,
    DOWNLOAD_FAILED,
    HTTP_RETRYABLE,
    APK_EMPTY,
    HTTP_FORBIDDEN,
    HTTP_NOT_FOUND,
    HTTP_PERMANENT,
    REDIRECT_INVALID,
    INCOMPATIBLE_UNPARSEABLE,
    INCOMPATIBLE_PACKAGE,
    INCOMPATIBLE_VERSION_CODE,
    INCOMPATIBLE_VERSION_NAME,
    INCOMPATIBLE_SIGNATURE,
    INSTALL_FAILED,
}

enum class ErrorDisposition { RETRYABLE, PERMANENT, INCOMPATIBLE }

object UpdateErrorPolicy {
    private const val RETRYABLE_HTTP_MIN = 500

    fun disposition(kind: UpdateErrorKind): ErrorDisposition = when (kind) {
        UpdateErrorKind.NETWORK_UNAVAILABLE,
        UpdateErrorKind.TIMEOUT,
        UpdateErrorKind.CONNECTION_FAILED,
        UpdateErrorKind.DOWNLOAD_FAILED,
        UpdateErrorKind.HTTP_RETRYABLE,
        UpdateErrorKind.APK_EMPTY,
        -> ErrorDisposition.RETRYABLE
        UpdateErrorKind.INCOMPATIBLE_UNPARSEABLE,
        UpdateErrorKind.INCOMPATIBLE_PACKAGE,
        UpdateErrorKind.INCOMPATIBLE_VERSION_CODE,
        UpdateErrorKind.INCOMPATIBLE_VERSION_NAME,
        UpdateErrorKind.INCOMPATIBLE_SIGNATURE,
        -> ErrorDisposition.INCOMPATIBLE
        UpdateErrorKind.HTTP_FORBIDDEN,
        UpdateErrorKind.HTTP_NOT_FOUND,
        UpdateErrorKind.HTTP_PERMANENT,
        UpdateErrorKind.REDIRECT_INVALID,
        UpdateErrorKind.INSTALL_FAILED,
        -> ErrorDisposition.PERMANENT
    }

    fun isRetryable(kind: UpdateErrorKind): Boolean = disposition(kind) == ErrorDisposition.RETRYABLE

    fun isIncompatible(kind: UpdateErrorKind): Boolean = disposition(kind) == ErrorDisposition.INCOMPATIBLE

    fun shouldRetryInRun(kind: UpdateErrorKind, retriesDone: Int): Boolean = isRetryable(kind) && retriesDone < UpdateConfig.MAX_NETWORK_RETRIES

    fun shouldRetryWork(kind: UpdateErrorKind, runAttemptCount: Int): Boolean = isRetryable(kind) && runAttemptCount < UpdateConfig.MAX_WORK_RETRIES

    fun classifyHttpStatus(statusCode: Int): UpdateErrorKind = when {
        statusCode == UpdateConfig.HTTP_FORBIDDEN -> UpdateErrorKind.HTTP_FORBIDDEN
        statusCode == UpdateConfig.HTTP_NOT_FOUND -> UpdateErrorKind.HTTP_NOT_FOUND
        statusCode == UpdateConfig.HTTP_REQUEST_TIMEOUT ||
            statusCode == UpdateConfig.HTTP_TOO_MANY_REQUESTS ||
            statusCode in RETRYABLE_HTTP_MIN..UpdateConfig.HTTP_SERVER_ERROR_MAX -> UpdateErrorKind.HTTP_RETRYABLE
        else -> UpdateErrorKind.HTTP_PERMANENT
    }

    fun verificationFailureKind(failure: VerificationFailure): UpdateErrorKind = when (failure) {
        VerificationFailure.EMPTY -> UpdateErrorKind.APK_EMPTY
        VerificationFailure.UNPARSEABLE -> UpdateErrorKind.INCOMPATIBLE_UNPARSEABLE
        VerificationFailure.PACKAGE_MISMATCH -> UpdateErrorKind.INCOMPATIBLE_PACKAGE
        VerificationFailure.VERSION_CODE_NOT_NEWER -> UpdateErrorKind.INCOMPATIBLE_VERSION_CODE
        VerificationFailure.VERSION_NAME_MISMATCH -> UpdateErrorKind.INCOMPATIBLE_VERSION_NAME
        VerificationFailure.SIGNATURE_MISMATCH -> UpdateErrorKind.INCOMPATIBLE_SIGNATURE
    }
}
