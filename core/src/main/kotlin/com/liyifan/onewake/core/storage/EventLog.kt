// [INPUT]: 依赖 Clock、SystemClock、kotlinx.serialization.json、writeTextAtomically 与 java.io.File
// [OUTPUT]: 提供 RecordedEvent 与 EventLog（JSON Lines 文件记录，超过 200 行保留最新 200 条，支持 clear 清空）；写入、清空与读取在互斥锁内串行执行
// [POS]: storage 包的事件记录器。写入走唯一临时文件加原子 rename；readAll 跳过无法解析的坏行。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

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
    private val lock = Any()

    init {
        require(maxLines > 0) { "事件记录上限必须大于 0：$maxLines" }
    }

    fun record(type: String, alarmId: String? = null, detail: String = "") {
        append(RecordedEvent(clock.nowMillis(), type, alarmId, detail))
    }

    fun append(event: RecordedEvent) {
        synchronized(lock) {
            val existing = readLinesLocked()
            val updated = (existing + json.encodeToString(RecordedEvent.serializer(), event))
                .takeLast(maxLines)
            writeAtomically(updated)
        }
    }

    fun clear() {
        synchronized(lock) {
            writeAtomically(emptyList())
        }
    }

    fun readAll(): List<RecordedEvent> = synchronized(lock) {
        readLinesLocked().mapNotNull { line ->
            try {
                json.decodeFromString(RecordedEvent.serializer(), line)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private fun readLinesLocked(): List<String> {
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
        val content = if (lines.isEmpty()) "" else lines.joinToString(separator = "\n", postfix = "\n")
        writeTextAtomically(
            target = file,
            content = content,
            failureMessage = "写入事件记录失败",
        )
    }

    companion object {
        const val DEFAULT_MAX_LINES = 200

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
