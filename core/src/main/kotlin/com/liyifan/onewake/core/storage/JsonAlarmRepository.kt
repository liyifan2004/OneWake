// [INPUT]: 依赖 model 包的 Alarm、AlarmRepository 接口、StorageException、Clock、writeTextAtomically 与 kotlinx.serialization.json
// [OUTPUT]: 提供 JsonAlarmRepository：JSON 文件持久化闹钟；读改写互斥串行、唯一临时文件原子写入；保存前保留 alarms.json.bak 备份；损坏文件隔离为 alarms.json.corrupt-<时间戳> 并尝试从备份恢复；reset 清理主文件与备份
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
    private val lock = Any()

    override fun loadAll(): List<Alarm> = synchronized(lock) { loadAllLocked() }

    override fun saveAll(alarms: List<Alarm>) {
        synchronized(lock) { saveAllLocked(alarms) }
    }

    override fun upsert(alarm: Alarm) {
        synchronized(lock) {
            val alarms = loadAllLocked().toMutableList()
            val index = alarms.indexOfFirst { it.id == alarm.id }
            if (index >= 0) {
                alarms[index] = alarm
            } else {
                alarms.add(alarm)
            }
            saveAllLocked(alarms)
        }
    }

    override fun delete(id: String) {
        synchronized(lock) {
            val alarms = loadAllLocked()
            val remaining = alarms.filterNot { it.id == id }
            if (remaining.size != alarms.size) {
                saveAllLocked(remaining)
            }
        }
    }

    override fun reset() {
        synchronized(lock) {
            if (file.exists() && !file.delete()) {
                throw StorageException("重置闹钟数据失败：${file.path}")
            }
            if (backupFile.exists() && !backupFile.delete()) {
                throw StorageException("重置闹钟数据失败：${backupFile.path}")
            }
        }
    }

    private fun loadAllLocked(): List<Alarm> {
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

    private fun saveAllLocked(alarms: List<Alarm>) {
        val content = json.encodeToString(alarmListSerializer, alarms)
        val previous = readValidAlarms(file)
        if (previous != null) {
            writeTextAtomically(
                target = backupFile,
                content = json.encodeToString(alarmListSerializer, previous),
                failureMessage = "保存闹钟备份失败",
            )
        }
        writeTextAtomically(
            target = file,
            content = content,
            failureMessage = "保存闹钟数据失败",
        )
    }

    private fun recoverFromCorruption(reason: String, error: Exception): List<Alarm> {
        val quarantined = quarantineCorruptFile()
        val backup = readValidAlarms(backupFile)
        if (backup != null) {
            writeTextAtomically(
                target = file,
                content = json.encodeToString(alarmListSerializer, backup),
                failureMessage = "恢复闹钟备份失败",
            )
            return backup
        }
        throw StorageException("$reason，已隔离为 ${quarantined.name}", error)
    }

    private fun restoreFromBackupOrEmpty(): List<Alarm> {
        val backup = readValidAlarms(backupFile) ?: return emptyList()
        writeTextAtomically(
            target = file,
            content = json.encodeToString(alarmListSerializer, backup),
            failureMessage = "恢复闹钟备份失败",
        )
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
