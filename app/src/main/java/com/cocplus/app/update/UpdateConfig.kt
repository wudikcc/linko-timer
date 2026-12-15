package com.cocplus.app.update

object UpdateConfig {
    const val REPO_OWNER = "wudikcc"
    const val REPO_NAME = "linko-timer"

    const val API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val RELEASE_PAGE_URL = "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
    const val FIXED_APK_NAME = "linko-timer.apk"

    const val DOWNLOAD_DIR = "update"
    const val APK_MIME = "application/vnd.android.package-archive"

    const val PREF_NAME = "linko_update"
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L

    const val CONNECT_TIMEOUT_MS = 8_000
    const val READ_TIMEOUT_MS = 12_000
    const val USER_AGENT = "LinkoTimer-UpdateChecker"
}
