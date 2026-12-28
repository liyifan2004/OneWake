// [INPUT]: 依赖 UpdateConfig 与 java.io.File
// [OUTPUT]: 提供 UpdateFiles：updates 目录、临时文件 app-release.apk.part、最终文件 app-release.apk 的路径与创建、版本切换清理、临时文件转正
// [POS]: update 包的文件位置唯一来源。FileProvider 只暴露 updates 目录；下载失败/取消保留临时文件，校验失败由 Worker 删除。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import java.io.File

class UpdateFiles(filesDir: File) {
    val updatesDir: File = File(filesDir, UpdateConfig.UPDATES_DIR_NAME)
    val tempApk: File = File(updatesDir, UpdateConfig.TEMP_FILE_NAME)
    val finalApk: File = File(updatesDir, UpdateConfig.APK_FILE_NAME)

    fun ensureDirectory(): Boolean = updatesDir.exists() || updatesDir.mkdirs()

    fun tempLength(): Long = if (tempApk.exists()) tempApk.length() else 0L

    fun clearVersionArtifacts() {
        tempApk.delete()
        finalApk.delete()
    }

    fun clearFinalArtifact() {
        finalApk.delete()
    }

    fun publishFinal(): Boolean {
        if (!ensureDirectory()) {
            return false
        }
        if (finalApk.exists()) {
            finalApk.delete()
        }
        if (tempApk.renameTo(finalApk)) {
            return true
        }
        return try {
            tempApk.copyTo(finalApk, overwrite = true)
            tempApk.delete()
            true
        } catch (_: java.io.IOException) {
            false
        }
    }
}
