package com.omako.asmr.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.storage.FilenameSanitizer
import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.data.local.DownloadTaskDao
import com.omako.asmr.data.local.DownloadTaskEntity
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.domain.model.DownloadStatus
import com.omako.asmr.domain.parser.LrcVttSrtParser
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Named

@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted private val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val dao: DownloadTaskDao,
    private val coordinator: DownloadQueueCoordinator,
    private val configRepository: ConfigRepository,
    private val storagePathResolver: StoragePathResolver,
    private val offlineScannerRepository: OfflineScannerRepository,
    private val translatorClient: GoogleTranslatorClient,
    @Named("kikoeruOkHttp") private val httpClient: OkHttpClient
) : CoroutineWorker(appContext, workerParams) {

    private val preparedWorkMetadata = ConcurrentHashMap.newKeySet<Long>()

    companion object {
        private const val CHANNEL_ID = "omako_downloads"
        private const val NOTIF_ID = 4102
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        ensureNotificationChannel()
        setForeground(createForegroundInfo("Preparing downloads..."))

        // Recover tasks left in DOWNLOADING state if the previous worker/process was killed mid-transfer
        dao.getAll()
            .filter { it.status == DownloadStatus.DOWNLOADING.name }
            .forEach { dao.updateStatus(it.id, DownloadStatus.QUEUED.name) }

        val cfg = configRepository.current()
        val concurrency = cfg.parallelDownloads.coerceIn(1, 6)
        val semaphore = Semaphore(concurrency)

        while (true) {
            val queued = dao.getAll().filter { it.status == DownloadStatus.QUEUED.name }
            if (queued.isEmpty()) break

            coroutineScope {
                queued.map { task ->
                    async {
                        semaphore.withPermit {
                            processSingleTask(task)
                        }
                    }
                }.awaitAll()
            }
        }

        offlineScannerRepository.rescan()
        Result.success()
    }

    private suspend fun processSingleTask(initialTask: DownloadTaskEntity) {
        val latest = dao.getById(initialTask.id) ?: return
        if (latest.status != DownloadStatus.QUEUED.name) return

        val cfg = configRepository.current()
        val workFolderName = FilenameSanitizer.workFolderName(latest.rjCode, latest.workTitle)
        val relSegments = FilenameSanitizer.sanitizeRelPathSegments(latest.relPath)
        val fileName = relSegments.lastOrNull() ?: FilenameSanitizer.sanitizeName(latest.trackTitle)
        val dirSegments = if (relSegments.size > 1) relSegments.dropLast(1) else emptyList()

        // Ensure metadata.json and cover.jpg exist once per work
        if (preparedWorkMetadata.add(latest.workId)) {
            writeWorkMetadataAndCover(
                treeUri = cfg.downloadsTreeUri,
                workFolderName = workFolderName,
                metadataJson = latest.metadataJson,
                coverUrl = latest.coverUrl
            )
        }

        coordinator.markTaskProgress(
            id = latest.id,
            status = DownloadStatus.DOWNLOADING,
            bytesDone = latest.bytesDone,
            bytesTotal = latest.bytesTotal
        )

        val partDir = File(appContext.cacheDir, "dl_parts/${latest.workId}").apply { mkdirs() }
        val safeHashKey = latest.id.hashCode().toUInt().toString(16)
        val partFile = File(partDir, "$safeHashKey.part")
        var resumePos = if (partFile.exists()) partFile.length() else 0L

        try {
            var response = executeDownloadCall(latest.downloadUrl, resumePos)
            if (response.code == 416 && resumePos > 0L) {
                response.close()
                partFile.delete()
                resumePos = 0L
                response = executeDownloadCall(latest.downloadUrl, 0L)
            }

            response.use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }

                val isPartial = resp.code == 206
                if (!isPartial && resumePos > 0L) {
                    partFile.delete()
                    resumePos = 0L
                }

                val body = resp.body ?: throw IllegalStateException("Empty body")
                val contentLength = body.contentLength()
                val totalBytes = when {
                    isPartial && contentLength > 0L -> resumePos + contentLength
                    contentLength > 0L -> contentLength
                    else -> latest.bytesTotal
                }

                var downloaded = resumePos
                var lastReported = 0L
                val buffer = ByteArray(16 * 1024)

                FileOutputStream(partFile, isPartial).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            val currentDb = dao.getById(latest.id)
                            if (currentDb == null ||
                                currentDb.status == DownloadStatus.PAUSED.name ||
                                currentDb.status == DownloadStatus.CANCELLED.name
                            ) {
                                if (currentDb?.status == DownloadStatus.CANCELLED.name) {
                                    partFile.delete()
                                }
                                return
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read

                            if (downloaded - lastReported >= 64 * 1024 || downloaded == totalBytes) {
                                lastReported = downloaded
                                coordinator.markTaskProgress(
                                    id = latest.id,
                                    status = DownloadStatus.DOWNLOADING,
                                    bytesDone = downloaded,
                                    bytesTotal = totalBytes
                                )
                            }
                        }
                    }
                }

                // Atomically commit finished .part into user Downloads / SAF tree
                val targetOut = storagePathResolver.openOutputStream(
                    treeUriStr = cfg.downloadsTreeUri,
                    workFolderName = workFolderName,
                    relDirSegments = dirSegments,
                    fileName = fileName,
                    mimeType = "application/octet-stream",
                    append = false
                ) ?: throw IllegalStateException("Cannot open destination storage")

                targetOut.use { dest ->
                    partFile.inputStream().use { src ->
                        src.copyTo(dest)
                    }
                }
                partFile.delete()

                // Download & optionally translate paired subtitle
                if (!latest.subtitleUrl.isNullOrBlank() && !latest.subtitleFileName.isNullOrBlank()) {
                    downloadAndTranslateSubtitle(
                        treeUri = cfg.downloadsTreeUri,
                        workFolderName = workFolderName,
                        dirSegments = dirSegments,
                        audioFileName = fileName,
                        subUrl = latest.subtitleUrl,
                        subFileName = latest.subtitleFileName,
                        translateTarget = cfg.subtitleTranslateTarget,
                        sourceKey = "${latest.workId}:${latest.relPath}"
                    )
                }

                val finalTotal = maxOf(totalBytes, downloaded)
                coordinator.markTaskProgress(
                    id = latest.id,
                    status = DownloadStatus.COMPLETED,
                    bytesDone = finalTotal,
                    bytesTotal = finalTotal
                )
            }
        } catch (t: Throwable) {
            val currentDb = dao.getById(latest.id)
            if (currentDb?.status == DownloadStatus.PAUSED.name || currentDb?.status == DownloadStatus.CANCELLED.name) {
                return
            }
            coordinator.markTaskProgress(
                id = latest.id,
                status = DownloadStatus.FAILED,
                bytesDone = if (partFile.exists()) partFile.length() else latest.bytesDone,
                bytesTotal = latest.bytesTotal,
                error = t.localizedMessage ?: "Download error"
            )
        }
    }

    private fun writeWorkMetadataAndCover(
        treeUri: String,
        workFolderName: String,
        metadataJson: String?,
        coverUrl: String?
    ) {
        if (!metadataJson.isNullOrBlank()) {
            runCatching {
                storagePathResolver.openOutputStream(
                    treeUriStr = treeUri,
                    workFolderName = workFolderName,
                    relDirSegments = emptyList(),
                    fileName = "metadata.json",
                    mimeType = "application/json"
                )?.use { out ->
                    out.write(metadataJson.toByteArray(Charsets.UTF_8))
                }
            }
        }

        if (!coverUrl.isNullOrBlank() && coverUrl.startsWith("http")) {
            runCatching {
                val existing = storagePathResolver.findLocalFileUri(treeUri, workFolderName, emptyList(), "cover.jpg")
                if (existing == null) {
                    httpClient.newCall(Request.Builder().url(coverUrl).build()).execute().use { resp ->
                        if (resp.isSuccessful) {
                            resp.body?.byteStream()?.use { input ->
                                storagePathResolver.openOutputStream(
                                    treeUriStr = treeUri,
                                    workFolderName = workFolderName,
                                    relDirSegments = emptyList(),
                                    fileName = "cover.jpg",
                                    mimeType = "image/jpeg"
                                )?.use { out -> input.copyTo(out) }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun executeDownloadCall(url: String, resumePos: Long): okhttp3.Response {
        val builder = Request.Builder().url(url)
        if (resumePos > 0L) {
            builder.header("Range", "bytes=$resumePos-")
        }
        return httpClient.newCall(builder.build()).execute()
    }

    private suspend fun downloadAndTranslateSubtitle(
        treeUri: String,
        workFolderName: String,
        dirSegments: List<String>,
        audioFileName: String,
        subUrl: String,
        subFileName: String,
        translateTarget: String,
        sourceKey: String
    ) {
        val rawText = runCatching {
            httpClient.newCall(Request.Builder().url(subUrl).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.string()
            }
        }.getOrNull() ?: return

        val subExt = subFileName.substringAfterLast('.', "lrc").lowercase()
        val audioStem = audioFileName.substringBeforeLast('.')
        val originalSubName = "$audioStem.$subExt"

        storagePathResolver.openOutputStream(
            treeUriStr = treeUri,
            workFolderName = workFolderName,
            relDirSegments = dirSegments,
            fileName = originalSubName,
            mimeType = "text/plain"
        )?.use { it.write(rawText.toByteArray(Charsets.UTF_8)) }

        if (translateTarget != "off") {
            val doc = LrcVttSrtParser.parse(rawText, subExt)
            if (doc.lines.isNotEmpty()) {
                val translated = translatorClient.translateDocument(
                    doc = doc,
                    targetLang = translateTarget,
                    sourceKey = sourceKey,
                    fromDownloadQueue = true
                )
                val lrcOutput = translated.toLrcString(useTranslated = true)
                val translatedFileName = "$audioStem.$translateTarget.lrc"
                if (treeUri.isBlank()) {
                    var dir = File(storagePathResolver.getDefaultDownloadsRoot(), workFolderName)
                    dirSegments.forEach { dir = File(dir, it) }
                    dir.mkdirs()
                    val tmpFile = File(dir, "$translatedFileName.tmp")
                    val targetFile = File(dir, translatedFileName)
                    tmpFile.writeText(lrcOutput)
                    if (targetFile.exists()) targetFile.delete()
                    if (!tmpFile.renameTo(targetFile)) {
                        tmpFile.copyTo(targetFile, overwrite = true)
                        tmpFile.delete()
                    }
                } else {
                    storagePathResolver.openOutputStream(
                        treeUriStr = treeUri,
                        workFolderName = workFolderName,
                        relDirSegments = dirSegments,
                        fileName = translatedFileName,
                        mimeType = "text/plain"
                    )?.use { it.write(lrcOutput.toByteArray(Charsets.UTF_8)) }
                }
            }
        }
    }

    private fun ensureNotificationChannel() {
        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW
        )
        nm.createNotificationChannel(channel)
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        val notif = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setContentTitle("OMAKO ASMR Downloads")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIF_ID, notif)
        }
    }
}
