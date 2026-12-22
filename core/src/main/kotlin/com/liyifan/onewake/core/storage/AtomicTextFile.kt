// [INPUT]: 依赖 StorageException 与 java.io.File / java.nio.file.Files / java.util.UUID
// [OUTPUT]: 提供 writeTextAtomically(target, content, failureMessage)：带唯一临时后缀的 UTF-8 原子写入
// [POS]: storage 包的共享原子写帮手。JsonAlarmRepository、EventLog 与 WakeSessionStore 共用，避免固定 .tmp 文件在并发写时互相覆盖。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

internal fun writeTextAtomically(target: File, content: String, failureMessage: String) {
    val parent = target.absoluteFile.parentFile
    if (parent != null && !parent.exists() && !parent.mkdirs()) {
        throw StorageException("无法创建数据目录：${parent.path}")
    }
    val temp = File(parent, "${target.name}.${UUID.randomUUID()}.tmp")
    try {
        temp.writeText(content, Charsets.UTF_8)
        try {
            Files.move(
                temp.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (error: IOException) {
        temp.delete()
        throw StorageException("$failureMessage：${target.path}", error)
    }
}
