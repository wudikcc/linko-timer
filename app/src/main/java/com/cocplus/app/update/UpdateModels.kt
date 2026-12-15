package com.cocplus.app.update

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val tagName: String,
    val releaseNotes: String,
    val pageUrl: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String,
)

sealed class UpdateFetchResult {
    data class Success(val info: UpdateInfo) : UpdateFetchResult()
    data class Failure(val message: String) : UpdateFetchResult()
}

sealed class UpdateCheckResult {
    data class Available(
        val info: UpdateInfo,
        val currentVersionName: String,
    ) : UpdateCheckResult()

    data class UpToDate(
        val currentVersionName: String,
        val latestVersionName: String,
    ) : UpdateCheckResult()

    data class Failed(val message: String) : UpdateCheckResult()
}

class UpdateException(message: String) : Exception(message)
