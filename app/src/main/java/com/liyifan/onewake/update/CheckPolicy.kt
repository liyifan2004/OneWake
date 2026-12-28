// [INPUT]: 依赖 UpdateConfig、UpdateModels、UpdateErrorPolicy 与 VersionContract
// [OUTPUT]: 提供 CheckOutcome 与 classifyCheckResponse：302 读 Location 的 /releases/tag/<tag>，404 或无 tag 视为尚无发布，其余按可重试/永久分级
// [POS]: update 包的检查响应分类纯逻辑。ReleaseChecker 只负责发起不跟随重定向的 GET，分类全部交给本文件。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

sealed interface CheckOutcome {
    data class Found(val tag: String, val versionName: String) : CheckOutcome
    data object NoRelease : CheckOutcome
    data class Failure(val kind: UpdateErrorKind) : CheckOutcome
}

object CheckPolicy {
    fun classify(statusCode: Int, location: String?): CheckOutcome = when {
        statusCode == UpdateConfig.HTTP_MOVED_TEMPORARILY -> classifyRedirect(location)
        statusCode == UpdateConfig.HTTP_NOT_FOUND -> CheckOutcome.NoRelease
        statusCode in UpdateConfig.HTTP_REDIRECT_MIN..UpdateConfig.HTTP_REDIRECT_MAX ->
            CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID)
        statusCode == UpdateConfig.HTTP_FORBIDDEN -> CheckOutcome.Failure(UpdateErrorKind.HTTP_FORBIDDEN)
        else -> classifyNonRedirect(statusCode)
    }

    private fun classifyRedirect(location: String?): CheckOutcome {
        if (location.isNullOrBlank()) {
            return CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID)
        }
        val tag = VersionContract.extractTagFromLocation(location)
            ?: return if (VersionContract.isReleasesLocationWithoutTag(location)) {
                CheckOutcome.NoRelease
            } else {
                CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID)
            }
        val versionName = VersionContract.tagVersion(tag)
        if (VersionContract.parseVersion(versionName) == null) {
            return CheckOutcome.Failure(UpdateErrorKind.REDIRECT_INVALID)
        }
        return CheckOutcome.Found(tag = tag, versionName = versionName)
    }

    private fun classifyNonRedirect(statusCode: Int): CheckOutcome {
        val kind = UpdateErrorPolicy.classifyHttpStatus(statusCode)
        return CheckOutcome.Failure(kind)
    }
}
