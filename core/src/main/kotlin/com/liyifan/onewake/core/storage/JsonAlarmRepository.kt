// [INPUT]: 依赖 model 包的 Alarm、AlarmRepository 接口、StorageException、Clock 与 kotlinx.serialization.json
// [OUTPUT]: 提供 JsonAlarmRepository：JSON 文件持久化闹钟；保存前保留 alarms.json.bak 备份；损坏文件隔离为 alarms.json.corrupt-<时间戳> 并尝试从备份恢复；reset 清理主文件与备份
// [POS]: storage 包的仓库实现。文件不存在或为空时返回空列表；损坏或读写失败抛出 StorageException。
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
    private val clock: Clock = SystemClock,
) : AlarmRepository {
    override fun loadAll(): List<Alarm> {
        if (!file.exists()) {
            return restoreFromBackupOrEmpty()
        }
        return try {
            val text = file.readText(Charsets.UTF_8)
            if (text.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(alarmListSerializer, text)
            }
        } catch (error: SerializationException) {
            recoverFromCorruption("闹钟数据文件已损坏", error)
        } catch (error: IllegalArgumentException) {
            recoverFromCorruption("闹钟数据文件包含非法字段", error)
        } catch (error: IOException) {
            throw StorageException("读取闹钟数据失败：${file.path}", error)
        }
    }

    override fun saveAll(alarms: List<Alarm>) {
        val parent = file.absoluteFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw StorageException("无法创建闹钟数据目录：${parent.path}")
        }
        val content = json.encodeToString(alarmListSerializer, alarms)
        val previous = readValidAlarms(file)
        if (previous != null) {
            writeAtomically(backupFile, json.encodeToString(alarmListSerializer, previous))
        }
        writeAtomically(file, content)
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

    override fun reset() {
        if (file.exists() && !file.delete()) {
            throw StorageException("重置闹钟数据失败：${file.path}")
        }
        if (backupFile.exists() && !backupFile.delete()) {
            throw StorageException("重置闹钟数据失败：${backupFile.path}")
        }
    }

    private fun recoverFromCorruption(reason: String, error: Exception): List<Alarm> {
        val quarantined = quarantineCorruptFile()
        val backup = readValidAlarms(backupFile)
        if (backup != null) {
            writeAtomically(file, json.encodeToString(alarmListSerializer, backup))
            return backup
        }
        throw StorageException("$reason，已隔离为 ${quarantined.name}", error)
    }

    private fun restoreFromBackupOrEmpty(): List<Alarm> {
        val backup = readValidAlarms(backupFile) ?: return emptyList()
        writeAtomically(file, json.encodeToString(alarmListSerializer, backup))
        return backup
    }

    private fun quarantineCorruptFile(): File {
        val parent = file.absoluteFile.parentFile
        val base = File(parent, "${file.name}.corrupt-${clock.nowMillis()}")
        var target = base
        var suffix = 1
        while (target.exists()) {
            target = File(parent, "${base.name}-$suffix")
            suffix++
        }
        try {
            moveAtomically(file, target)
        } catch (error: IOException) {
            throw StorageException("隔离损坏的闹钟数据失败：${file.path}", error)
        }
        return target
    }

    private fun readValidAlarms(target: File): List<Alarm>? {
        if (!target.exists()) {
            return null
        }
        return try {
            val text = target.readText(Charsets.UTF_8)
            if (text.isBlank()) emptyList() else json.decodeFromString(alarmListSerializer, text)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    private fun writeAtomically(target: File, content: String) {
        val parent = target.absoluteFile.parentFile
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw StorageException("无法创建闹钟数据目录：${parent.path}")
        }
        val temp = File(parent, "${target.name}.tmp")
        try {
            temp.writeText(content, Charsets.UTF_8)
            moveAtomically(temp, target)
        } catch (error: IOException) {
            temp.delete()
            throw StorageException("保存闹钟数据失败：${target.path}", error)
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

    private val backupFile: File
        get() = File(file.absoluteFile.parentFile, "${file.name}.bak")

    companion object {
        private val alarmListSerializer = ListSerializer(Alarm.serializer())

        val defaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }
}
