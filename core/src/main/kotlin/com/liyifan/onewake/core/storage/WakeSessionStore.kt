// [INPUT]: 依赖 kotlinx.serialization.json、writeTextAtomically 与 java.io.File
// [OUTPUT]: 提供 RingingSession、SnoozeState 与 WakeSessionStore：持久化 R12 响铃会话（alarmId、T_start 与首次外放时间戳）、R4 断连已提醒时间戳与贪睡顺延记录（alarmId、nextStartMillis、count），读改写互斥串行
// [POS]: storage 包的会话存储。响铃服务、断连复查、调度器与响铃页共享；文件缺失或损坏退回空状态，写入失败抛 StorageException。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

@Serializable
data class RingingSession(
    val alarmId: String,
    val startAtMillis: Long,
    val speakerStartedAtMillis: Long? = null,
)

@Serializable
data class SnoozeState(
    val nextStartMillis: Long,
    val count: Int,
)

@Serializable
internal data class WakeSessionSnapshot(
    val ringing: RingingSession? = null,
    val disconnectAlertedAt: Map<String, Long> = emptyMap(),
    val snoozes: Map<String, SnoozeState> = emptyMap(),
)

class WakeSessionStore(
    private val file: File,
    private val json: Json = defaultJson,
) {
    private val lock = Any()

    fun activeRingingSession(): RingingSession? = synchronized(lock) { load().ringing }

    fun startRingingSession(alarmId: String, startAtMillis: Long) {
        synchronized(lock) {
            save(load().copy(ringing = RingingSession(alarmId, startAtMillis)))
        }
    }

    fun recordSpeakerStarted(alarmId: String, atMillis: Long) {
        synchronized(lock) {
            val current = load()
            val ringing = current.ringing
            if (ringing == null || ringing.alarmId != alarmId || ringing.speakerStartedAtMillis != null) {
                return
            }
            save(current.copy(ringing = ringing.copy(speakerStartedAtMillis = atMillis)))
        }
    }

    fun clearRingingSession() {
        synchronized(lock) {
            val current = load()
            if (current.ringing != null) {
                save(current.copy(ringing = null))
            }
        }
    }

    fun lastDisconnectAlertAt(alarmId: String): Long? = synchronized(lock) { load().disconnectAlertedAt[alarmId] }

    fun recordDisconnectAlert(alarmId: String, atMillis: Long) {
        synchronized(lock) {
            val current = load()
            save(current.copy(disconnectAlertedAt = current.disconnectAlertedAt + (alarmId to atMillis)))
        }
    }

    fun snoozeState(alarmId: String): SnoozeState? = synchronized(lock) { load().snoozes[alarmId] }

    fun recordSnooze(alarmId: String, nextStartMillis: Long, count: Int) {
        synchronized(lock) {
            val current = load()
            save(current.copy(snoozes = current.snoozes + (alarmId to SnoozeState(nextStartMillis, count))))
        }
    }

    fun clearSnooze(alarmId: String) {
        synchronized(lock) {
            val current = load()
            if (current.snoozes.containsKey(alarmId)) {
                save(current.copy(snoozes = current.snoozes - alarmId))
            }
        }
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
        writeTextAtomically(
            target = file,
            content = json.encodeToString(WakeSessionSnapshot.serializer(), snapshot),
            failureMessage = "保存会话数据失败",
        )
    }

    companion object {
        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
}
