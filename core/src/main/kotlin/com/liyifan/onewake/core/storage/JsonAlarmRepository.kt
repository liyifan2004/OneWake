// [INPUT]: 依赖 model 包的 Alarm、AlarmRepository 接口、StorageException 与 kotlinx.serialization.json
// [OUTPUT]: 提供 JsonAlarmRepository，将闹钟列表以 JSON 文件持久化（临时文件 + 原子 rename）
// [POS]: storage 包的仓库实现。文件不存在或为空时返回空列表；文件损坏或读写失败抛出 StorageException。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import com.liyifan.onewake.core.model.Alarm
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class JsonAlarmRepository(
    private val file: File,
    private val json: Json = defaultJson,
) : AlarmRepository {
    override fun loadAll(): List<Alarm> {
        if (!file.exists()) {
            return emptyList()
        }
        return try {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(alarmListSerializer, text)
            }
        } catch (error: SerializationException) {
            throw StorageException("闹钟数据文件已损坏：${file.path}", error)
        } catch (error: IllegalArgumentException) {
            throw StorageException("闹钟数据文件包含非法字段：${file.path}", error)
        } catch (error: IOException) {
            throw StorageException("读取闹钟数据失败：${file.path}", error)
        }
    }

    override fun saveAll(alarms: List<Alarm>) {
        val parent = file.absoluteFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw StorageException("无法创建闹钟数据目录：${parent.path}")
        }
        val temp = File(parent, "${file.name}.tmp")
        try {
            temp.writeText(json.encodeToString(alarmListSerializer, alarms), Charsets.UTF_8)
            moveAtomically(temp, file)
        } catch (error: IOException) {
            temp.delete()
            throw StorageException("保存闹钟数据失败：${file.path}", error)
        }
    }

    override fun upsert(alarm: Alarm) {
        val alarms = loadAll().toMutableList()
        val index = alarms.indexOfFirst { it.id == alarm.id }
        if (index >= 0) {
            alarms[index] = alarm
        } else {
            alarms.add(alarm)
        }
        saveAll(alarms)
    }

    override fun delete(id: String) {
        val alarms = loadAll()
        val remaining = alarms.filterNot { it.id == id }
        if (remaining.size != alarms.size) {
            saveAll(remaining)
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
        private val alarmListSerializer = ListSerializer(Alarm.serializer())

        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
}
