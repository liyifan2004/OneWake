// [INPUT]: 依赖 kotlinx.serialization.json、writeTextAtomically、java.io.File 与 kotlinx.coroutines 无（纯 JVM）
// [OUTPUT]: 提供 LightWakeSession（alarmId、lightStartMillis、lightTotalMillis）与 LightWakeSessionStore：独立文件持久化光唤醒后台会话，读写互斥串行
// [POS]: storage 包的光唤醒会话存储。与响铃会话分开落盘，供 LightWakeController 记录后台光唤醒并在离开页面、进程重建后继续；文件缺失或损坏退回无会话，写入失败抛 StorageException。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

@Serializable
data class LightWakeSession(
    val alarmId: String,
    val lightStartMillis: Long,
    val lightTotalMillis: Long,
)

@Serializable
private data class LightWakeSessionSnapshot(
    val session: LightWakeSession? = null,
)

class LightWakeSessionStore(
    private val file: File,
    private val json: Json = defaultJson,
) {
    private val lock = Any()

    fun activeSession(): LightWakeSession? = synchronized(lock) { load().session }

    fun start(alarmId: String, lightStartMillis: Long, lightTotalMillis: Long) {
        synchronized(lock) {
            save(
                LightWakeSessionSnapshot(
                    session = LightWakeSession(
                        alarmId = alarmId,
                        lightStartMillis = lightStartMillis,
                        lightTotalMillis = lightTotalMillis,
                    ),
                ),
            )
        }
    }

    fun clear(alarmId: String? = null) {
        synchronized(lock) {
            val current = load()
            val session = current.session ?: return
            if (alarmId != null && session.alarmId != alarmId) {
                return
            }
            save(LightWakeSessionSnapshot())
        }
    }

    private fun load(): LightWakeSessionSnapshot {
        if (!file.exists()) {
            return LightWakeSessionSnapshot()
        }
        return try {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) {
                LightWakeSessionSnapshot()
            } else {
                json.decodeFromString(LightWakeSessionSnapshot.serializer(), text)
            }
        } catch (_: SerializationException) {
            LightWakeSessionSnapshot()
        } catch (_: IllegalArgumentException) {
            LightWakeSessionSnapshot()
        } catch (_: IOException) {
            LightWakeSessionSnapshot()
        }
    }

    private fun save(snapshot: LightWakeSessionSnapshot) {
        writeTextAtomically(
            target = file,
            content = json.encodeToString(LightWakeSessionSnapshot.serializer(), snapshot),
            failureMessage = "保存光唤醒会话数据失败",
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
