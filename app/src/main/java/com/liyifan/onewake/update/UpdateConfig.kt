// [INPUT]: 无外部依赖
// [OUTPUT]: 提供自动更新全部常量：仓库地址、超时、重试与退避、检查周期与节流、进度节流、WorkManager 唯一任务名、文件名与就绪状态
// [POS]: update 包的配置单一来源。网络、Worker、策略与 UI 共用这些常量，避免散落魔法数字。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

object UpdateConfig {
    const val REPOSITORY_OWNER = "liyifan2004"
    const val REPOSITORY_NAME = "OneWake"
    const val RELEASES_LATEST_URL = "https://github.com/liyifan2004/OneWake/releases/latest"
    const val RELEASE_ASSET_NAME = "app-release.apk"
    const val UPDATES_DIR_NAME = "updates"
    const val APK_FILE_NAME = "app-release.apk"
    const val TEMP_FILE_NAME = "app-release.apk.part"
    const val READY_STATE_VERIFIED = "VERIFIED"

    const val CHECK_CONNECT_TIMEOUT_MS = 10_000
    const val CHECK_READ_TIMEOUT_MS = 15_000
    const val DOWNLOAD_CONNECT_TIMEOUT_MS = 30_000
    const val DOWNLOAD_READ_TIMEOUT_MS = 60_000

    const val MAX_WORK_RETRIES = 3
    const val MAX_NETWORK_RETRIES = 4
    const val BACKOFF_MINUTES = 10L
    const val PERIODIC_CHECK_HOURS = 6L
    const val PERIODIC_INITIAL_DELAY_MINUTES = 15L
    const val FOREGROUND_CHECK_INTERVAL_MS = 60_000L
    const val SNOOZE_DURATION_MS = 24L * 60L * 60L * 1000L

    const val PROGRESS_PERCENT_STEP = 1
    const val PROGRESS_TIME_STEP_MS = 1_000L
    const val COPY_BUFFER_BYTES = 8 * 1024
    const val PERCENT_MAX = 100

    const val UNIQUE_DOWNLOAD_WORK = "update_pending_download"
    const val UNIQUE_PERIODIC_WORK = "update_periodic_check"

    const val KEY_TAG = "tag"
    const val KEY_VERSION = "version"
    const val KEY_MANUAL = "manual"

    const val HTTP_OK = 200
    const val HTTP_PARTIAL_CONTENT = 206
    const val HTTP_MOVED_TEMPORARILY = 302
    const val HTTP_NOT_MODIFIED = 304
    const val HTTP_PRECONDITION_FAILED = 412
    const val HTTP_RANGE_NOT_SATISFIABLE = 416
    const val HTTP_FORBIDDEN = 403
    const val HTTP_NOT_FOUND = 404
    const val HTTP_REQUEST_TIMEOUT = 408
    const val HTTP_TOO_MANY_REQUESTS = 429
    const val HTTP_SERVER_ERROR_MIN = 500
    const val HTTP_SERVER_ERROR_MAX = 599
    const val HTTP_REDIRECT_MIN = 300
    const val HTTP_REDIRECT_MAX = 399

    fun releaseAssetUrl(tag: String): String = "https://github.com/$REPOSITORY_OWNER/$REPOSITORY_NAME/releases/download/$tag/$RELEASE_ASSET_NAME"

    fun userAgent(versionName: String): String = "OneWake/$versionName (Android)"
}
