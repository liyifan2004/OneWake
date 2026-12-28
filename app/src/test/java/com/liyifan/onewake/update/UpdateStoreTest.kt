// [INPUT]: 依赖 Context/ApplicationProvider、UpdateStore、UpdateSnapshot/Status/ReadyMarker/ErrorKind 与 Robolectric
// [OUTPUT]: 提供 UpdateStore 持久化往返与 skippedVersion / 稍后 24h / 取消下载版本 / pending_install 分开存储测试
// [POS]: update 包状态存储测试。验证跨实例读取快照时三个语义字段互不覆盖、就绪标记字段完整。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class UpdateStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before
    fun clearPreferences() {
        context.getSharedPreferences("onewake_update", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun snapshot_round_trips_across_store_instances() {
        val marker = UpdateReadyMarker("VERIFIED", "0.3.0", "v0.3.0", "app-release.apk", 1234, 5678)
        val store = UpdateStore(context)
        store.update {
            it.copy(
                status = UpdateStatus.READY,
                availableVersion = "0.3.0",
                availableTag = "v0.3.0",
                downloadedBytes = 1234,
                totalBytes = 2000,
                errorKind = UpdateErrorKind.TIMEOUT,
                etag = "etag-1",
                lastModified = "date-1",
                ready = marker,
                pendingInstall = true,
                lastCheckAtMillis = 999,
                downloadTriggerManual = true,
            )
        }

        val reloaded = UpdateStore(context).current()

        assertEquals(UpdateStatus.READY, reloaded.status)
        assertEquals("0.3.0", reloaded.availableVersion)
        assertEquals("v0.3.0", reloaded.availableTag)
        assertEquals(1234L, reloaded.downloadedBytes)
        assertEquals(2000L, reloaded.totalBytes)
        assertEquals(UpdateErrorKind.TIMEOUT, reloaded.errorKind)
        assertEquals("etag-1", reloaded.etag)
        assertEquals("date-1", reloaded.lastModified)
        assertEquals(marker, reloaded.ready)
        assertTrue(reloaded.pendingInstall)
        assertEquals(999L, reloaded.lastCheckAtMillis)
        assertTrue(reloaded.downloadTriggerManual)
    }

    @Test
    fun snooze_ignore_and_cancel_flags_are_persisted_separately() {
        val store = UpdateStore(context)
        store.update {
            it.copy(
                snoozedVersion = "0.3.0",
                snoozeUntilMillis = 5000,
                skippedVersion = "0.2.9",
                cancelledDownloadVersion = "0.2.8",
            )
        }
        store.update { it.copy(skippedVersion = "0.3.0") }

        val reloaded = UpdateStore(context).current()

        assertEquals("0.3.0", reloaded.skippedVersion)
        assertEquals("0.3.0", reloaded.snoozedVersion)
        assertEquals(5000L, reloaded.snoozeUntilMillis)
        assertEquals("0.2.8", reloaded.cancelledDownloadVersion)
        assertFalse(reloaded.pendingInstall)
    }
}
