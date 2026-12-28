// [INPUT]: 依赖 android.content.Context/PackageManager/PackageInfo/Signature、android.os.Build、UpdateModels 与 VersionContract
// [OUTPUT]: 提供 UpdateVerifier.verify(apkFile, expectedTag)：六条全查（非空、可解析、包名一致、versionCode 严格大于当前、versionName 等于 tag 版本、签名证书 SHA-256 集合完全一致）
// [POS]: update 包的 APK 校验器。下载完成与安装前两级都调用同一实现；结果只含 VerificationResult，由调用方决定删除与提示。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

class UpdateVerifier(private val context: Context) {
    fun verify(apkFile: File, expectedTag: String): VerificationResult {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return VerificationResult.Invalid(VerificationFailure.EMPTY)
        }
        val flags = signatureFlags()
        val archiveInfo = context.packageManager.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return VerificationResult.Invalid(VerificationFailure.UNPARSEABLE)
        val installedInfo = loadInstalledPackage(flags)
            ?: return VerificationResult.Invalid(VerificationFailure.SIGNATURE_MISMATCH)
        return evaluate(archiveInfo, installedInfo, expectedTag)
    }

    private fun evaluate(archiveInfo: PackageInfo, installedInfo: PackageInfo, expectedTag: String): VerificationResult {
        val expectedVersionName = VersionContract.tagVersion(expectedTag)
        return when {
            archiveInfo.packageName != context.packageName ->
                VerificationResult.Invalid(VerificationFailure.PACKAGE_MISMATCH)
            versionCode(archiveInfo) <= versionCode(installedInfo) ->
                VerificationResult.Invalid(VerificationFailure.VERSION_CODE_NOT_NEWER)
            !VersionContract.versionNamesMatch(archiveInfo.versionName.orEmpty(), expectedVersionName) ->
                VerificationResult.Invalid(VerificationFailure.VERSION_NAME_MISMATCH)
            else -> verifySignatures(archiveInfo, installedInfo)
        }
    }

    private fun loadInstalledPackage(flags: Int): PackageInfo? = try {
        context.packageManager.getPackageInfo(context.packageName, flags)
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    private fun verifySignatures(archiveInfo: PackageInfo, installedInfo: PackageInfo): VerificationResult {
        val archiveDigests = certificateDigests(archiveInfo)
        val installedDigests = certificateDigests(installedInfo)
        if (archiveDigests.isEmpty() || installedDigests.isEmpty() || archiveDigests != installedDigests) {
            return VerificationResult.Invalid(VerificationFailure.SIGNATURE_MISMATCH)
        }
        return VerificationResult.Valid
    }

    private fun signatureFlags(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES
    }

    private fun versionCode(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        info.versionCode.toLong()
    }

    private fun certificateDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            signingSignatures(info)
        } else {
            legacySignatures(info)
        }
        return signatures.map { signature -> sha256Hex(signature.toByteArray()) }.toSet()
    }

    private fun signingSignatures(info: PackageInfo): List<Signature> {
        val signingInfo = info.signingInfo ?: return emptyList()
        val signers = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        return signers?.toList().orEmpty()
    }

    @Suppress("DEPRECATION")
    private fun legacySignatures(info: PackageInfo): List<Signature> = info.signatures?.toList().orEmpty()

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance(SHA_256).digest(bytes)
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    private companion object {
        const val SHA_256 = "SHA-256"
    }
}
