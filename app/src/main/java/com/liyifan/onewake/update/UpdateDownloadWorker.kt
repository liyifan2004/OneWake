// [INPUT]: 依赖 WorkManager CoroutineWorker/ForegroundInfo、android.content.Context、android.content.pm.ServiceInfo、android.os.Build、NotificationHelper、appContainer()、UpdateConfig/Models/ErrorPolicy/FilePolicy/NotificationPolicy/ProgressThrottle/Downloader/Verifier/VerificationResult 与 kotlinx.coroutines
// [OUTPUT]: 提供 UpdateDownloadWorker：CoroutineWorker + DATA_SYNC 前台服务 + 独立通知 ID，按快照与输入调用断点续传下载、进度节流更新状态/通知、下载完成一级校验、成功发布就绪标记、校验失败删除临时文件、可重试错误按退避/上限 Result.retry()
// [POS]: update 包的后台下载执行器。由 UpdateWorkScheduler 以 update_pending_download 唯一任务入队；取消或失败保留临时文件，只有校验失败才删。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.liyifan.onewake.appContainer
import com.liyifan.onewake.platform.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class UpdateDownloadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer()
        val store = container.updateStore
        val files = container.updateFiles
        val snapshot = store.current()
        val tag = inputData.getString(UpdateConfig.KEY_TAG) ?: snapshot.availableTag ?: return Result.failure()
        val version = inputData.getString(UpdateConfig.KEY_VERSION) ?: snapshot.availableVersion ?: return Result.failure()
        val manual = inputData.getBoolean(UpdateConfig.KEY_MANUAL, snapshot.downloadTriggerManual)
        if (!files.ensureDirectory()) {
            return finishFailure(UpdateErrorKind.DOWNLOAD_FAILED)
        }
        setForeground(createForegroundInfo(percentOf(snapshot.downloadedBytes, snapshot.totalBytes)))
        store.update {
            it.copy(
                status = UpdateStatus.DOWNLOADING,
                availableTag = tag,
                availableVersion = version,
                errorKind = null,
                downloadTriggerManual = manual,
            )
        }
        var lastPercent: Int? = null
        var lastReportAt = 0L
        val outcome = withContext(Dispatchers.IO) {
            container.updateDownloader.download(
                DownloadRequest(
                    url = VersionContract.releaseAssetUrl(tag),
                    tempFile = files.tempApk,
                    etag = store.current().etag,
                    lastModified = store.current().lastModified,
                    isActive = { !isStopped },
                    onValidator = { etag, lastModified ->
                        store.update { it.copy(etag = etag, lastModified = lastModified) }
                    },
                    onProgress = { downloaded, total ->
                        val percent = percentOf(downloaded, total)
                        val now = System.currentTimeMillis()
                        if (UpdateProgressThrottle.shouldReport(lastPercent, lastReportAt, percent, now)) {
                            lastPercent = percent
                            lastReportAt = now
                            store.update { it.copy(downloadedBytes = downloaded, totalBytes = total) }
                            reportNotification(percent)
                        }
                    },
                ),
            )
        }
        return when (outcome) {
            is DownloadOutcome.Cancelled -> onCancelled()
            is DownloadOutcome.Failed -> onDownloadFailed(outcome.kind, manual)
            is DownloadOutcome.Completed -> onDownloadCompleted(tag, version, manual)
        }
    }

    private fun onCancelled(): Result {
        applicationContext.appContainer().notifications.cancelUpdateNotification()
        return Result.failure()
    }

    private fun onDownloadFailed(kind: UpdateErrorKind, manual: Boolean): Result {
        if (UpdateErrorPolicy.isRetryable(kind)) {
            return retryOrFail(kind)
        }
        val container = applicationContext.appContainer()
        container.notifications.cancelUpdateNotification()
        if (UpdateErrorPolicy.isIncompatible(kind)) {
            handleIncompatible(kind, manual)
            return Result.failure()
        }
        container.updateStore.update {
            it.copy(status = UpdateStatus.ERROR, errorKind = kind, downloadedBytes = container.updateFiles.tempLength())
        }
        return Result.failure()
    }

    private suspend fun onDownloadCompleted(tag: String, version: String, manual: Boolean): Result {
        val container = applicationContext.appContainer()
        val store = container.updateStore
        val files = container.updateFiles
        val verification = withContext(Dispatchers.IO) { container.updateVerifier.verify(files.tempApk, tag) }
        return when (verification) {
            VerificationResult.Valid -> publishReady(tag, version)
            is VerificationResult.Invalid -> onVerificationFailed(verification.failure, manual)
        }
    }

    private fun publishReady(tag: String, version: String): Result {
        val container = applicationContext.appContainer()
        val store = container.updateStore
        val files = container.updateFiles
        if (!files.publishFinal()) {
            container.notifications.cancelUpdateNotification()
            store.update { it.copy(status = UpdateStatus.ERROR, errorKind = UpdateErrorKind.DOWNLOAD_FAILED) }
            return Result.failure()
        }
        val marker = UpdateFilePolicy.createReadyMarker(version, tag, files.finalApk)
        store.update {
            it.copy(
                status = UpdateStatus.READY,
                ready = marker,
                downloadedBytes = files.finalApk.length(),
                totalBytes = files.finalApk.length(),
                errorKind = null,
                etag = null,
                lastModified = null,
            )
        }
        container.notifications.cancelUpdateNotification()
        return Result.success()
    }

    private fun onVerificationFailed(failure: VerificationFailure, manual: Boolean): Result {
        val container = applicationContext.appContainer()
        val files = container.updateFiles
        files.tempApk.delete()
        val kind = UpdateErrorPolicy.verificationFailureKind(failure)
        if (kind == UpdateErrorKind.APK_EMPTY) {
            return retryOrFail(kind)
        }
        container.notifications.cancelUpdateNotification()
        handleIncompatible(kind, manual)
        return Result.failure()
    }

    private fun handleIncompatible(kind: UpdateErrorKind, manual: Boolean) {
        val container = applicationContext.appContainer()
        val store = container.updateStore
        container.updateFiles.clearFinalArtifact()
        if (manual) {
            store.update { it.copy(status = UpdateStatus.ERROR, errorKind = kind, ready = null) }
        } else {
            store.update {
                it.copy(
                    status = UpdateStatus.IDLE,
                    errorKind = null,
                    ready = null,
                    availableVersion = null,
                    availableTag = null,
                    downloadedBytes = 0,
                    totalBytes = null,
                    etag = null,
                    lastModified = null,
                )
            }
        }
    }

    private fun retryOrFail(kind: UpdateErrorKind): Result {
        val container = applicationContext.appContainer()
        val store = container.updateStore
        container.notifications.cancelUpdateNotification()
        store.update {
            it.copy(status = UpdateStatus.ERROR, errorKind = kind, downloadedBytes = container.updateFiles.tempLength())
        }
        return if (UpdateErrorPolicy.shouldRetryWork(kind, runAttemptCount)) {
            Result.retry()
        } else {
            Result.failure()
        }
    }

    private fun finishFailure(kind: UpdateErrorKind): Result {
        val store = applicationContext.appContainer().updateStore
        store.update { it.copy(status = UpdateStatus.ERROR, errorKind = kind) }
        return Result.failure()
    }

    private fun reportNotification(percent: Int?) {
        val notifications = applicationContext.appContainer().notifications
        if (UpdateNotificationPolicy.canPostNotification(Build.VERSION.SDK_INT, notifications.canPostNotifications())) {
            notifications.updateUpdateNotification(percent)
        }
    }

    private fun createForegroundInfo(percent: Int?): ForegroundInfo {
        val notification = applicationContext.appContainer().notifications.buildUpdateNotification(percent)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NotificationHelper.UPDATE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NotificationHelper.UPDATE_NOTIFICATION_ID, notification)
        }
    }

    private fun percentOf(downloaded: Long, total: Long?): Int? {
        if (total == null || total <= 0L) {
            return null
        }
        return ((downloaded * UpdateConfig.PERCENT_MAX) / total).toInt().coerceIn(0, UpdateConfig.PERCENT_MAX)
    }
}
