// [INPUT]: 依赖 storage 包 EventLog/RecordedEvent/Clock 与 JUnit TemporaryFolder
// [OUTPUT]: 提供事件记录 JSON Lines 写入、坏行跳过、超过 200 行轮转、并发追加不丢事件与 clear 清空的测试
// [POS]: storage 包事件记录测试。验证固定时钟时间戳、只保留最新 200 条与互斥串行写入。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch

class EventLogTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val fixedClock = Clock { 1_700_000_000_000L }

    @Test
    fun record_writes_one_json_line_with_clock_timestamp() {
        val file = File(temporaryFolder.root, "events.log")
        val log = EventLog(file, fixedClock)

        log.record(type = "STARTED", alarmId = "a1", detail = "耳机响铃")

        val lines = file.readLines().filter { it.isNotBlank() }
        assertEquals(1, lines.size)
        val events = log.readAll()
        assertEquals(1, events.size)
        assertEquals(1_700_000_000_000L, events.single().timestampMillis)
        assertEquals("STARTED", events.single().type)
        assertEquals("a1", events.single().alarmId)
    }

    @Test
    fun default_limit_is_200_lines() {
        assertEquals(200, EventLog.DEFAULT_MAX_LINES)
    }

    @Test
    fun exceeding_200_lines_keeps_latest_200() {
        val file = File(temporaryFolder.root, "events.log")
        val log = EventLog(file, fixedClock)

        repeat(205) { index ->
            log.record(type = "TICK", detail = "n=$index")
        }

        val lines = file.readLines().filter { it.isNotBlank() }
        assertEquals(200, lines.size)
        val events = log.readAll()
        assertEquals(200, events.size)
        assertEquals("n=5", events.first().detail)
        assertEquals("n=204", events.last().detail)
    }

    @Test
    fun corrupt_line_is_skipped_when_reading() {
        val file = File(temporaryFolder.root, "events.log")
        file.writeText(
            """
            {"timestampMillis":1,"type":"ARMED"}
            not-json
            {"timestampMillis":2,"type":"STARTED"}
            """.trimIndent(),
        )
        val log = EventLog(file, fixedClock)

        val events = log.readAll()

        assertEquals(listOf("ARMED", "STARTED"), events.map { it.type })
    }

    @Test
    fun concurrent_appends_are_serialized_and_lose_no_event() {
        val file = File(temporaryFolder.root, "events.log")
        val log = EventLog(file, fixedClock, maxLines = 200)
        val startGate = CountDownLatch(1)
        val threadCount = 4
        val perThread = 30
        val threads = (0 until threadCount).map { thread ->
            Thread {
                startGate.await()
                repeat(perThread) { index ->
                    log.append(RecordedEvent(timestampMillis = index.toLong(), type = "T", detail = "t$thread-$index"))
                }
            }.also { it.start() }
        }

        startGate.countDown()
        threads.forEach { it.join() }

        val events = log.readAll()
        assertEquals(threadCount * perThread, events.size)
        assertEquals(threadCount * perThread, events.map { it.detail }.toSet().size)
        val leftoverTemps = file.parentFile.listFiles().orEmpty().filter { it.name.endsWith(".tmp") }
        assertTrue(leftoverTemps.isEmpty())
    }

    @Test
    fun clear_removes_all_recorded_events() {
        val file = File(temporaryFolder.root, "events.log")
        val log = EventLog(file, fixedClock)
        log.record(type = "ARMED", alarmId = "a1")
        log.record(type = "STARTED", alarmId = "a1")

        log.clear()

        assertTrue(log.readAll().isEmpty())
        assertTrue(file.readText().isBlank())
        log.record(type = "CONFIRMED", alarmId = "a1")
        assertEquals(listOf("CONFIRMED"), log.readAll().map { it.type })
    }

    @Test
    fun custom_limit_rotates_oldest_entries() {
        val file = File(temporaryFolder.root, "events.log")
        val log = EventLog(file, fixedClock, maxLines = 3)

        repeat(5) { index -> log.record(type = "TICK", detail = "n=$index") }

        assertEquals(listOf("n=2", "n=3", "n=4"), log.readAll().map { it.detail })
        assertTrue(File(file.parentFile, "${file.name}.tmp").exists().not())
    }
}
