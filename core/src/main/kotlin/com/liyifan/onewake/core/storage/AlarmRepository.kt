// [INPUT]: 依赖 model 包的 Alarm
// [OUTPUT]: 提供 AlarmRepository 接口与 StorageException
// [POS]: storage 包的存储抽象。平台层只依赖该接口；JsonAlarmRepository 是其 JSON 文件实现；reset() 清空主文件与备份供损坏恢复使用。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import com.liyifan.onewake.core.model.Alarm

interface AlarmRepository {
    fun loadAll(): List<Alarm>

    fun saveAll(alarms: List<Alarm>)

    fun upsert(alarm: Alarm)

    fun delete(id: String)

    fun reset()
}

class StorageException(message: String, cause: Throwable? = null) : Exception(message, cause)
