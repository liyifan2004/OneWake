// [INPUT]: 依赖 Clock、SystemClock、kotlinx.serialization.json、java.io.File 与 java.nio.file.Files
// [OUTPUT]: 提供 RecordedEvent 与 EventLog（JSON Lines 文件记录，超过 200 行保留最新 200 条）
// [POS]: storage 包的事件记录器。写入与轮转均走临时文件加原子 rename；readAll 跳过无法解析的坏行。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class RecordedEvent(
    val timestampMillis: Long,
    val type: String,
    val alarmId: String? = null,
    val detail: String = "",
)

class EventLog(
    private val file: File,
    private val clock: Clock = SystemClock,
    private val maxLines: Int = DEFAULT_MAX_LINES,
) {
    init {
        require(maxLines > 0) { "事件记录上限必须大于 0：$maxLines" }
    }

    fun record(type: String, alarmId: String? = null, detail: String = "") {
        append(RecordedEvent(clock.nowMillis(), type, alarmId, detail))
    }

    fun append(event: RecordedEvent) {
        val existing = readLines()
        val updated = (existing + json.encodeToString(RecordedEvent.serializer(), event))
            .takeLast(maxLines)
        writeAtomically(updated)
    }

    fun readAll(): List<RecordedEvent> = readLines().mapNotNull { line ->
        try {
            json.decodeFromString(RecordedEvent.serializer(), line)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun readLines(): List<String> {
        if (!file.exists()) {
            return emptyList()
        }
        return try {
            file.readLines(Charsets.UTF_8).filter { it.isNotBlank() }
        } catch (error: IOException) {
            throw StorageException("读取事件记录失败：${file.path}", error)
        }
    }

    private fun writeAtomically(lines: List<String>) {
        val parent = file.absoluteFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw StorageException("无法创建事件记录目录：${parent.path}")
        }
        val temp = File(parent, "${file.name}.tmp")
        try {
            temp.writeText(lines.joinToString(separator = "\n", postfix = "\n"), Charsets.UTF_8)
            try {
                Files.move(
                    temp.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (error: IOException) {
            temp.delete()
            throw StorageException("写入事件记录失败：${file.path}", error)
        }
    }

    companion object {
        const val DEFAULT_MAX_LINES = 200

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
