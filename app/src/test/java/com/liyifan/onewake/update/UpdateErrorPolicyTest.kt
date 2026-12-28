// [INPUT]: 依赖 UpdateErrorPolicy、UpdateErrorKind、ErrorDisposition、VerificationFailure 与 UpdateConfig
// [OUTPUT]: 提供错误分级、HTTP 状态归类、校验失败映射与单次内 4 次 / WorkManager 3 次重试上限单测
// [POS]: update 包错误分级纯逻辑测试。区分可重试、永久与安装不兼容三类，验证重试判定边界。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateErrorPolicyTest {
    @Test
    fun disposition_groups_errors_into_retryable_permanent_incompatible() {
        listOf(
            UpdateErrorKind.NETWORK_UNAVAILABLE,
            UpdateErrorKind.TIMEOUT,
            UpdateErrorKind.CONNECTION_FAILED,
            UpdateErrorKind.DOWNLOAD_FAILED,
            UpdateErrorKind.HTTP_RETRYABLE,
            UpdateErrorKind.APK_EMPTY,
        ).forEach { kind ->
            assertEquals("$kind 应为可重试", ErrorDisposition.RETRYABLE, UpdateErrorPolicy.disposition(kind))
            assertTrue(UpdateErrorPolicy.isRetryable(kind))
        }
        listOf(
            UpdateErrorKind.HTTP_FORBIDDEN,
            UpdateErrorKind.HTTP_NOT_FOUND,
            UpdateErrorKind.HTTP_PERMANENT,
            UpdateErrorKind.REDIRECT_INVALID,
            UpdateErrorKind.INSTALL_FAILED,
        ).forEach { kind ->
            assertEquals("$kind 应为永久失败", ErrorDisposition.PERMANENT, UpdateErrorPolicy.disposition(kind))
        }
        listOf(
            UpdateErrorKind.INCOMPATIBLE_UNPARSEABLE,
            UpdateErrorKind.INCOMPATIBLE_PACKAGE,
            UpdateErrorKind.INCOMPATIBLE_VERSION_CODE,
            UpdateErrorKind.INCOMPATIBLE_VERSION_NAME,
            UpdateErrorKind.INCOMPATIBLE_SIGNATURE,
        ).forEach { kind ->
            assertEquals("$kind 应为安装不兼容", ErrorDisposition.INCOMPATIBLE, UpdateErrorPolicy.disposition(kind))
            assertTrue(UpdateErrorPolicy.isIncompatible(kind))
        }
    }

    @Test
    fun single_run_retries_stop_after_four_retries() {
        val kind = UpdateErrorKind.NETWORK_UNAVAILABLE
        (0 until UpdateConfig.MAX_NETWORK_RETRIES).forEach { retriesDone ->
            assertTrue(UpdateErrorPolicy.shouldRetryInRun(kind, retriesDone))
        }
        assertFalse(UpdateErrorPolicy.shouldRetryInRun(kind, UpdateConfig.MAX_NETWORK_RETRIES))
        assertFalse(UpdateErrorPolicy.shouldRetryInRun(UpdateErrorKind.HTTP_FORBIDDEN, 0))
    }

    @Test
    fun workmanager_retries_stop_at_three_attempts() {
        val kind = UpdateErrorKind.HTTP_RETRYABLE
        (0 until UpdateConfig.MAX_WORK_RETRIES).forEach { attempt ->
            assertTrue(UpdateErrorPolicy.shouldRetryWork(kind, attempt))
        }
        assertFalse(UpdateErrorPolicy.shouldRetryWork(kind, UpdateConfig.MAX_WORK_RETRIES))
        assertFalse(UpdateErrorPolicy.shouldRetryWork(UpdateErrorKind.HTTP_NOT_FOUND, 0))
    }

    @Test
    fun http_status_classification_matches_spec() {
        assertEquals(UpdateErrorKind.HTTP_RETRYABLE, UpdateErrorPolicy.classifyHttpStatus(408))
        assertEquals(UpdateErrorKind.HTTP_RETRYABLE, UpdateErrorPolicy.classifyHttpStatus(429))
        assertEquals(UpdateErrorKind.HTTP_RETRYABLE, UpdateErrorPolicy.classifyHttpStatus(500))
        assertEquals(UpdateErrorKind.HTTP_RETRYABLE, UpdateErrorPolicy.classifyHttpStatus(599))
        assertEquals(UpdateErrorKind.HTTP_FORBIDDEN, UpdateErrorPolicy.classifyHttpStatus(403))
        assertEquals(UpdateErrorKind.HTTP_NOT_FOUND, UpdateErrorPolicy.classifyHttpStatus(404))
        assertEquals(UpdateErrorKind.HTTP_PERMANENT, UpdateErrorPolicy.classifyHttpStatus(400))
    }

    @Test
    fun verification_failures_map_to_empty_or_incompatible_kinds() {
        assertEquals(UpdateErrorKind.APK_EMPTY, UpdateErrorPolicy.verificationFailureKind(VerificationFailure.EMPTY))
        assertEquals(
            UpdateErrorKind.INCOMPATIBLE_UNPARSEABLE,
            UpdateErrorPolicy.verificationFailureKind(VerificationFailure.UNPARSEABLE),
        )
        assertEquals(
            UpdateErrorKind.INCOMPATIBLE_PACKAGE,
            UpdateErrorPolicy.verificationFailureKind(VerificationFailure.PACKAGE_MISMATCH),
        )
        assertEquals(
            UpdateErrorKind.INCOMPATIBLE_VERSION_CODE,
            UpdateErrorPolicy.verificationFailureKind(VerificationFailure.VERSION_CODE_NOT_NEWER),
        )
        assertEquals(
            UpdateErrorKind.INCOMPATIBLE_VERSION_NAME,
            UpdateErrorPolicy.verificationFailureKind(VerificationFailure.VERSION_NAME_MISMATCH),
        )
        assertEquals(
            UpdateErrorKind.INCOMPATIBLE_SIGNATURE,
            UpdateErrorPolicy.verificationFailureKind(VerificationFailure.SIGNATURE_MISMATCH),
        )
    }
}
