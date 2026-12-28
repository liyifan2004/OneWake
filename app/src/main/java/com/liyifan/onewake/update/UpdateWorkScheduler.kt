// [INPUT]: 依赖 android.content.Context、WorkManager 2.9.1（OneTimeWorkRequestBuilder/PeriodicWorkRequestBuilder/Constraints/NetworkType/BackoffPolicy/Existing*Policy/workDataOf）、UpdateConfig 与 UpdateDownloadWorker/UpdatePeriodicWorker
// [OUTPUT]: 提供 UpdateWorkScheduler：周期检查 update_periodic_check（6h、首次延迟 15min、CONNECTED、UPDATE 策略、指数退避 10min）、下载 update_pending_download（唯一任务、立即 CONNECTED 或等待 Wi-Fi UNMETERED、指数退避 10min、传 tag/version/manual）与取消
// [POS]: update 包的 WorkManager 唯一任务调度器。UpdateManager 调用它入队/取消，Worker 执行实际网络与校验。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

object UpdateWorkScheduler {
    fun schedulePeriodic(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<UpdatePeriodicWorker>(
            UpdateConfig.PERIODIC_CHECK_HOURS,
            TimeUnit.HOURS,
        )
            .setInitialDelay(UpdateConfig.PERIODIC_INITIAL_DELAY_MINUTES, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, UpdateConfig.BACKOFF_MINUTES, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UpdateConfig.UNIQUE_PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun enqueueDownload(
        context: Context,
        tag: String,
        version: String,
        manual: Boolean,
        waitForWifi: Boolean,
    ) {
        val networkType = if (waitForWifi) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()
        val inputData = workDataOf(
            UpdateConfig.KEY_TAG to tag,
            UpdateConfig.KEY_VERSION to version,
            UpdateConfig.KEY_MANUAL to manual,
        )
        val request = OneTimeWorkRequestBuilder<UpdateDownloadWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, UpdateConfig.BACKOFF_MINUTES, TimeUnit.MINUTES)
            .setInputData(inputData)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            UpdateConfig.UNIQUE_DOWNLOAD_WORK,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    fun cancelDownload(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UpdateConfig.UNIQUE_DOWNLOAD_WORK)
    }
}
