// [INPUT]: 依赖 kotlinx.serialization.json、writeTextAtomically、java.io.File 与 model 包 OutputChannel
// [OUTPUT]: 提供 RingingSession、SnoozeState 与 WakeSessionStore：按 alarmId 持久化多条 R12 响铃会话（alarmId、T_start、首次外放时间戳与当前输出通道 activeChannel，兼容旧版单会话 ringing 字段）、R4 断连已提醒时间戳与贪睡顺延记录（alarmId、nextStartMillis、count），读改写互斥串行
// [POS]: storage 包的会话存储。响铃服务、断连复查、调度器、响铃页与首页共享；activeChannel 是首页「正在外放 / 只震动 / 只在耳机里响」状态色的唯一真源（null 或 NONE 表示未知）；activeRingingSessions 按开始时间升序返回全部并发响铃会话，activeRingingSession 返回最早一条供兼容调用。文件缺失或损坏退回空状态，写入失败抛 StorageException。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import com.liyifan.onewake.core.model.OutputChannel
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
    val activeChannel: OutputChannel? = null,
)

@Serializable
data class SnoozeState(
    val nextStartMillis: Long,
    val count: Int,
)

@Serializable
internal data class WakeSessionSnapshot(
    val ringing: RingingSession? = null,
    val ringingSessions: List<RingingSession> = emptyList(),
    val disconnectAlertedAt: Map<String, Long> = emptyMap(),
    val snoozes: Map<String, SnoozeState> = emptyMap(),
)

class WakeSessionStore(
    private val file: File,
    private val json: Json = defaultJson,
) {
    private val lock = Any()

    fun activeRingingSessions(): List<RingingSession> = synchronized(lock) { load().ringingSessions }

    fun activeRingingSession(): RingingSession? = synchronized(lock) { load().ringingSessions.firstOrNull() }

    fun ringingSession(alarmId: String): RingingSession? = synchronized(lock) {
        load().ringingSessions.firstOrNull { it.alarmId == alarmId }
    }

    fun startRingingSession(
        alarmId: String,
        startAtMillis: Long,
        activeChannel: OutputChannel? = null,
    ) {
        synchronized(lock) {
            val current = load()
            val replacement = RingingSession(alarmId, startAtMillis, activeChannel = activeChannel)
            val updated = if (current.ringingSessions.any { it.alarmId == alarmId }) {
                current.ringingSessions.map { if (it.alarmId == alarmId) replacement else it }
            } else {
                current.ringingSessions + replacement
            }
            save(current.copy(ringing = null, ringingSessions = updated))
        }
    }

    fun recordActiveChannel(alarmId: String, channel: OutputChannel) {
        synchronized(lock) {
            val current = load()
            val index = current.ringingSessions.indexOfFirst { it.alarmId == alarmId }
            if (index < 0) {
                return
            }
            val session = current.ringingSessions[index]
            if (session.activeChannel == channel) {
                return
            }
            val updated = current.ringingSessions.toMutableList().apply {
                this[index] = session.copy(activeChannel = channel)
            }
            save(current.copy(ringing = null, ringingSessions = updated))
        }
    }

    fun recordSpeakerStarted(alarmId: String, atMillis: Long) {
        synchronized(lock) {
            val current = load()
            val index = current.ringingSessions.indexOfFirst { it.alarmId == alarmId }
            if (index < 0) {
                return
            }
            val session = current.ringingSessions[index]
            if (session.speakerStartedAtMillis != null) {
                return
            }
            val updated = current.ringingSessions.toMutableList().apply {
                this[index] = session.copy(speakerStartedAtMillis = atMillis)
            }
            save(current.copy(ringing = null, ringingSessions = updated))
        }
    }

    fun clearRingingSession(alarmId: String? = null) {
        synchronized(lock) {
            val current = load()
            val updated = if (alarmId == null) {
                emptyList()
            } else {
                current.ringingSessions.filterNot { it.alarmId == alarmId }
            }
            if (updated.size == current.ringingSessions.size) {
                return
            }
            save(current.copy(ringing = null, ringingSessions = updated))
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
                normalize(json.decodeFromString(WakeSessionSnapshot.serializer(), text))
            }
        } catch (_: SerializationException) {
            WakeSessionSnapshot()
        } catch (_: IllegalArgumentException) {
            WakeSessionSnapshot()
        } catch (_: IOException) {
            WakeSessionSnapshot()
        }
    }

    private fun normalize(snapshot: WakeSessionSnapshot): WakeSessionSnapshot {
        val merged = LinkedHashMap<String, RingingSession>()
        snapshot.ringing?.let { legacy -> merged[legacy.alarmId] = legacy }
        snapshot.ringingSessions.forEach { session -> merged[session.alarmId] = session }
        val ordered = merged.values.sortedBy { it.startAtMillis }
        return snapshot.copy(ringing = null, ringingSessions = ordered)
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
