// [INPUT]: 依赖 android 无、java.net.HttpURLConnection/URL/IOException 等、UpdateConfig、UpdateModels、CheckPolicy 与 VersionContract
// [OUTPUT]: 提供 ReleaseChecker.fetchLatest()：GET releases/latest，不跟随重定向，只读 302 Location 的 tag，连接 10s / 读取 15s，带 User-Agent
// [POS]: update 包的唯一检查网络入口。响应分类与版本解析交给 CheckPolicy 与 VersionContract；本文件只负责 HTTP 与异常映射。
// [PROTOCOL]: 变更时更新此头部，然后检查 CLAUDE.md
package com.liyifan.onewake.update

import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

class ReleaseChecker(private val userAgent: String) {
    fun fetchLatest(): CheckOutcome {
        var connection: HttpURLConnection? = null
        return try {
            connection = openConnection()
            val statusCode = connection.responseCode
            val location = connection.getHeaderField(HEADER_LOCATION)
            CheckPolicy.classify(statusCode, location)
        } catch (error: IOException) {
            CheckOutcome.Failure(mapIOException(error))
        } finally {
            connection?.disconnect()
        }
    }

    private fun openConnection(): HttpURLConnection {
        val connection = URL(UpdateConfig.RELEASES_LATEST_URL).openConnection() as HttpURLConnection
        connection.requestMethod = HTTP_METHOD_GET
        connection.connectTimeout = UpdateConfig.CHECK_CONNECT_TIMEOUT_MS
        connection.readTimeout = UpdateConfig.CHECK_READ_TIMEOUT_MS
        connection.instanceFollowRedirects = false
        connection.setRequestProperty(HEADER_USER_AGENT, userAgent)
        connection.connect()
        return connection
    }

    private fun mapIOException(error: IOException): UpdateErrorKind = when (error) {
        is SocketTimeoutException -> UpdateErrorKind.TIMEOUT
        is UnknownHostException -> UpdateErrorKind.NETWORK_UNAVAILABLE
        is ConnectException -> UpdateErrorKind.CONNECTION_FAILED
        else -> UpdateErrorKind.CONNECTION_FAILED
    }

    private companion object {
        const val HTTP_METHOD_GET = "GET"
        const val HEADER_LOCATION = "Location"
        const val HEADER_USER_AGENT = "User-Agent"
    }
}
