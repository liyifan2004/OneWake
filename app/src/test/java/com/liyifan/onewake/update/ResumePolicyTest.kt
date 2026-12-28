// [INPUT]: 依赖 ResumePolicy、DownloadResponseDecision、UpdateConfig、UpdateErrorKind 与 UpdateErrorPolicy
// [OUTPUT]: 提供续传请求头（Range/If-Range ETag 优先）与响应分类（206 追加/200 重写/416 直接校验/412 只重启一次/错误分级）单测
// [POS]: update 包断点续传纯策略测试。覆盖临时文件长度为 0 时不带 Range、无 ETag 回退 Last-Modified。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResumePolicyTest {
    @Test
    fun headers_are_empty_when_no_existing_bytes() {
        assertEquals(emptyMap<String, String>(), ResumePolicy.buildResumeHeaders(0, "etag-1", "date-1"))
    }

    @Test
    fun headers_use_range_and_prefer_etag_for_if_range() {
        val headers = ResumePolicy.buildResumeHeaders(1024, "etag-1", "Mon, 01 Jan 2026 00:00:00 GMT")

        assertEquals("bytes=1024-", headers["Range"])
        assertEquals("etag-1", headers["If-Range"])
    }

    @Test
    fun headers_fall_back_to_last_modified_and_omit_if_range_when_no_validator() {
        val withLastModified = ResumePolicy.buildResumeHeaders(50, null, "Mon, 01 Jan 2026 00:00:00 GMT")
        val withoutValidator = ResumePolicy.buildResumeHeaders(50, null, null)

        assertEquals("bytes=50-", withLastModified["Range"])
        assertEquals("Mon, 01 Jan 2026 00:00:00 GMT", withLastModified["If-Range"])
        assertEquals(mapOf("Range" to "bytes=50-"), withoutValidator)
        assertEquals(null, ResumePolicy.chooseValidator("", " "))
    }

    @Test
    fun response_classification_maps_206_200_416_412() {
        assertEquals(
            DownloadResponseDecision.Append,
            ResumePolicy.classifyResumeResponse(206, restartUsed = false),
        )
        assertEquals(
            DownloadResponseDecision.Rewrite,
            ResumePolicy.classifyResumeResponse(200, restartUsed = false),
        )
        assertEquals(
            DownloadResponseDecision.VerifyExisting,
            ResumePolicy.classifyResumeResponse(416, restartUsed = false),
        )
        assertEquals(
            DownloadResponseDecision.RestartFromZero,
            ResumePolicy.classifyResumeResponse(412, restartUsed = false),
        )
        assertEquals(
            DownloadResponseDecision.Failure(UpdateErrorKind.HTTP_PERMANENT),
            ResumePolicy.classifyResumeResponse(412, restartUsed = true),
        )
    }

    @Test
    fun other_status_codes_reuse_error_classification() {
        assertEquals(
            DownloadResponseDecision.Failure(UpdateErrorKind.HTTP_RETRYABLE),
            ResumePolicy.classifyResumeResponse(503, restartUsed = false),
        )
        assertEquals(
            DownloadResponseDecision.Failure(UpdateErrorKind.HTTP_FORBIDDEN),
            ResumePolicy.classifyResumeResponse(403, restartUsed = false),
        )
        assertEquals(
            DownloadResponseDecision.Failure(UpdateErrorKind.HTTP_NOT_FOUND),
            ResumePolicy.classifyResumeResponse(404, restartUsed = false),
        )
        val permanent = ResumePolicy.classifyResumeResponse(400, restartUsed = false)
        assertTrue(permanent is DownloadResponseDecision.Failure)
        assertEquals(ErrorDisposition.PERMANENT, UpdateErrorPolicy.disposition((permanent as DownloadResponseDecision.Failure).kind))
    }
}
