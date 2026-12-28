// [INPUT]: 依赖 android.content.Context/Intent/ActivityNotFoundException、Settings、FileProvider、ClipData、UpdateConfig/Models/FilePolicy/ErrorPolicy/Store/Files/Verifier 与 java.io.File
// [OUTPUT]: 提供 UpdateInstaller：未知来源权限检查与设置跳转、pending_install 返回续装、安装前 canonical 路径断言与就绪标记/六条复核、FileProvider URI + ACTION_VIEW + flags/clipData、AtomicBoolean 防重入
// [POS]: update 包的安装入口。Activity 的 onResume 调 resumePendingInstallIfNeeded；就绪弹层与横幅调 startInstall；文件不在 updates 目录或复核失败时绝不启动系统安装器。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

sealed interface InstallOutcome {
    data object Launched : InstallOutcome
    data object PermissionRequested : InstallOutcome
    data object Blocked : InstallOutcome
    data class Failed(val kind: UpdateErrorKind) : InstallOutcome
}

class UpdateInstaller(
    private val context: Context,
    private val store: UpdateStore,
    private val files: UpdateFiles,
    private val verifier: UpdateVerifier,
) {
    private val launching = AtomicBoolean(false)

    fun canRequestPackageInstalls(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun resumePendingInstallIfNeeded() {
        val snapshot = store.current()
        if (!snapshot.pendingInstall) {
            return
        }
        if (snapshot.status != UpdateStatus.READY || snapshot.ready == null) {
            store.update { it.copy(pendingInstall = false) }
            return
        }
        if (canRequestPackageInstalls()) {
            startInstall()
        }
    }

    fun startInstall(): InstallOutcome {
        if (!launching.compareAndSet(false, true)) {
            return InstallOutcome.Blocked
        }
        return try {
            installGuarded()
        } finally {
            launching.set(false)
        }
    }

    private fun installGuarded(): InstallOutcome {
        val snapshot = store.current()
        val ready = snapshot.ready
        if (snapshot.status != UpdateStatus.READY || ready == null) {
            return InstallOutcome.Blocked
        }
        if (!canRequestPackageInstalls()) {
            return requestUnknownSourcesPermission()
        }
        val apkFile = File(files.updatesDir, ready.fileName)
        return when (val check = checkApkBeforeInstall(apkFile, ready)) {
            is ApkCheck.Failed -> InstallOutcome.Failed(check.kind)
            is ApkCheck.Ready -> launchViewer(check.file)
        }
    }

    private fun requestUnknownSourcesPermission(): InstallOutcome {
        store.update { it.copy(pendingInstall = true) }
        if (openUnknownSourcesSettings()) {
            return InstallOutcome.PermissionRequested
        }
        store.update { it.copy(pendingInstall = false) }
        return failInstall(UpdateErrorKind.INSTALL_FAILED)
    }

    private fun checkApkBeforeInstall(apkFile: File, ready: UpdateReadyMarker): ApkCheck {
        val canonicalOk = apkFile.name == UpdateConfig.APK_FILE_NAME &&
            UpdateFilePolicy.isInsideDirectory(apkFile, files.updatesDir)
        if (!canonicalOk) {
            return failApkCheck(UpdateErrorKind.INSTALL_FAILED, deleteFile = false, clearReady = false)
        }
        if (!UpdateFilePolicy.markerMatches(ready, apkFile)) {
            apkFile.delete()
            return failApkCheck(UpdateErrorKind.INSTALL_FAILED, deleteFile = true, clearReady = true)
        }
        val verification = verifier.verify(apkFile, ready.tag)
        if (verification is VerificationResult.Invalid) {
            val kind = UpdateErrorPolicy.verificationFailureKind(verification.failure)
            apkFile.delete()
            return failApkCheck(kind, deleteFile = true, clearReady = true)
        }
        return ApkCheck.Ready(apkFile)
    }

    private fun failApkCheck(kind: UpdateErrorKind, deleteFile: Boolean, clearReady: Boolean): ApkCheck.Failed {
        if (deleteFile) {
            files.clearFinalArtifact()
        }
        store.update {
            it.copy(
                status = UpdateStatus.ERROR,
                errorKind = kind,
                ready = if (clearReady) null else it.ready,
            )
        }
        return ApkCheck.Failed(kind)
    }

    private sealed interface ApkCheck {
        data class Ready(val file: File) : ApkCheck
        data class Failed(val kind: UpdateErrorKind) : ApkCheck
    }

    private fun launchViewer(apkFile: File): InstallOutcome = try {
        val uri = FileProvider.getUriForFile(context, fileProviderAuthority(), apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            clipData = ClipData.newRawUri(fileNameLabel(), uri)
        }
        store.update { it.copy(pendingInstall = false) }
        context.startActivity(intent)
        InstallOutcome.Launched
    } catch (_: IllegalArgumentException) {
        failInstall(UpdateErrorKind.INSTALL_FAILED)
    } catch (_: ActivityNotFoundException) {
        failInstall(UpdateErrorKind.INSTALL_FAILED)
    }

    private fun openUnknownSourcesSettings(): Boolean {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }

    private fun failInstall(kind: UpdateErrorKind): InstallOutcome {
        store.update { it.copy(status = UpdateStatus.ERROR, errorKind = kind) }
        return InstallOutcome.Failed(kind)
    }

    private fun packageUri(): Uri = Uri.parse("package:${context.packageName}")

    private fun fileProviderAuthority(): String = "${context.packageName}.fileprovider"

    private fun fileNameLabel(): String = UpdateConfig.APK_FILE_NAME

    private companion object {
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    }
}
