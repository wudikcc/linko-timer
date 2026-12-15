package com.cocplus.app.update

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class UpdateDownloader(private val context: Context) {

    suspend fun download(
        info: UpdateInfo,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, UpdateConfig.DOWNLOAD_DIR).apply { mkdirs() }
        val target = File(dir, UpdateConfig.FIXED_APK_NAME)
        val part = File(dir, "${UpdateConfig.FIXED_APK_NAME}.part")
        if (target.exists()) target.delete()
        part.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = UpdateConfig.CONNECT_TIMEOUT_MS
                readTimeout = UpdateConfig.READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/octet-stream")
                setRequestProperty("Accept-Encoding", "identity")
                setRequestProperty("User-Agent", UpdateConfig.USER_AGENT)
            }

            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw UpdateException(
                    when (status) {
                        HttpURLConnection.HTTP_FORBIDDEN, 429 ->
                            "下载请求被 GitHub 拒绝，请稍后重试"
                        HttpURLConnection.HTTP_NOT_FOUND -> "安装包不存在，请前往发布页下载"
                        else -> "下载失败（HTTP $status），请稍后重试"
                    },
                )
            }

            val total = connection.contentLengthLong.takeIf { it > 0L } ?: info.apkSize
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastReported = -1L

            withContext(Dispatchers.Main) { onProgress(0L, total) }

            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(part).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        if (read == 0) continue
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        val percent = if (total > 0L) downloaded * 100L / total else 0L
                        if (percent != lastReported) {
                            lastReported = percent
                            withContext(Dispatchers.Main) { onProgress(downloaded, total) }
                        }
                    }
                    output.flush()
                }
            }

            if (info.apkSize > 0L && downloaded != info.apkSize) {
                throw UpdateException("安装包大小不一致，可能下载不完整，请重试")
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            if (!actualHash.equals(info.sha256, ignoreCase = true)) {
                throw UpdateException("安装包校验失败，请重新下载")
            }

            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            withContext(Dispatchers.Main) { onProgress(downloaded, downloaded) }
            target
        } catch (error: UpdateException) {
            part.delete()
            throw error
        } catch (error: java.io.IOException) {
            part.delete()
            throw UpdateException("下载中断，请检查网络后重试")
        } catch (error: Exception) {
            part.delete()
            if (error is kotlinx.coroutines.CancellationException) throw error
            throw UpdateException("下载失败，请稍后重试")
        } finally {
            connection?.disconnect()
        }
    }
}
