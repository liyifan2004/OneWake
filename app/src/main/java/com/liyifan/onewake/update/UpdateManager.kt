// [INPUT]: 依赖 android.content.Context/ConnectivityManager/NetworkCapabilities、AppContainer 字段、UpdateStore/Files/Verifier/Downloader/Installer/WorkScheduler/ReleaseChecker/Policies/Models 与 kotlinx.coroutines
// [OUTPUT]: 提供 CheckRunOutcome、UpdateNetworkMonitor、UpdateAppInfo 与 UpdateManager：前台 60s 节流检查、手动检查清除 skippedVersion、自动下载/等待 Wi-Fi、确认移动网络、取消下载（保留临时文件、记录 cancelledDownloadVersion）、重试、稍后 24h、忽略此版本、启动/续装安装、取消下载通知
// [POS]: update 包的核心协调器。AppContainer 持有单例；MainActivity 调 onAppForeground/checkManually/动作；Worker 调 checkNow；所有状态写入 UpdateStore。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.liyifan.onewake.platform.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

sealed interface CheckRunOutcome {
    data object Finished : CheckRunOutcome
    data class Retryable(val kind: UpdateErrorKind) : CheckRunOutcome
}

class UpdateNetworkMonitor(private val context: Context) {
    fun isMetered(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val network = manager.activeNetwork ?: return true
        val capabilities = manager.getNetworkCapabilities(network) ?: return true
        return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

object UpdateAppInfo {
    const val FALLBACK_VERSION = "0.0.0"

    fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: FALLBACK_VERSION
    } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
        FALLBACK_VERSION
    }
}

class UpdateManager(
    private val context: Context,
    val store: UpdateStore,
    val files: UpdateFiles,
    val verifier: UpdateVerifier,
    val downloader: UpdateDownloader,
    private val notifications: NotificationHelper,
) {
    private val checker = ReleaseChecker(VersionContract.userAgent(UpdateAppInfo.versionName(context)))
    private val networkMonitor = UpdateNetworkMonitor(context)
    private val installer = UpdateInstaller(context, store, files, verifier)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val checkMutex = Mutex()
    private val foregroundLaunched = AtomicBoolean(false)
    private val foregroundNetworkChecksEnabled = !Build.FINGERPRINT.startsWith(ROBOLECTRIC_FINGERPRINT)
    private val checkingState = MutableStateFlow(false)

    val checking: StateFlow<Boolean> = checkingState.asStateFlow()

    fun onAppForeground() {
        installer.resumePendingInstallIfNeeded()
        clearStaleReadyIfInstalled()
        val snapshot = store.current()
        if (snapshot.status == UpdateStatus.DOWNLOADING ||
            snapshot.status == UpdateStatus.WAITING_WIFI ||
            snapshot.status == UpdateStatus.READY
        ) {
            return
        }
        val now = System.currentTimeMillis()
        if (!foregroundNetworkChecksEnabled ||
            !ForegroundCheckThrottle.shouldCheck(snapshot.lastCheckAtMillis, now)
        ) {
            return
        }
        if (!foregroundLaunched.compareAndSet(false, true)) {
            return
        }
        scope.launch {
            try {
                checkNow(UpdateTrigger.AUTO)
            } finally {
                foregroundLaunched.set(false)
            }
        }
    }

    fun checkManually() {
        scope.launch { checkNow(UpdateTrigger.MANUAL) }
    }

    suspend fun checkNow(trigger: UpdateTrigger): CheckRunOutcome = checkMutex.withLock {
        checkingState.value = true
        try {
            performCheck(trigger)
        } finally {
            checkingState.value = false
        }
    }

    private suspend fun performCheck(trigger: UpdateTrigger): CheckRunOutcome {
        val now = System.currentTimeMillis()
        if (trigger == UpdateTrigger.MANUAL) {
            store.update { it.copy(skippedVersion = null) }
        }
        store.update { it.copy(lastCheckAtMillis = now) }
        val snapshot = store.current()
        if (snapshot.status == UpdateStatus.DOWNLOADING || snapshot.status == UpdateStatus.WAITING_WIFI) {
            return CheckRunOutcome.Finished
        }
        val outcome = withContext(Dispatchers.IO) { checker.fetchLatest() }
        return when (outcome) {
            is CheckOutcome.Failure -> handleCheckFailure(outcome.kind, trigger)
            CheckOutcome.NoRelease -> {
                handleNoNewer()
                CheckRunOutcome.Finished
            }
            is CheckOutcome.Found -> handleFound(outcome, trigger)
        }
    }

    fun retryCurrent() {
        val snapshot = store.current()
        if (snapshot.availableTag == null) {
            checkManually()
            return
        }
        enqueueDownload(waitForWifi = networkMonitor.isMetered(), manual = true)
    }

    fun confirmMeteredDownload() {
        val snapshot = store.current()
        enqueueDownload(waitForWifi = false, manual = snapshot.downloadTriggerManual)
    }

    fun cancelDownload() {
        UpdateWorkScheduler.cancelDownload(context)
        notifications.cancelUpdateNotification()
        store.update { snapshot ->
            val version = snapshot.availableVersion
            snapshot.copy(
                status = if (version != null) UpdateStatus.AVAILABLE else UpdateStatus.IDLE,
                errorKind = null,
                downloadedBytes = 0,
                totalBytes = null,
                cancelledDownloadVersion = version ?: snapshot.cancelledDownloadVersion,
            )
        }
    }

    fun snooze(nowMillis: Long = System.currentTimeMillis()) {
        val version = store.current().currentVersion() ?: return
        store.update {
            it.copy(
                snoozedVersion = version,
                snoozeUntilMillis = UpdatePromptPolicy.snoozeUntilMillis(nowMillis),
            )
        }
    }

    fun ignoreVersion() {
        val version = store.current().currentVersion() ?: return
        store.update { it.copy(skippedVersion = version) }
    }

    fun startInstall(): InstallOutcome = installer.startInstall()

    fun canRequestPackageInstalls(): Boolean = installer.canRequestPackageInstalls()

    private fun handleCheckFailure(kind: UpdateErrorKind, trigger: UpdateTrigger): CheckRunOutcome {
        val snapshot = store.current()
        if (snapshot.status != UpdateStatus.READY) {
            store.update {
                it.copy(
                    status = UpdateStatus.ERROR,
                    errorKind = kind,
                    downloadTriggerManual = trigger == UpdateTrigger.MANUAL,
                )
            }
        }
        return if (UpdateErrorPolicy.isRetryable(kind)) {
            CheckRunOutcome.Retryable(kind)
        } else {
            CheckRunOutcome.Finished
        }
    }

    private fun handleNoNewer() {
        val snapshot = store.current()
        if (snapshot.status == UpdateStatus.READY) {
            return
        }
        files.clearVersionArtifacts()
        store.update {
            it.copy(
                status = UpdateStatus.IDLE,
                availableVersion = null,
                availableTag = null,
                downloadedBytes = 0,
                totalBytes = null,
                errorKind = null,
                etag = null,
                lastModified = null,
            )
        }
    }

    private fun handleFound(found: CheckOutcome.Found, trigger: UpdateTrigger): CheckRunOutcome {
        val installedVersion = UpdateAppInfo.versionName(context)
        if (!VersionContract.isNewerVersion(installedVersion, found.tag)) {
            handleNoNewer()
            return CheckRunOutcome.Finished
        }
        val snapshot = store.current()
        if (trigger == UpdateTrigger.AUTO &&
            !UpdatePromptPolicy.autoCheckRespectsSkipped(found.versionName, snapshot.skippedVersion)
        ) {
            return CheckRunOutcome.Finished
        }
        if (snapshot.status == UpdateStatus.READY && snapshot.ready?.tag == found.tag) {
            return CheckRunOutcome.Finished
        }
        prepareAvailableVersion(snapshot, found)
        if (UpdatePromptPolicy.shouldAutoDownload(trigger, found.versionName, store.current())) {
            enqueueDownload(waitForWifi = networkMonitor.isMetered(), manual = trigger == UpdateTrigger.MANUAL)
        }
        return CheckRunOutcome.Finished
    }

    private fun prepareAvailableVersion(snapshot: UpdateSnapshot, found: CheckOutcome.Found) {
        val versionChanged = snapshot.availableVersion != found.versionName ||
            (snapshot.ready != null && snapshot.ready.versionName != found.versionName)
        if (versionChanged) {
            files.clearVersionArtifacts()
            store.update {
                it.copy(
                    availableVersion = found.versionName,
                    availableTag = found.tag,
                    ready = null,
                    downloadedBytes = 0,
                    totalBytes = null,
                    etag = null,
                    lastModified = null,
                    errorKind = null,
                    status = UpdateStatus.AVAILABLE,
                )
            }
        } else {
            store.update {
                it.copy(
                    availableVersion = found.versionName,
                    availableTag = found.tag,
                    errorKind = null,
                    status = UpdateStatus.AVAILABLE,
                )
            }
        }
    }

    private fun enqueueDownload(waitForWifi: Boolean, manual: Boolean) {
        val snapshot = store.current()
        val tag = snapshot.availableTag ?: return
        val version = snapshot.availableVersion ?: return
        val status = if (waitForWifi) UpdateStatus.WAITING_WIFI else UpdateStatus.DOWNLOADING
        store.update {
            it.copy(
                status = status,
                downloadedBytes = files.tempLength(),
                totalBytes = null,
                errorKind = null,
                downloadTriggerManual = manual,
            )
        }
        UpdateWorkScheduler.enqueueDownload(
            context = context,
            tag = tag,
            version = version,
            manual = manual,
            waitForWifi = waitForWifi,
        )
    }

    private fun clearStaleReadyIfInstalled() {
        val snapshot = store.current()
        val ready = snapshot.ready ?: return
        val installedVersion = UpdateAppInfo.versionName(context)
        if (VersionContract.isNewerVersion(installedVersion, ready.tag)) {
            return
        }
        files.clearFinalArtifact()
        store.update {
            it.copy(
                status = UpdateStatus.IDLE,
                availableVersion = null,
                availableTag = null,
                ready = null,
                downloadedBytes = 0,
                totalBytes = null,
                errorKind = null,
                etag = null,
                lastModified = null,
            )
        }
    }

    private fun UpdateSnapshot.currentVersion(): String? = availableVersion ?: ready?.versionName

    private companion object {
        const val ROBOLECTRIC_FINGERPRINT = "robolectric"
    }
}
