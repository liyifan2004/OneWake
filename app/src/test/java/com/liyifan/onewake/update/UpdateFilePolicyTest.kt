// [INPUT]: 依赖 UpdateFilePolicy、UpdateConfig、UpdateReadyMarker、TemporaryFolder 与 java.io.File
// [OUTPUT]: 提供 canonical 目录边界断言与就绪标记（state=VERIFIED + 文件长度 + 修改时间）匹配单测
// [POS]: update 包文件与就绪标记纯策略测试。覆盖 ../ 逃逸、目录自身、长度与修改时间变化。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UpdateFilePolicyTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun canonical_check_accepts_files_inside_updates_directory_only() {
        val updatesDir = File(temporaryFolder.root, UpdateConfig.UPDATES_DIR_NAME).apply { mkdirs() }
        val apk = File(updatesDir, UpdateConfig.APK_FILE_NAME).apply { writeText("apk") }
        val nested = File(updatesDir, "nested/file").apply {
            parentFile?.mkdirs()
            writeText("x")
        }
        val outside = File(temporaryFolder.root, "outside.apk").apply { writeText("x") }
        val escape = File(updatesDir, "../outside.apk")

        assertTrue(UpdateFilePolicy.isInsideDirectory(apk, updatesDir))
        assertTrue(UpdateFilePolicy.isInsideDirectory(nested, updatesDir))
        assertFalse(UpdateFilePolicy.isInsideDirectory(outside, updatesDir))
        assertFalse(UpdateFilePolicy.isInsideDirectory(escape, updatesDir))
        assertFalse(UpdateFilePolicy.isInsideDirectory(updatesDir, updatesDir))
    }

    @Test
    fun ready_marker_requires_verified_state_length_and_modified_time() {
        val apk = File(temporaryFolder.root, UpdateConfig.APK_FILE_NAME).apply { writeText("apk-bytes") }
        val marker = UpdateFilePolicy.createReadyMarker("0.3.0", "v0.3.0", apk)

        assertTrue(marker.state == UpdateConfig.READY_STATE_VERIFIED)
        assertTrue(UpdateFilePolicy.markerMatches(marker, apk))
        assertFalse(UpdateFilePolicy.markerMatches(null, apk))
        assertFalse(UpdateFilePolicy.markerMatches(marker.copy(state = "NONE"), apk))
        assertFalse(UpdateFilePolicy.markerMatches(marker.copy(fileLength = marker.fileLength + 1), apk))
        assertFalse(UpdateFilePolicy.markerMatches(marker.copy(lastModified = marker.lastModified + 1), apk))
        apk.appendText("-more")
        assertFalse("文件长度变化后标记失效", UpdateFilePolicy.markerMatches(marker, apk))
    }
}
