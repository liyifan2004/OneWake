// [INPUT]: 依赖 storage 包 JsonAlarmRepository/StorageException 与 testutil 夹具
// [OUTPUT]: 提供闹钟 JSON 仓库的读写、默认值、损坏隔离/备份恢复/重置、并发 upsert 不丢更新与唯一临时文件测试
// [POS]: storage 包仓库测试。验证原子写入后无残留临时文件、坏文件隔离为 corrupt-<时间戳> 并抛出用户可识别异常。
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
import java.util.concurrent.CountDownLatch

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
                bluetoothDevicesAreSpeakers = true,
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
        assertFalse(loaded.bluetoothDevicesAreSpeakers)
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

    @Test
    fun corrupt_file_is_quarantined_with_timestamp_and_throws_without_backup() {
        val file = File(temporaryFolder.root, "alarms.json")
        val repository = JsonAlarmRepository(file, clock = { FIXED_MILLIS })
        file.writeText("{ not json")

        val error = runCatching { repository.loadAll() }.exceptionOrNull()

        assertTrue(error is StorageException)
        val quarantined = File(temporaryFolder.root, "alarms.json.corrupt-$FIXED_MILLIS")
        assertTrue(quarantined.exists())
        assertEquals("{ not json", quarantined.readText())
        assertFalse(file.exists())
    }

    @Test
    fun corrupt_file_with_valid_backup_recovers_backup_and_quarantines_corrupt() {
        val (repository, file) = repository()
        repository.saveAll(listOf(alarm(id = "a1")))
        repository.saveAll(listOf(alarm(id = "a1"), alarm(id = "a2")))
        file.writeText("{ not json")

        val loaded = repository.loadAll()

        assertEquals(listOf("a1"), loaded.map { it.id })
        assertTrue(File(temporaryFolder.root, "alarms.json.bak").exists())
        assertTrue(temporaryFolder.root.listFiles().orEmpty().any { it.name.startsWith("alarms.json.corrupt-") })
        assertEquals(listOf("a1"), repository.loadAll().map { it.id })
    }

    @Test
    fun save_all_keeps_previous_valid_file_as_backup() {
        val (repository, file) = repository()
        repository.saveAll(listOf(alarm(id = "a1")))
        repository.saveAll(listOf(alarm(id = "a2")))

        val backup = File(temporaryFolder.root, "alarms.json.bak")
        assertTrue(backup.exists())
        assertTrue(backup.readText().contains("\"a1\""))
        assertEquals(listOf("a2"), repository.loadAll().map { it.id })
        assertTrue(file.exists())
    }

    @Test
    fun missing_main_file_restores_from_valid_backup() {
        val (repository, file) = repository()
        repository.saveAll(listOf(alarm(id = "a1")))
        repository.saveAll(listOf(alarm(id = "a2")))
        file.delete()

        val loaded = repository.loadAll()

        assertEquals(listOf("a1"), loaded.map { it.id })
        assertTrue(file.exists())
    }

    @Test
    fun save_after_corrupt_main_does_not_overwrite_backup_with_corrupt_content() {
        val (repository, file) = repository()
        repository.saveAll(listOf(alarm(id = "a1")))
        repository.saveAll(listOf(alarm(id = "a2")))
        file.writeText("{ not json")

        repository.saveAll(listOf(alarm(id = "a3")))

        val backup = File(temporaryFolder.root, "alarms.json.bak")
        assertTrue(backup.readText().contains("\"a1\""))
        assertFalse(backup.readText().contains("\"a3\""))
        assertEquals(listOf("a3"), repository.loadAll().map { it.id })
    }

    @Test
    fun reset_removes_main_and_backup_and_allows_saving_again() {
        val (repository, file) = repository()
        repository.saveAll(listOf(alarm(id = "a1")))
        repository.saveAll(listOf(alarm(id = "a2")))

        repository.reset()

        assertFalse(file.exists())
        assertFalse(File(temporaryFolder.root, "alarms.json.bak").exists())
        assertTrue(repository.loadAll().isEmpty())
        repository.saveAll(listOf(alarm(id = "a3")))
        assertEquals(listOf("a3"), repository.loadAll().map { it.id })
    }

    @Test
    fun concurrent_upserts_are_serialized_and_lose_no_update() {
        val (repository, file) = repository()
        val startGate = CountDownLatch(1)
        val threadCount = 8
        val perThread = 25
        val threads = (0 until threadCount).map { thread ->
            Thread {
                startGate.await()
                repeat(perThread) { index ->
                    repository.upsert(alarm(id = "c-$thread-$index"))
                }
            }.also { it.start() }
        }

        startGate.countDown()
        threads.forEach { it.join() }

        val loaded = repository.loadAll()
        assertEquals(threadCount * perThread, loaded.size)
        assertEquals(threadCount * perThread, loaded.map { it.id }.toSet().size)
        val leftoverTemps = file.parentFile.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
        assertTrue(leftoverTemps.isEmpty())
    }

    @Test
    fun save_leaves_no_temporary_suffix_files_behind() {
        val (repository, file) = repository()
        repository.upsert(alarm(id = "a1"))
        repository.upsert(alarm(id = "a2"))

        val leftoverTemps = file.parentFile.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
        assertTrue(leftoverTemps.isEmpty())
    }

    companion object {
        private const val FIXED_MILLIS = 1_766_380_800_000L
    }
}
