// [INPUT]: 依赖 storage 包 JsonAlarmRepository/StorageException 与 testutil 夹具
// [OUTPUT]: 提供闹钟 JSON 仓库的读写、默认值、损坏处理与 upsert/delete 测试
// [POS]: storage 包仓库测试。验证原子写入后无残留临时文件、坏文件抛出用户可识别异常。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import com.liyifan.onewake.core.model.Alarm
import com.liyifan.onewake.core.model.Mode
import com.liyifan.onewake.core.testutil.alarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.DayOfWeek

class JsonAlarmRepositoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun repository(): Pair<JsonAlarmRepository, File> {
        val file = File(temporaryFolder.root, "alarms.json")
        return JsonAlarmRepository(file) to file
    }

    @Test
    fun save_and_load_round_trips_all_fields() {
        val (repository, _) = repository()
        val alarms = listOf(
            alarm(
                id = "a1",
                hour = 6,
                minute = 45,
                days = setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
                mode = Mode.CUSTOM,
                deadlineMinutes = 20,
                autoResumeHeadphone = false,
                disconnectAlertEnabled = false,
                disconnectAlertWindowMinutes = 15,
                disconnectAlertDebounceSeconds = 5,
                autoVolume = false,
            ),
            alarm(id = "a2", days = emptySet(), mode = Mode.STRICT_SILENT),
        )

        repository.saveAll(alarms)

        assertEquals(alarms, repository.loadAll())
    }

    @Test
    fun missing_or_blank_file_returns_empty_list() {
        val (repository, file) = repository()

        assertTrue(repository.loadAll().isEmpty())

        file.writeText("   \n")
        assertTrue(repository.loadAll().isEmpty())
    }

    @Test
    fun missing_optional_fields_fall_back_to_defaults() {
        val (repository, file) = repository()
        file.writeText(
            """
            [
              {
                "id": "a1",
                "hour": 7,
                "minute": 0,
                "days": ["MONDAY"],
                "enabled": true,
                "label": "起床",
                "mode": "FALLBACK"
              }
            ]
            """.trimIndent(),
        )

        val loaded = repository.loadAll().single()
        assertEquals(Alarm.DEFAULT_DEADLINE_MINUTES, loaded.deadlineMinutes)
        assertEquals(Alarm.DEFAULT_DISCONNECT_ALERT_WINDOW_MINUTES, loaded.disconnectAlertWindowMinutes)
        assertEquals(Alarm.DEFAULT_DISCONNECT_ALERT_DEBOUNCE_SECONDS, loaded.disconnectAlertDebounceSeconds)
        assertTrue(loaded.autoResumeHeadphone)
        assertTrue(loaded.autoVolume)
        assertTrue(loaded.disconnectAlertEnabled)
    }

    @Test
    fun corrupt_json_throws_storage_exception() {
        val (repository, file) = repository()
        file.writeText("{ not json")

        val error = runCatching { repository.loadAll() }.exceptionOrNull()
        assertTrue(error is StorageException)
    }

    @Test
    fun invalid_field_value_throws_storage_exception() {
        val (repository, file) = repository()
        file.writeText(
            """
            [{"id":"a1","hour":25,"minute":0,"days":[],"enabled":true,"label":"x","mode":"FALLBACK"}]
            """.trimIndent(),
        )

        val error = runCatching { repository.loadAll() }.exceptionOrNull()
        assertTrue(error is StorageException)
    }

    @Test
    fun upsert_updates_existing_and_appends_new() {
        val (repository, _) = repository()
        repository.saveAll(listOf(alarm(id = "a1", hour = 6), alarm(id = "a2", hour = 7)))

        repository.upsert(alarm(id = "a1", hour = 8))
        repository.upsert(alarm(id = "a3", hour = 9))

        val loaded = repository.loadAll()
        assertEquals(listOf("a1", "a2", "a3"), loaded.map { it.id })
        assertEquals(8, loaded.first { it.id == "a1" }.hour)
    }

    @Test
    fun delete_removes_alarm_by_id() {
        val (repository, _) = repository()
        repository.saveAll(listOf(alarm(id = "a1"), alarm(id = "a2")))

        repository.delete("a1")

        assertEquals(listOf("a2"), repository.loadAll().map { it.id })
    }

    @Test
    fun save_leaves_no_temporary_file_behind() {
        val (repository, file) = repository()
        repository.saveAll(listOf(alarm()))

        assertTrue(file.exists())
        assertFalse(File(file.parentFile, "${file.name}.tmp").exists())
    }
}
