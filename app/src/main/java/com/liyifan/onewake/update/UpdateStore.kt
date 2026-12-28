// [INPUT]: 依赖 android.content.Context/SharedPreferences、kotlinx.coroutines.flow.MutableStateFlow/StateFlow 与 UpdateModels
// [OUTPUT]: 提供 UpdateStore：持久化 UpdateSnapshot（状态、可用版本、进度、错误、ETag/Last-Modified、就绪标记、skippedVersion、稍后 24h、取消下载版本、pending_install、上次检查时间）并暴露 StateFlow
// [POS]: update 包的唯一状态存储。AppContainer 持有单例；Activity、Worker 与 Installer 读写同一份快照，所有写操作加锁并把字段分开持久化。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class UpdateStore(context: Context) {
    private val preferences: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())

    val snapshot: StateFlow<UpdateSnapshot> = state.asStateFlow()

    fun current(): UpdateSnapshot = state.value

    @Synchronized
    fun update(transform: (UpdateSnapshot) -> UpdateSnapshot): UpdateSnapshot {
        val updated = transform(state.value)
        if (updated != state.value) {
            write(updated)
            state.value = updated
        }
        return updated
    }

    @Synchronized
    fun replace(snapshot: UpdateSnapshot) {
        if (snapshot != state.value) {
            write(snapshot)
            state.value = snapshot
        }
    }

    private fun load(): UpdateSnapshot {
        val status = readEnum(KEY_STATUS, UpdateStatus.IDLE)
        val ready = loadReadyMarker()
        return UpdateSnapshot(
            status = status,
            availableVersion = preferences.getString(KEY_AVAILABLE_VERSION, null),
            availableTag = preferences.getString(KEY_AVAILABLE_TAG, null),
            downloadedBytes = preferences.getLong(KEY_DOWNLOADED_BYTES, 0),
            totalBytes = readNullableLong(KEY_TOTAL_BYTES),
            errorKind = readEnumOrNull<UpdateErrorKind>(KEY_ERROR_KIND),
            etag = preferences.getString(KEY_ETAG, null),
            lastModified = preferences.getString(KEY_LAST_MODIFIED, null),
            ready = ready,
            skippedVersion = preferences.getString(KEY_SKIPPED_VERSION, null),
            snoozedVersion = preferences.getString(KEY_SNOOZED_VERSION, null),
            snoozeUntilMillis = preferences.getLong(KEY_SNOOZE_UNTIL, 0),
            cancelledDownloadVersion = preferences.getString(KEY_CANCELLED_DOWNLOAD_VERSION, null),
            pendingInstall = preferences.getBoolean(KEY_PENDING_INSTALL, false),
            lastCheckAtMillis = preferences.getLong(KEY_LAST_CHECK_AT, 0),
            downloadTriggerManual = preferences.getBoolean(KEY_DOWNLOAD_MANUAL, false),
        )
    }

    private fun loadReadyMarker(): UpdateReadyMarker? {
        val readyState = preferences.getString(KEY_READY_STATE, null) ?: return null
        val version = preferences.getString(KEY_READY_VERSION, null) ?: return null
        val tag = preferences.getString(KEY_READY_TAG, null) ?: return null
        val fileName = preferences.getString(KEY_READY_FILE, null) ?: return null
        return UpdateReadyMarker(
            state = readyState,
            versionName = version,
            tag = tag,
            fileName = fileName,
            fileLength = preferences.getLong(KEY_READY_LENGTH, 0),
            lastModified = preferences.getLong(KEY_READY_MODIFIED, 0),
        )
    }

    private fun write(snapshot: UpdateSnapshot) {
        val editor = preferences.edit()
            .putString(KEY_STATUS, snapshot.status.name)
            .putString(KEY_AVAILABLE_VERSION, snapshot.availableVersion)
            .putString(KEY_AVAILABLE_TAG, snapshot.availableTag)
            .putLong(KEY_DOWNLOADED_BYTES, snapshot.downloadedBytes)
            .putString(KEY_ERROR_KIND, snapshot.errorKind?.name)
            .putString(KEY_ETAG, snapshot.etag)
            .putString(KEY_LAST_MODIFIED, snapshot.lastModified)
            .putString(KEY_SKIPPED_VERSION, snapshot.skippedVersion)
            .putString(KEY_SNOOZED_VERSION, snapshot.snoozedVersion)
            .putLong(KEY_SNOOZE_UNTIL, snapshot.snoozeUntilMillis)
            .putString(KEY_CANCELLED_DOWNLOAD_VERSION, snapshot.cancelledDownloadVersion)
            .putBoolean(KEY_PENDING_INSTALL, snapshot.pendingInstall)
            .putLong(KEY_LAST_CHECK_AT, snapshot.lastCheckAtMillis)
            .putBoolean(KEY_DOWNLOAD_MANUAL, snapshot.downloadTriggerManual)
        writeNullableLong(editor, KEY_TOTAL_BYTES, snapshot.totalBytes)
        val ready = snapshot.ready
        if (ready == null) {
            editor.remove(KEY_READY_STATE)
                .remove(KEY_READY_VERSION)
                .remove(KEY_READY_TAG)
                .remove(KEY_READY_FILE)
                .remove(KEY_READY_LENGTH)
                .remove(KEY_READY_MODIFIED)
        } else {
            editor.putString(KEY_READY_STATE, ready.state)
                .putString(KEY_READY_VERSION, ready.versionName)
                .putString(KEY_READY_TAG, ready.tag)
                .putString(KEY_READY_FILE, ready.fileName)
                .putLong(KEY_READY_LENGTH, ready.fileLength)
                .putLong(KEY_READY_MODIFIED, ready.lastModified)
        }
        editor.apply()
    }

    private fun writeNullableLong(editor: SharedPreferences.Editor, key: String, value: Long?) {
        if (value == null) {
            editor.remove(key)
        } else {
            editor.putLong(key, value)
        }
    }

    private fun readNullableLong(key: String): Long? = if (preferences.contains(key)) preferences.getLong(key, 0) else null

    private inline fun <reified T : Enum<T>> readEnum(key: String, fallback: T): T = preferences.getString(key, null)?.let { value -> enumValues<T>().firstOrNull { it.name == value } } ?: fallback

    private inline fun <reified T : Enum<T>> readEnumOrNull(key: String): T? = preferences.getString(key, null)?.let { value -> enumValues<T>().firstOrNull { it.name == value } }

    private companion object {
        const val PREFERENCES_NAME = "onewake_update"
        const val KEY_STATUS = "status"
        const val KEY_AVAILABLE_VERSION = "available_version"
        const val KEY_AVAILABLE_TAG = "available_tag"
        const val KEY_DOWNLOADED_BYTES = "downloaded_bytes"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_ERROR_KIND = "error_kind"
        const val KEY_ETAG = "etag"
        const val KEY_LAST_MODIFIED = "last_modified"
        const val KEY_READY_STATE = "ready_state"
        const val KEY_READY_VERSION = "ready_version"
        const val KEY_READY_TAG = "ready_tag"
        const val KEY_READY_FILE = "ready_file"
        const val KEY_READY_LENGTH = "ready_length"
        const val KEY_READY_MODIFIED = "ready_modified"
        const val KEY_SKIPPED_VERSION = "skipped_version"
        const val KEY_SNOOZED_VERSION = "snoozed_version"
        const val KEY_SNOOZE_UNTIL = "snooze_until"
        const val KEY_CANCELLED_DOWNLOAD_VERSION = "cancelled_download_version"
        const val KEY_PENDING_INSTALL = "pending_install"
        const val KEY_LAST_CHECK_AT = "last_check_at"
        const val KEY_DOWNLOAD_MANUAL = "download_manual"
    }
}
