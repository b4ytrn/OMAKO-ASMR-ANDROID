package com.omako.asmr

import com.omako.asmr.core.update.AppUpdateManager
import com.omako.asmr.core.update.GitHubReleaseDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateManagerTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Test
    fun parseGitHubNightlyReleaseAndCompareCommitSha() {
        val raw = """
            {
              "tag_name": "nightly",
              "name": "OMAKO-ASMR Android Nightly Build",
              "published_at": "2026-12-17T10:00:00Z",
              "body": "Automated Android APK build (`OMAKO-ASMR-Android.apk`).\n\n- **Commit:** `e364e2e99887766554433221100`\n- **Branch:** `main`",
              "assets": [
                {
                  "name": "OMAKO-ASMR-Android.apk",
                  "size": 45123456,
                  "browser_download_url": "https://github.com/b4ytrn/OMAKO-ASMR-ANDROID/releases/download/nightly/OMAKO-ASMR-Android.apk"
                }
              ]
            }
        """.trimIndent()

        val dto = json.decodeFromString<GitHubReleaseDto>(raw)

        val sameCommitInfo = AppUpdateManager.parseUpdateInfo(dto, "nightly-e364e2e")
        assertNotNull(sameCommitInfo)
        assertFalse(sameCommitInfo!!.isUpdateAvailable)
        assertEquals("e364e2e99887766554433221100", sameCommitInfo.remoteCommitSha)

        val olderCommitInfo = AppUpdateManager.parseUpdateInfo(dto, "nightly-52a6975")
        assertNotNull(olderCommitInfo)
        assertTrue(olderCommitInfo!!.isUpdateAvailable)

        val devInfo = AppUpdateManager.parseUpdateInfo(dto, "1.0.0-dev")
        assertNotNull(devInfo)
        assertTrue(devInfo!!.isUpdateAvailable)
    }
}
