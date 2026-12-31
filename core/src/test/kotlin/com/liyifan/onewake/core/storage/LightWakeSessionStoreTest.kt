// [INPUT]: 依赖 storage 包的 LightWakeSessionStore 与 LightWakeSession、JUnit 与 TemporaryFolder
// [OUTPUT]: 提供光唤醒后台会话持久化、按闹钟清除、损坏文件回退与临时文件清理测试
// [POS]: storage 包的 LightWakeSessionStore 单元测试。验证光唤醒会话跨实例恢复且不引入临时文件残留。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.core.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LightWakeSessionStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private fun file(): File = File(temporaryFolder.root, "light_wake_session.json")

    @Test
    fun session_survives_new_store_instance_and_clears_by_alarm() {
        val store = LightWakeSessionStore(file())
        store.start(alarmId = "a1", lightStartMillis = 500L, lightTotalMillis = 300_000L)

        assertEquals(LightWakeSession("a1", 500L, 300_000L), LightWakeSessionStore(file()).activeSession())

        store.clear(alarmId = "a2")
        assertEquals("a1", LightWakeSessionStore(file()).activeSession()?.alarmId)

        store.clear(alarmId = "a1")
        assertNull(LightWakeSessionStore(file()).activeSession())
    }

    @Test
    fun missing_blank_or_corrupt_file_falls_back_to_empty_state() {
        assertNull(LightWakeSessionStore(file()).activeSession())

        val target = file()
        target.writeText("  \n")
        assertNull(LightWakeSessionStore(target).activeSession())

        target.writeText("{ not json")
        assertNull(LightWakeSessionStore(target).activeSession())
    }

    @Test
    fun save_leaves_no_temporary_file_behind() {
        val target = file()
        LightWakeSessionStore(target).start("a1", 1L, 2L)

        assertTrue(target.exists())
        assertFalse(File(target.parentFile, "${target.name}.tmp").exists())
    }
}
