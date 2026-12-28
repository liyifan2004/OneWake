// [INPUT]: 依赖 UpdateConfig、UpdateModels 与 java.io.File
// [OUTPUT]: 提供 isInsideDirectory（canonical 路径断言）、markerMatches（state=VERIFIED 且长度与修改时间一致）与 createReadyMarker 纯函数
// [POS]: update 包的文件与就绪标记纯策略。UpdateInstaller 用它拒绝 updates 目录外的文件；UpdateDownloadWorker 用它生成就绪标记。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import java.io.File
import java.io.IOException

object UpdateFilePolicy {
    fun isInsideDirectory(file: File, directory: File): Boolean = try {
        val dirPath = directory.canonicalFile.toPath()
        val filePath = file.canonicalFile.toPath()
        filePath != dirPath && filePath.startsWith(dirPath)
    } catch (_: IOException) {
        false
    }

    fun markerMatches(marker: UpdateReadyMarker?, file: File): Boolean = marker != null &&
        marker.state == UpdateConfig.READY_STATE_VERIFIED &&
        file.isFile &&
        file.length() == marker.fileLength &&
        file.lastModified() == marker.lastModified

    fun createReadyMarker(versionName: String, tag: String, file: File): UpdateReadyMarker = UpdateReadyMarker(
        state = UpdateConfig.READY_STATE_VERIFIED,
        versionName = versionName,
        tag = tag,
        fileName = file.name,
        fileLength = file.length(),
        lastModified = file.lastModified(),
    )
}
