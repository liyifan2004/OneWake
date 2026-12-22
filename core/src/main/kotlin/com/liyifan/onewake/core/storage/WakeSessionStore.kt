// [INPUT]: 依赖 kotlinx.serialization.json 与 java.io.File / java.nio.file.Files
// [OUTPUT]: 提供 RingingSession 与 WakeSessionStore：持久化 R12 响铃会话（alarmId、T_start）与 R4 断连已提醒时间戳
// [POS]: storage 包的会话存储。响铃服务、断连复查与调度器共享；文件缺失或损坏退回空状态，写入失败抛 StorageException。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class RingingSession(
    val alarmId: String,
    val startAtMillis: Long,
)

@Serializable
internal data class WakeSessionSnapshot(
    val ringing: RingingSession? = null,
    val disconnectAlertedAt: Map<String, Long> = emptyMap(),
)

class WakeSessionStore(
    private val file: File,
    private val json: Json = defaultJson,
) {
    fun activeRingingSession(): RingingSession? = load().ringing

    fun startRingingSession(alarmId: String, startAtMillis: Long) {
        save(load().copy(ringing = RingingSession(alarmId, startAtMillis)))
    }

    fun clearRingingSession() {
        val current = load()
        if (current.ringing != null) {
            save(current.copy(ringing = null))
        }
    }

    fun lastDisconnectAlertAt(alarmId: String): Long? = load().disconnectAlertedAt[alarmId]

    fun recordDisconnectAlert(alarmId: String, atMillis: Long) {
        val current = load()
        save(current.copy(disconnectAlertedAt = current.disconnectAlertedAt + (alarmId to atMillis)))
    }

    private fun load(): WakeSessionSnapshot {
        if (!file.exists()) {
            return WakeSessionSnapshot()
        }
        return try {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) {
                WakeSessionSnapshot()
            } else {
                json.decodeFromString(WakeSessionSnapshot.serializer(), text)
            }
        } catch (_: SerializationException) {
            WakeSessionSnapshot()
        } catch (_: IllegalArgumentException) {
            WakeSessionSnapshot()
        } catch (_: IOException) {
            WakeSessionSnapshot()
        }
    }

    private fun save(snapshot: WakeSessionSnapshot) {
        val parent = file.absoluteFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw StorageException("无法创建会话数据目录：${parent.path}")
        }
        val temp = File(parent, "${file.name}.tmp")
        try {
            temp.writeText(json.encodeToString(WakeSessionSnapshot.serializer(), snapshot), Charsets.UTF_8)
            moveAtomically(temp, file)
        } catch (error: IOException) {
            temp.delete()
            throw StorageException("保存会话数据失败：${file.path}", error)
        }
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
}
