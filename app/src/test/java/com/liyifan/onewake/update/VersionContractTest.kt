// [INPUT]: 依赖 VersionContract 与 UpdateConfig
// [OUTPUT]: 提供版本比较、tag 解析、预发布后缀忽略、Location 提取 tag、资产 URL 与 User-Agent 的纯函数单测
// [POS]: update 包版本契约测试。覆盖三段数字逐位比较、解析失败视为不是新版本与 /releases/tag/<tag> 提取。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionContractTest {
    @Test
    fun parse_version_accepts_three_numeric_segments_and_ignores_prerelease_suffix() {
        assertEquals(listOf(0, 3, 0), VersionContract.parseVersion("v0.3.0"))
        assertEquals(listOf(0, 3, 0), VersionContract.parseVersion("0.3.0"))
        assertEquals(listOf(0, 3, 0), VersionContract.parseVersion("v0.3.0-beta.1"))
        assertEquals(listOf(1, 10, 2), VersionContract.parseVersion("1.10.2+build.7"))
        assertNull(VersionContract.parseVersion("v0.3"))
        assertNull(VersionContract.parseVersion("v0.3.x"))
        assertNull(VersionContract.parseVersion("abc"))
    }

    @Test
    fun compare_and_is_newer_compare_each_segment_and_reject_invalid() {
        assertEquals(0, VersionContract.compareVersions("0.3.0", "v0.3.0"))
        assertTrue(VersionContract.isNewerVersion("0.2.0", "v0.3.0"))
        assertTrue(VersionContract.isNewerVersion("0.2.9", "v0.3.0"))
        assertTrue(VersionContract.isNewerVersion("0.9.9", "v1.0.0"))
        assertTrue(VersionContract.isNewerVersion("0.2.0", "v0.2.1-rc.1"))
        assertFalse(VersionContract.isNewerVersion("0.3.0", "v0.3.0"))
        assertFalse(VersionContract.isNewerVersion("0.3.0", "v0.2.9"))
        assertFalse(VersionContract.isNewerVersion("0.2.0", "v0.3"))
        assertFalse(VersionContract.isNewerVersion("0.2.0", "latest"))
    }

    @Test
    fun tag_version_and_version_names_match_ignore_prerelease_suffix() {
        assertEquals("0.3.0", VersionContract.tagVersion("v0.3.0"))
        assertTrue(VersionContract.versionNamesMatch("0.3.0", "0.3.0"))
        assertTrue(VersionContract.versionNamesMatch("0.3.0-beta.1", "0.3.0"))
        assertFalse(VersionContract.versionNamesMatch("0.2.0", "0.3.0"))
    }

    @Test
    fun extract_tag_from_location_reads_only_releases_tag_path() {
        assertEquals(
            "v0.3.0",
            VersionContract.extractTagFromLocation("https://github.com/liyifan2004/OneWake/releases/tag/v0.3.0"),
        )
        assertEquals(
            "v0.3.0",
            VersionContract.extractTagFromLocation("/liyifan2004/OneWake/releases/tag/v0.3.0?x=1"),
        )
        assertNull(VersionContract.extractTagFromLocation(null))
        assertNull(VersionContract.extractTagFromLocation("https://github.com/liyifan2004/OneWake/releases"))
        assertTrue(
            VersionContract.isReleasesLocationWithoutTag(
                "https://github.com/liyifan2004/OneWake/releases",
            ),
        )
    }

    @Test
    fun asset_url_and_user_agent_follow_release_contract() {
        assertEquals(
            "https://github.com/liyifan2004/OneWake/releases/download/v0.3.0/app-release.apk",
            VersionContract.releaseAssetUrl("v0.3.0"),
        )
        assertEquals("OneWake/0.2.0 (Android)", VersionContract.userAgent("0.2.0"))
    }
}
