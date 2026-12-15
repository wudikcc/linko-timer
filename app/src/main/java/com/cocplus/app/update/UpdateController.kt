package com.cocplus.app.update

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class UpdateController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val checker = UpdateChecker()
    private val downloader = UpdateDownloader(appContext)
    private var checkJob: Job? = null
    private var downloadJob: Job? = null

    /** 启动时静默检查；只有发现新版本才回调，失败不打扰用户。 */
    fun autoCheck(onAvailable: (UpdateInfo) -> Unit) {
        if (!UpdateStore.shouldAutoCheck(appContext)) return
        if (checkJob?.isActive == true) return
        checkJob = scope.launch {
            val result = fetchAndCompare()
            if (result is UpdateCheckResult.Available) onAvailable(result.info)
        }
    }

    /** 用户主动检查：所有结果都回调，包括失败。 */
    fun check(onResult: (UpdateCheckResult) -> Unit) {
        checkJob?.cancel()
        checkJob = scope.launch { onResult(fetchAndCompare()) }
    }

    fun download(
        info: UpdateInfo,
        onProgress: suspend (downloaded: Long, total: Long) -> Unit,
        onSuccess: (File) -> Unit,
        onError: (String) -> Unit,
    ) {
        downloadJob?.cancel()
        downloadJob = scope.launch {
            try {
                onSuccess(downloader.download(info, onProgress))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                onError(error.message ?: "下载失败，请稍后重试")
            }
        }
    }

    fun cancelCheck() {
        checkJob?.cancel()
    }

    fun cancelDownload() {
        downloadJob?.cancel()
    }

    fun cancel() {
        checkJob?.cancel()
        downloadJob?.cancel()
        scope.cancel()
    }

    private suspend fun fetchAndCompare(): UpdateCheckResult {
        UpdateStore.markAttempt(appContext)
        val fetched = try {
            withContext(Dispatchers.IO) { checker.fetchLatest() }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            UpdateFetchResult.Failure("检查更新失败，请稍后重试")
        }
        UpdateStore.markResult(appContext, fetched is UpdateFetchResult.Success)
        return when (fetched) {
            is UpdateFetchResult.Failure -> UpdateCheckResult.Failed(fetched.message)
            is UpdateFetchResult.Success -> {
                val info = fetched.info
                UpdateStore.recordLatest(appContext, info)
                val currentName = AppVersion.name(appContext)
                if (info.versionCode > AppVersion.code(appContext)) {
                    UpdateCheckResult.Available(info, currentName)
                } else {
                    UpdateCheckResult.UpToDate(currentName, info.versionName)
                }
            }
        }
    }
}
