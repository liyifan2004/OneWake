// [INPUT]: 依赖 androidx.compose.runtime.Composable、androidx.compose.ui.res.stringResource、R.string、update 包 UpdateSnapshot/UpdateStatus/UpdateErrorKind 与 java.util.Locale
// [OUTPUT]: 提供 updateStatusText、updateBannerTitle、updateErrorText、updateBannerErrorText 文案函数与 formatUpdateBytes 字节格式化纯函数，覆盖 IDLE/AVAILABLE/DOWNLOADING/WAITING_WIFI/READY/ERROR 与全部错误分级
// [POS]: ui 包的自动更新文案映射唯一来源。UpdateBanner、UpdateSettingsCard 与 UpdateReadyDialog 共用状态文案；横幅错误原因用单行短句，不重复「失败」词。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.liyifan.onewake.R
import com.liyifan.onewake.update.UpdateErrorKind
import com.liyifan.onewake.update.UpdateSnapshot
import com.liyifan.onewake.update.UpdateStatus
import java.util.Locale

@Composable
fun updateStatusText(snapshot: UpdateSnapshot): String = when (snapshot.status) {
    UpdateStatus.IDLE -> stringResource(R.string.update_status_idle)
    UpdateStatus.AVAILABLE -> stringResource(R.string.update_status_available, snapshot.availableVersion.orEmpty())
    UpdateStatus.DOWNLOADING -> downloadProgressText(snapshot, R.string.update_status_downloading, R.string.update_status_downloading_unknown)
    UpdateStatus.WAITING_WIFI -> stringResource(R.string.update_status_waiting_wifi)
    UpdateStatus.READY -> stringResource(R.string.update_status_ready, snapshot.ready?.versionName ?: snapshot.availableVersion.orEmpty())
    UpdateStatus.ERROR -> stringResource(R.string.update_status_error, updateErrorText(snapshot.errorKind))
}

@Composable
fun updateBannerTitle(snapshot: UpdateSnapshot): String = when (snapshot.status) {
    UpdateStatus.IDLE -> ""
    UpdateStatus.AVAILABLE -> stringResource(R.string.update_banner_available, snapshot.availableVersion.orEmpty())
    UpdateStatus.DOWNLOADING -> downloadProgressText(snapshot, R.string.update_banner_downloading, R.string.update_banner_downloading_unknown)
    UpdateStatus.WAITING_WIFI -> stringResource(R.string.update_banner_waiting_wifi)
    UpdateStatus.READY -> stringResource(R.string.update_banner_ready, snapshot.ready?.versionName ?: snapshot.availableVersion.orEmpty())
    UpdateStatus.ERROR -> stringResource(R.string.update_banner_error)
}

@Composable
fun updateErrorText(kind: UpdateErrorKind?): String = stringResource(
    when (kind) {
        UpdateErrorKind.NETWORK_UNAVAILABLE -> R.string.update_error_network_unavailable
        UpdateErrorKind.TIMEOUT -> R.string.update_error_timeout
        UpdateErrorKind.CONNECTION_FAILED -> R.string.update_error_connection_failed
        UpdateErrorKind.DOWNLOAD_FAILED -> R.string.update_error_download_failed
        UpdateErrorKind.HTTP_RETRYABLE -> R.string.update_error_http_retryable
        UpdateErrorKind.APK_EMPTY -> R.string.update_error_apk_empty
        UpdateErrorKind.HTTP_FORBIDDEN -> R.string.update_error_http_forbidden
        UpdateErrorKind.HTTP_NOT_FOUND -> R.string.update_error_http_not_found
        UpdateErrorKind.HTTP_PERMANENT -> R.string.update_error_http_permanent
        UpdateErrorKind.REDIRECT_INVALID -> R.string.update_error_redirect_invalid
        UpdateErrorKind.INCOMPATIBLE_UNPARSEABLE,
        UpdateErrorKind.INCOMPATIBLE_PACKAGE,
        UpdateErrorKind.INCOMPATIBLE_VERSION_CODE,
        UpdateErrorKind.INCOMPATIBLE_VERSION_NAME,
        UpdateErrorKind.INCOMPATIBLE_SIGNATURE,
        -> R.string.update_error_incompatible
        UpdateErrorKind.INSTALL_FAILED -> R.string.update_error_install_failed
        null -> R.string.update_error_http_permanent
    },
)

@Composable
fun updateBannerErrorText(kind: UpdateErrorKind?): String = stringResource(
    when (kind) {
        UpdateErrorKind.NETWORK_UNAVAILABLE -> R.string.update_error_network_unavailable
        UpdateErrorKind.TIMEOUT -> R.string.update_error_timeout
        UpdateErrorKind.CONNECTION_FAILED -> R.string.update_banner_error_connection
        UpdateErrorKind.DOWNLOAD_FAILED -> R.string.update_banner_error_download
        UpdateErrorKind.HTTP_RETRYABLE -> R.string.update_banner_error_server
        UpdateErrorKind.APK_EMPTY,
        UpdateErrorKind.INCOMPATIBLE_UNPARSEABLE,
        UpdateErrorKind.INCOMPATIBLE_PACKAGE,
        UpdateErrorKind.INCOMPATIBLE_VERSION_CODE,
        UpdateErrorKind.INCOMPATIBLE_VERSION_NAME,
        UpdateErrorKind.INCOMPATIBLE_SIGNATURE,
        -> R.string.update_banner_error_verify
        UpdateErrorKind.HTTP_FORBIDDEN -> R.string.update_error_http_forbidden
        UpdateErrorKind.HTTP_NOT_FOUND -> R.string.update_error_http_not_found
        UpdateErrorKind.HTTP_PERMANENT -> R.string.update_banner_error_request
        UpdateErrorKind.REDIRECT_INVALID -> R.string.update_error_redirect_invalid
        UpdateErrorKind.INSTALL_FAILED -> R.string.update_error_install_failed
        null -> R.string.update_banner_error_unknown
    },
)

fun formatUpdateBytes(bytes: Long): String {
    val safeBytes = bytes.coerceAtLeast(0L)
    if (safeBytes < BYTES_PER_KILOBYTE) {
        return "$safeBytes B"
    }
    var value = safeBytes.toDouble() / BYTES_PER_KILOBYTE
    var unitIndex = 0
    while (value >= BYTES_PER_KILOBYTE && unitIndex < BYTE_UNITS.lastIndex) {
        value /= BYTES_PER_KILOBYTE
        unitIndex++
    }
    val formatted = String.format(Locale.US, "%.1f", value).removeSuffix(".0")
    return "$formatted ${BYTE_UNITS[unitIndex]}"
}

@Composable
private fun downloadProgressText(snapshot: UpdateSnapshot, progressRes: Int, unknownRes: Int): String {
    val total = snapshot.totalBytes
    if (total == null || total <= 0L) {
        return stringResource(unknownRes)
    }
    val percent = (snapshot.downloadedBytes * PERCENT_MAX / total).toInt().coerceIn(0, PERCENT_MAX)
    return stringResource(progressRes, percent)
}

private const val PERCENT_MAX = 100
private const val BYTES_PER_KILOBYTE = 1024.0
private val BYTE_UNITS = listOf("KB", "MB", "GB")
