// [INPUT]: 依赖 UpdateConfig
// [OUTPUT]: 提供 Release tag 与版本号解析比较（v 前缀、三段数字、忽略预发布后缀）、Location 提取 tag、资产 URL 与 User-Agent 纯函数
// [POS]: update 包的版本契约纯逻辑。ReleaseChecker、UpdateManager 与校验器共用，解析失败一律视为不是新版本。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

object VersionContract {
    private const val VERSION_SEGMENT_COUNT = 3
    private const val TAG_MARKER = "/releases/tag/"
    private const val RELEASES_SEGMENT = "/releases"

    fun tagVersion(tag: String): String = tag.trim().removePrefix("v")

    fun parseVersion(version: String): List<Int>? {
        val normalized = version.trim().removePrefix("v")
        val core = normalized.substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        if (parts.size != VERSION_SEGMENT_COUNT) {
            return null
        }
        return parts.map { part -> part.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
    }

    fun compareVersions(left: String, right: String): Int? {
        val leftParts = parseVersion(left) ?: return null
        val rightParts = parseVersion(right) ?: return null
        for (index in 0 until VERSION_SEGMENT_COUNT) {
            val comparison = leftParts[index].compareTo(rightParts[index])
            if (comparison != 0) {
                return comparison
            }
        }
        return 0
    }

    fun isNewerVersion(currentVersionName: String, candidateTag: String): Boolean {
        val comparison = compareVersions(currentVersionName, tagVersion(candidateTag)) ?: return false
        return comparison < 0
    }

    fun versionNamesMatch(actualVersionName: String, tagVersion: String): Boolean {
        val actual = parseVersion(actualVersionName)
        val expected = parseVersion(tagVersion)
        return if (actual != null && expected != null) {
            actual == expected
        } else {
            actualVersionName == tagVersion
        }
    }

    fun extractTagFromLocation(location: String?): String? {
        val value = location?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val index = value.indexOf(TAG_MARKER)
        if (index < 0) {
            return null
        }
        val rest = value.substring(index + TAG_MARKER.length)
        val tag = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        return tag.takeIf { it.isNotBlank() && it.none { char -> char.isWhitespace() } }
    }

    fun isReleasesLocationWithoutTag(location: String?): Boolean {
        val value = location?.trim() ?: return false
        return value.contains(RELEASES_SEGMENT) && extractTagFromLocation(value) == null
    }

    fun releaseAssetUrl(tag: String): String = UpdateConfig.releaseAssetUrl(tag)

    fun userAgent(versionName: String): String = UpdateConfig.userAgent(versionName)
}
