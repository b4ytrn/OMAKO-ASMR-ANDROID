package com.omako.asmr.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.omako.asmr.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

@Serializable
data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("updated_at") val updatedAt: String = ""
)

@Serializable
data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

data class AppUpdateInfo(
    val tagName: String,
    val releaseName: String,
    val remoteCommitSha: String?,
    val publishedAt: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val isUpdateAvailable: Boolean
)

@Singleton
class AppUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @Named("plainOkHttp") private val httpClient: OkHttpClient,
    private val json: Json
) {
    companion object {
        const val GITHUB_REPO = "b4ytrn/OMAKO-ASMR-ANDROID"
        private const val NIGHTLY_API_URL =
            "https://api.github.com/repos/$GITHUB_REPO/releases/tags/nightly"
        private val commitRegex = Regex("Commit:\\**\\s*`?([0-9a-fA-F]{7,40})`?")

        fun parseUpdateInfo(
            release: GitHubReleaseDto,
            currentVersionName: String
        ): AppUpdateInfo? {
            val apkAsset = release.assets.firstOrNull {
                it.name.equals("OMAKO-ASMR-Android.apk", ignoreCase = true)
            } ?: release.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true)
            } ?: return null

            val remoteSha = commitRegex.find(release.body)?.groupValues?.getOrNull(1)
            val currentShort = currentVersionName
                .removePrefix("nightly-")
                .trim()
                .lowercase()

            val updateAvailable = when {
                remoteSha.isNullOrBlank() -> true
                currentVersionName == "1.0.0-dev" -> true
                currentShort.length >= 7 && remoteSha.lowercase().startsWith(currentShort) -> false
                else -> true
            }

            return AppUpdateInfo(
                tagName = release.tagName,
                releaseName = release.name.ifBlank { "Nightly Build" },
                remoteCommitSha = remoteSha,
                publishedAt = release.publishedAt.ifBlank { apkAsset.updatedAt },
                apkDownloadUrl = apkAsset.browserDownloadUrl,
                apkSizeBytes = apkAsset.size,
                isUpdateAvailable = updateAvailable
            )
        }
    }

    suspend fun checkForUpdate(): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(NIGHTLY_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "OMAKO-ASMR-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("GitHub API HTTP ${resp.code}")
                }
                val raw = resp.body?.string() ?: throw IllegalStateException("Empty GitHub response")
                val dto = json.decodeFromString<GitHubReleaseDto>(raw)
                parseUpdateInfo(dto, BuildConfig.VERSION_NAME)
                    ?: throw IllegalStateException("No APK asset found in nightly release")
            }
        }
    }

    suspend fun downloadApk(
        downloadUrl: String,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val tmpFile = File(updatesDir, "OMAKO-ASMR-Android.apk.tmp")
            val finalFile = File(updatesDir, "OMAKO-ASMR-Android.apk")
            if (tmpFile.exists()) tmpFile.delete()

            val req = Request.Builder()
                .url(downloadUrl)
                .header("User-Agent", "OMAKO-ASMR-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed: HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty APK body")
                val total = body.contentLength()
                var done = 0L
                val buf = ByteArray(16 * 1024)

                FileOutputStream(tmpFile).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            done += read
                            if (total > 0L) {
                                onProgress((done.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tmpFile.renameTo(finalFile)) {
                tmpFile.copyTo(finalFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(1f)
            finalFile
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun openInstallPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun installApk(apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
