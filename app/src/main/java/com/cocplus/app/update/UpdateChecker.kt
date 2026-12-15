package com.cocplus.app.update

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * 请求 GitHub 最新的正式 Release。只做阻塞 IO，调用方负责切到 IO 线程。
 */
class UpdateChecker {

    fun fetchLatest(): UpdateFetchResult {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(UpdateConfig.API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = UpdateConfig.CONNECT_TIMEOUT_MS
                readTimeout = UpdateConfig.READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                setRequestProperty("User-Agent", UpdateConfig.USER_AGENT)
            }

            when (val status = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> parseRelease(
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() },
                )

                HttpURLConnection.HTTP_NOT_FOUND -> UpdateFetchResult.Failure("GitHub 上还没有发布版本")

                HttpURLConnection.HTTP_FORBIDDEN, 429 ->
                    UpdateFetchResult.Failure(rateLimitMessage(connection))

                else -> UpdateFetchResult.Failure("GitHub 返回异常（$status），请稍后重试")
            }
        } catch (error: Exception) {
            UpdateFetchResult.Failure(networkMessage(error))
        } finally {
            connection?.disconnect()
        }
    }

    internal fun parseRelease(jsonText: String): UpdateFetchResult {
        val json = runCatching { JSONObject(jsonText) }
            .getOrElse { return UpdateFetchResult.Failure("更新信息解析失败，请稍后重试") }

        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
            return UpdateFetchResult.Failure("最新发布还不是正式版，请稍后再试")
        }

        val tag = json.optString("tag_name").trim()
        val versionCode = AppVersion.codeFromTag(tag)
            ?: return UpdateFetchResult.Failure("发布版本号格式不正确（$tag）")

        val assets = json.optJSONArray("assets")
            ?: return UpdateFetchResult.Failure("该版本没有可下载的安装包")

        var apk: JSONObject? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            if (name == UpdateConfig.FIXED_APK_NAME) {
                apk = asset
                break
            }
            if (apk == null && name.endsWith(".apk", ignoreCase = true)) apk = asset
        }
        val asset = apk ?: return UpdateFetchResult.Failure("该版本没有可下载的安装包")

        val apkUrl = asset.optString("browser_download_url").trim()
        if (!isAllowedDownloadUrl(apkUrl)) {
            return UpdateFetchResult.Failure("下载地址异常，请前往发布页手动下载")
        }

        val digest = asset.optString("digest").trim().removePrefix("sha256:").lowercase()
        if (!digest.matches(Regex("""[0-9a-f]{64}"""))) {
            return UpdateFetchResult.Failure("该版本缺少 SHA-256 校验信息，请前往发布页下载")
        }

        val pageUrl = json.optString("html_url").ifBlank { UpdateConfig.RELEASE_PAGE_URL }
        return UpdateFetchResult.Success(
            UpdateInfo(
                versionName = tag.removePrefix("v").removePrefix("V"),
                versionCode = versionCode,
                tagName = tag,
                releaseNotes = json.optString("body").trim(),
                pageUrl = pageUrl,
                apkUrl = apkUrl,
                apkSize = asset.optLong("size", 0L),
                sha256 = digest,
            ),
        )
    }

    private fun isAllowedDownloadUrl(url: String): Boolean {
        if (!url.startsWith("https://")) return false
        val host = runCatching { URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host.endsWith(".githubusercontent.com")
    }

    private fun rateLimitMessage(connection: HttpURLConnection): String {
        val remaining = connection.getHeaderField("X-RateLimit-Remaining")
        return if (remaining == "0" || connection.responseCode == 429) {
            "GitHub 请求过于频繁，请稍后再试"
        } else {
            "GitHub 拒绝了本次请求，请稍后重试"
        }
    }

    private fun networkMessage(error: Exception): String = when (error) {
        is java.net.SocketTimeoutException -> "连接 GitHub 超时，请检查网络后重试"
        is java.net.UnknownHostException -> "无法连接 GitHub，请检查网络后重试"
        is java.io.IOException -> "网络连接失败，请检查网络后重试"
        else -> "检查更新失败，请稍后重试"
    }
}
