package com.cocplus.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun parsesLatestReleaseAndPrefersFixedApk() {
        val result = UpdateChecker().parseRelease(
            """
            {
              "tag_name": "v0.3.4",
              "html_url": "https://github.com/wudikcc/linko-timer/releases/tag/v0.3.4",
              "body": "修复若干问题",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "linko-timer-0.3.4.apk",
                  "size": 1024,
                  "browser_download_url": "https://github.com/wudikcc/linko-timer/releases/download/v0.3.4/linko-timer-0.3.4.apk",
                  "digest": "sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
                },
                {
                  "name": "linko-timer.apk",
                  "size": 8192,
                  "browser_download_url": "https://github.com/wudikcc/linko-timer/releases/download/v0.3.4/linko-timer.apk",
                  "digest": "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
                }
              ]
            }
            """.trimIndent(),
        )

        assertTrue(result is UpdateFetchResult.Success)
        val info = (result as UpdateFetchResult.Success).info
        assertEquals("0.3.4", info.versionName)
        assertEquals(3_004, info.versionCode)
        assertEquals(8_192, info.apkSize)
        assertEquals(
            "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
            info.sha256,
        )
        assertEquals("修复若干问题", info.releaseNotes)
    }

    @Test
    fun rejectsReleaseWithoutDigest() {
        val result = UpdateChecker().parseRelease(
            """
            {
              "tag_name": "v0.3.4",
              "html_url": "https://github.com/wudikcc/linko-timer/releases/tag/v0.3.4",
              "assets": [
                {
                  "name": "linko-timer.apk",
                  "size": 8192,
                  "browser_download_url": "https://github.com/wudikcc/linko-timer/releases/download/v0.3.4/linko-timer.apk"
                }
              ]
            }
            """.trimIndent(),
        )

        assertTrue(result is UpdateFetchResult.Failure)
    }

    @Test
    fun rejectsDownloadUrlOutsideGithub() {
        val result = UpdateChecker().parseRelease(
            """
            {
              "tag_name": "v0.3.4",
              "html_url": "https://github.com/wudikcc/linko-timer/releases/tag/v0.3.4",
              "assets": [
                {
                  "name": "linko-timer.apk",
                  "size": 8192,
                  "browser_download_url": "https://example.com/linko-timer.apk",
                  "digest": "sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
                }
              ]
            }
            """.trimIndent(),
        )

        assertTrue(result is UpdateFetchResult.Failure)
    }
}
