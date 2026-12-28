// [INPUT]: 依赖 java.net.HttpURLConnection/URL/IOException 等、java.io.File/FileOutputStream/InputStream、UpdateConfig、UpdateModels、UpdateErrorPolicy 与 ResumePolicy
// [OUTPUT]: 提供 UpdateDownloader.download：支持 Range + If-Range 断点续传（临时文件长度为准）、206 追加/200 重写/416 直接校验/412 仅重启一次、连接 30s / 读取 60s、单次内最多 4 次重试、取消或失败保留临时文件、节流进度回调
// [POS]: update 包的唯一下载网络入口。UpdateDownloadWorker 调用它把内容写入 updates/app-release.apk.part；只有校验失败由 Worker 删除临时文件。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.ProtocolException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

sealed interface DownloadOutcome {
    data class Completed(val etag: String?, val lastModified: String?) : DownloadOutcome
    data class Failed(val kind: UpdateErrorKind) : DownloadOutcome
    data object Cancelled : DownloadOutcome
}

data class DownloadRequest(
    val url: String,
    val tempFile: File,
    val etag: String?,
    val lastModified: String?,
    val isActive: () -> Boolean,
    val onValidator: (String?, String?) -> Unit,
    val onProgress: (downloaded: Long, total: Long?) -> Unit,
)

class UpdateDownloader(private val userAgent: String) {
    fun download(request: DownloadRequest): DownloadOutcome {
        val validator = ValidatorState(etag = request.etag, lastModified = request.lastModified)
        var retriesDone = 0
        var restartUsed = false
        var result: DownloadOutcome? = null
        while (result == null && request.isActive()) {
            val attempt = attemptDownload(request, validator, restartUsed)
            when (attempt) {
                Attempt.Success -> result = DownloadOutcome.Completed(validator.etag, validator.lastModified)
                Attempt.Cancelled -> result = DownloadOutcome.Cancelled
                Attempt.Restart -> {
                    restartUsed = true
                    request.tempFile.delete()
                }
                is Attempt.Retryable -> if (UpdateErrorPolicy.shouldRetryInRun(attempt.kind, retriesDone)) {
                    retriesDone++
                } else {
                    result = DownloadOutcome.Failed(attempt.kind)
                }
                is Attempt.Permanent -> result = DownloadOutcome.Failed(attempt.kind)
            }
        }
        return result ?: DownloadOutcome.Cancelled
    }

    private fun attemptDownload(
        request: DownloadRequest,
        validator: ValidatorState,
        restartUsed: Boolean,
    ): Attempt {
        var connection: HttpURLConnection? = null
        var input: InputStream? = null
        var output: FileOutputStream? = null
        return try {
            val existingBytes = if (request.tempFile.exists()) request.tempFile.length() else 0L
            val headers = ResumePolicy.buildResumeHeaders(existingBytes, validator.etag, validator.lastModified)
            connection = openConnection(request.url, headers)
            val statusCode = connection.responseCode
            val decision = ResumePolicy.classifyResumeResponse(statusCode, restartUsed)
            when (decision) {
                DownloadResponseDecision.RestartFromZero -> Attempt.Restart
                DownloadResponseDecision.VerifyExisting -> Attempt.Success
                is DownloadResponseDecision.Failure -> failureAttempt(decision.kind)
                DownloadResponseDecision.Append, DownloadResponseDecision.Rewrite -> {
                    val append = decision == DownloadResponseDecision.Append
                    captureValidators(connection, validator, fresh = !append, onValidator = request.onValidator)
                    val totalBytes = resolveTotalBytes(connection, append = append, existingBytes = existingBytes)
                    output = FileOutputStream(request.tempFile, append)
                    input = connection.inputStream
                    val copyState = CopyState(input, output, append, existingBytes, totalBytes)
                    val completed = copyStream(copyState, request.isActive, request.onProgress)
                    if (!completed) return Attempt.Cancelled
                    Attempt.Success
                }
            }
        } catch (error: IOException) {
            if (!request.isActive()) {
                Attempt.Cancelled
            } else {
                failureAttempt(mapIOException(error))
            }
        } finally {
            closeQuietly(input)
            closeQuietly(output)
            connection?.disconnect()
        }
    }

    private fun openConnection(url: String, headers: Map<String, String>): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = HTTP_METHOD_GET
        connection.connectTimeout = UpdateConfig.DOWNLOAD_CONNECT_TIMEOUT_MS
        connection.readTimeout = UpdateConfig.DOWNLOAD_READ_TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty(HEADER_USER_AGENT, userAgent)
        connection.setRequestProperty(HEADER_ACCEPT_ENCODING, ACCEPT_ENCODING_IDENTITY)
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        connection.connect()
        return connection
    }

    private fun captureValidators(
        connection: HttpURLConnection,
        validator: ValidatorState,
        fresh: Boolean,
        onValidator: (String?, String?) -> Unit,
    ) {
        val responseEtag = connection.getHeaderField(HEADER_ETAG)?.takeIf { it.isNotBlank() }
        val responseLastModified = connection.getHeaderField(HEADER_LAST_MODIFIED)?.takeIf { it.isNotBlank() }
        if (fresh) {
            validator.etag = responseEtag
            validator.lastModified = responseLastModified
        } else {
            if (responseEtag != null) validator.etag = responseEtag
            if (responseLastModified != null) validator.lastModified = responseLastModified
        }
        onValidator(validator.etag, validator.lastModified)
    }

    private fun resolveTotalBytes(connection: HttpURLConnection, append: Boolean, existingBytes: Long): Long? {
        if (append) {
            parseContentRangeTotal(connection.getHeaderField(HEADER_CONTENT_RANGE))?.let { return it }
        }
        val length = connection.contentLengthLong
        if (length <= 0) {
            return null
        }
        return if (append) existingBytes + length else length
    }

    private fun parseContentRangeTotal(header: String?): Long? {
        val value = header?.trim() ?: return null
        val slashIndex = value.lastIndexOf('/')
        if (slashIndex < 0) {
            return null
        }
        return value.substring(slashIndex + 1).trim().toLongOrNull()?.takeIf { it > 0 }
    }

    private fun copyStream(
        state: CopyState,
        isActive: () -> Boolean,
        onProgress: (Long, Long?) -> Unit,
    ): Boolean {
        val buffer = ByteArray(UpdateConfig.COPY_BUFFER_BYTES)
        var downloaded = if (state.append) state.existingBytes else 0L
        if (!state.append) {
            state.output.channel.truncate(0)
        }
        while (isActive()) {
            val read = state.input.read(buffer)
            if (read < 0) {
                state.output.flush()
                return true
            }
            state.output.write(buffer, 0, read)
            downloaded += read
            onProgress(downloaded, state.totalBytes)
        }
        return false
    }

    private fun failureAttempt(kind: UpdateErrorKind): Attempt = when (UpdateErrorPolicy.disposition(kind)) {
        ErrorDisposition.RETRYABLE -> Attempt.Retryable(kind)
        ErrorDisposition.PERMANENT, ErrorDisposition.INCOMPATIBLE -> Attempt.Permanent(kind)
    }

    private fun mapIOException(error: IOException): UpdateErrorKind = when (error) {
        is ProtocolException -> UpdateErrorKind.REDIRECT_INVALID
        is SocketTimeoutException -> UpdateErrorKind.TIMEOUT
        is UnknownHostException -> UpdateErrorKind.NETWORK_UNAVAILABLE
        is ConnectException -> UpdateErrorKind.CONNECTION_FAILED
        else -> UpdateErrorKind.DOWNLOAD_FAILED
    }

    private fun closeQuietly(closeable: java.io.Closeable?) {
        try {
            closeable?.close()
        } catch (_: IOException) {
            // 关闭失败不覆盖已得到的下载结果；临时文件长度仍以下次请求时磁盘实际长度为准。
        }
    }

    private class ValidatorState(var etag: String?, var lastModified: String?)

    private class CopyState(
        val input: InputStream,
        val output: FileOutputStream,
        val append: Boolean,
        val existingBytes: Long,
        val totalBytes: Long?,
    )

    private sealed interface Attempt {
        data object Success : Attempt
        data object Cancelled : Attempt
        data object Restart : Attempt
        data class Retryable(val kind: UpdateErrorKind) : Attempt
        data class Permanent(val kind: UpdateErrorKind) : Attempt
    }

    private companion object {
        const val HTTP_METHOD_GET = "GET"
        const val HEADER_USER_AGENT = "User-Agent"
        const val HEADER_ACCEPT_ENCODING = "Accept-Encoding"
        const val ACCEPT_ENCODING_IDENTITY = "identity"
        const val HEADER_ETAG = "ETag"
        const val HEADER_LAST_MODIFIED = "Last-Modified"
        const val HEADER_CONTENT_RANGE = "Content-Range"
    }
}
