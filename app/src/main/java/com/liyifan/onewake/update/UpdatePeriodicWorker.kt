// [INPUT]: 依赖 WorkManager CoroutineWorker、android.content.Context、com.liyifan.onewake.appContainer()、UpdateManager/UpdateTrigger/UpdateErrorPolicy 与 UpdateConfig
// [OUTPUT]: 提供 UpdatePeriodicWorker：周期检查任务自动调用 UpdateManager.checkNow(AUTO)，可重试错误且 runAttemptCount < 3 时返回 Result.retry()
// [POS]: update 包的 WorkManager 周期检查 Worker。由 UpdateWorkScheduler 以 update_periodic_check 唯一任务入队。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.liyifan.onewake.appContainer

class UpdatePeriodicWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val manager = applicationContext.appContainer().updateManager
        return when (val outcome = manager.checkNow(UpdateTrigger.AUTO)) {
            is CheckRunOutcome.Retryable -> if (UpdateErrorPolicy.shouldRetryWork(outcome.kind, runAttemptCount)) {
                Result.retry()
            } else {
                Result.success()
            }
            CheckRunOutcome.Finished -> Result.success()
        }
    }
}
