// [INPUT]: 依赖 UpdateConfig、UpdateModels 与 UpdateErrorPolicy
// [OUTPUT]: 提供 chooseValidator（ETag 优先）、buildResumeHeaders（长度>0 时 Range + If-Range）、DownloadResponseDecision 与 classifyResumeResponse（206/200/416/412 分类，412 只重启一次）
// [POS]: update 包的断点续传纯策略。UpdateDownloader 依此构造请求头并处理响应，测试无需网络即可验证。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

sealed interface DownloadResponseDecision {
    data object Append : DownloadResponseDecision
    data object Rewrite : DownloadResponseDecision
    data object VerifyExisting : DownloadResponseDecision
    data object RestartFromZero : DownloadResponseDecision
    data class Failure(val kind: UpdateErrorKind) : DownloadResponseDecision
}

object ResumePolicy {
    private const val HEADER_RANGE = "Range"
    private const val HEADER_IF_RANGE = "If-Range"

    fun chooseValidator(etag: String?, lastModified: String?): String? = etag?.takeIf { it.isNotBlank() } ?: lastModified?.takeIf { it.isNotBlank() }

    fun buildResumeHeaders(downloadedBytes: Long, etag: String?, lastModified: String?): Map<String, String> {
        if (downloadedBytes <= 0) {
            return emptyMap()
        }
        val headers = mutableMapOf(HEADER_RANGE to "bytes=$downloadedBytes-")
        chooseValidator(etag, lastModified)?.let { validator -> headers[HEADER_IF_RANGE] = validator }
        return headers
    }

    fun classifyResumeResponse(statusCode: Int, restartUsed: Boolean): DownloadResponseDecision = when (statusCode) {
        UpdateConfig.HTTP_PARTIAL_CONTENT -> DownloadResponseDecision.Append
        UpdateConfig.HTTP_OK -> DownloadResponseDecision.Rewrite
        UpdateConfig.HTTP_RANGE_NOT_SATISFIABLE -> DownloadResponseDecision.VerifyExisting
        UpdateConfig.HTTP_PRECONDITION_FAILED -> if (restartUsed) {
            DownloadResponseDecision.Failure(UpdateErrorKind.HTTP_PERMANENT)
        } else {
            DownloadResponseDecision.RestartFromZero
        }
        else -> DownloadResponseDecision.Failure(UpdateErrorPolicy.classifyHttpStatus(statusCode))
    }
}
