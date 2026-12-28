// [INPUT]: 依赖 CheckPolicy、CheckOutcome、UpdateConfig、UpdateErrorKind 与 UpdateErrorPolicy
// [OUTPUT]: 提供检查响应分类单测：302 tag、302 缺失/非法重定向、无 tag 尚无发布、404、403、408/429/5xx 可重试与其余永久失败
// [POS]: update 包检查响应分类测试。确保检查端绝不跟随重定向且只从 Location 读 /releases/tag/<tag>。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckPolicyTest {
    @Test
    fun redirect_302_with_tag_location_returns_found_release() {
        val outcome = CheckPolicy.classify(
            UpdateConfig.HTTP_MOVED_TEMPORARILY,
            "https://github.com/liyifan2004/OneWake/releases/tag/v0.3.0",
        )

        assertEquals(CheckOutcome.Found("v0.3.0", "0.3.0"), outcome)
    }

    @Test
    fun redirect_to_releases_without_tag_is_no_release() {
        val outcome = CheckPolicy.classify(
            UpdateConfig.HTTP_MOVED_TEMPORARILY,
            "https://github.com/liyifan2004/OneWake/releases",
        )

        assertEquals(CheckOutcome.NoRelease, outcome)
    }

    @Test
    fun missing_or_illegal_redirect_is_permanent_failure() {
        val missingLocation = CheckPolicy.classify(UpdateConfig.HTTP_MOVED_TEMPORARILY, null)
        val illegalTag = CheckPolicy.classify(
            UpdateConfig.HTTP_MOVED_TEMPORARILY,
            "https://github.com/liyifan2004/OneWake/releases/tag/latest",
        )
        val otherRedirect = CheckPolicy.classify(301, "/somewhere")

        assertEquals(CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID), missingLocation)
        assertEquals(CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID), illegalTag)
        assertEquals(CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID), otherRedirect)
        assertFalse(UpdateErrorPolicy.isRetryable(UpdateErrorKind.REDIRECT_INVALID))
    }

    @Test
    fun not_found_is_no_release_and_forbidden_is_permanent() {
        assertEquals(CheckOutcome.NoRelease, CheckPolicy.classify(UpdateConfig.HTTP_NOT_FOUND, null))
        val forbidden = CheckPolicy.classify(UpdateConfig.HTTP_FORBIDDEN, null)
        assertEquals(CheckOutcome.Failure(UpdateErrorKind.HTTP_FORBIDDEN), forbidden)
        assertFalse(UpdateErrorPolicy.isRetryable(UpdateErrorKind.HTTP_FORBIDDEN))
    }

    @Test
    fun timeout_rate_limit_and_server_errors_are_retryable() {
        listOf(408, 429, 500, 502, 599).forEach { code ->
            val outcome = CheckPolicy.classify(code, null)
            assertEquals("HTTP $code 应为可重试", CheckOutcome.Failure(UpdateErrorKind.HTTP_RETRYABLE), outcome)
            assertTrue(UpdateErrorPolicy.isRetryable(UpdateErrorKind.HTTP_RETRYABLE))
        }
    }
}
