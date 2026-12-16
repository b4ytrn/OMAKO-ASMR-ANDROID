package com.omako.asmr.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.data.local.DownloadTaskDao
import com.omako.asmr.data.local.DownloadTaskEntity
import com.omako.asmr.data.remote.dto.toMetadataJson
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.DownloadBatchProgress
import com.omako.asmr.domain.model.DownloadStatus
import com.omako.asmr.domain.model.DownloadTask
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTrackNode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

/**
 * Pure batch progress tracker ensuring total batch bytes never shrink when individual files finish.
 */
class BatchProgressTracker {
    private var batchCompletedBytes: Long = 0L

    @Synchronized
    fun onTaskCompleted(bytesDone: Long, bytesTotal: Long) {
        batchCompletedBytes += max(bytesTotal, bytesDone).coerceAtLeast(0L)
    }

    @Synchronized
    fun getTotalProgress(tasks: List<DownloadTask>): DownloadBatchProgress {
        val pending = tasks.filter {
            it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.PAUSED
        }
        if (pending.isEmpty()) {
            batchCompletedBytes = 0L
            return DownloadBatchProgress(activeCount = 0, doneBytes = 0L, totalBytes = 0L)
        }

        val activeCount = pending.count {
            it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING
        }
        if (activeCount == 0) {
            return DownloadBatchProgress(activeCount = 0, doneBytes = 0L, totalBytes = 0L)
        }

        var pendingDone = 0L
        var pendingTotal = 0L
        for (task in pending) {
            pendingDone += task.bytesDone.coerceAtLeast(0L)
            pendingTotal += max(task.bytesTotal, task.bytesDone).coerceAtLeast(0L)
        }

        return DownloadBatchProgress(
            activeCount = activeCount,
            doneBytes = batchCompletedBytes + pendingDone,
            totalBytes = batchCompletedBytes + pendingTotal
        )
    }

    @Synchronized
    fun reset() {
        batchCompletedBytes = 0L
    }
}

@Singleton
class DownloadQueueCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: DownloadTaskDao,
    private val configRepository: ConfigRepository,
    private val json: Json
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val batchTracker = BatchProgressTracker()

    val tasksFlow: Flow<List<DownloadTask>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    private val _batchProgress = MutableStateFlow(DownloadBatchProgress())
    val batchProgress: StateFlow<DownloadBatchProgress> = _batchProgress.asStateFlow()

    init {
        scope.launch {
            tasksFlow.collectLatest { tasks ->
                _batchProgress.value = batchTracker.getTotalProgress(tasks)
            }
        }
    }

    suspend fun enqueueWork(work: WorkItem, nodes: List<WorkTrackNode>) = mutex.withLock {
        val downloadable = nodes.ifEmpty { emptyList() }.filter {
            (it.type == TrackNodeType.AUDIO || it.type == TrackNodeType.IMAGE) &&
                !it.downloadUrl.isNullOrBlank()
        }
        if (downloadable.isEmpty()) return@withLock

        val metaJson = json.encodeToString(work.toMetadataJson())
        val now = System.currentTimeMillis()
        val entities = downloadable.mapIndexed { idx, node ->
            val taskId = "${work.id}:${node.relPath}"
            DownloadTaskEntity(
                id = taskId,
                workId = work.id,
                rjCode = work.rjCode,
                workTitle = work.title,
                trackTitle = node.title,
                relPath = node.relPath,
                fileType = node.type.name,
                downloadUrl = node.downloadUrl!!,
                subtitleUrl = node.pairedSubtitleNode?.downloadUrl ?: node.pairedSubtitleNode?.streamUrl,
                subtitleFileName = node.pairedSubtitleNode?.title,
                coverUrl = work.mainCoverUrl,
                metadataJson = metaJson,
                status = DownloadStatus.QUEUED.name,
                bytesDone = 0L,
                bytesTotal = node.sizeBytes.coerceAtLeast(0L),
                errorMessage = null,
                createdAt = now + idx
            )
        }
        dao.upsertAll(entities)
        scheduleWorker()
    }

    suspend fun enqueueAllFromTree(work: WorkItem, tree: List<WorkTrackNode>) {
        val downloadable = WorkDetailRepository.flattenDownloadable(tree)
        enqueueWork(work, downloadable)
    }

    suspend fun pauseTask(id: String) = mutex.withLock {
        val cur = dao.getById(id) ?: return@withLock
        if (cur.status == DownloadStatus.QUEUED.name || cur.status == DownloadStatus.DOWNLOADING.name) {
            dao.updateStatus(id, DownloadStatus.PAUSED.name)
        }
    }

    suspend fun retryOrResumeTask(id: String) = mutex.withLock {
        dao.updateStatus(id, DownloadStatus.QUEUED.name)
        scheduleWorker()
    }

    suspend fun cancelTask(id: String) = mutex.withLock {
        dao.updateStatus(id, DownloadStatus.CANCELLED.name)
    }

    suspend fun pauseAll() = mutex.withLock {
        dao.getAll().forEach { task ->
            if (task.status == DownloadStatus.QUEUED.name || task.status == DownloadStatus.DOWNLOADING.name) {
                dao.updateStatus(task.id, DownloadStatus.PAUSED.name)
            }
        }
    }

    suspend fun resumeAll() = mutex.withLock {
        var anyQueued = false
        dao.getAll().forEach { task ->
            if (task.status == DownloadStatus.PAUSED.name || task.status == DownloadStatus.FAILED.name) {
                dao.updateStatus(task.id, DownloadStatus.QUEUED.name)
                anyQueued = true
            }
        }
        if (anyQueued) scheduleWorker()
    }

    suspend fun cancelAll() = mutex.withLock {
        dao.getAll().forEach { task ->
            if (task.status == DownloadStatus.QUEUED.name ||
                task.status == DownloadStatus.DOWNLOADING.name ||
                task.status == DownloadStatus.PAUSED.name
            ) {
                dao.updateStatus(task.id, DownloadStatus.CANCELLED.name)
            }
        }
        batchTracker.reset()
        _batchProgress.value = DownloadBatchProgress()
    }

    suspend fun clearFinished() = mutex.withLock {
        dao.clearFinished()
    }

    suspend fun deleteAll() = mutex.withLock {
        dao.deleteAll()
        batchTracker.reset()
        _batchProgress.value = DownloadBatchProgress()
    }

    internal suspend fun markTaskProgress(
        id: String,
        status: DownloadStatus,
        bytesDone: Long,
        bytesTotal: Long,
        error: String? = null
    ) {
        if (status == DownloadStatus.COMPLETED) {
            batchTracker.onTaskCompleted(bytesDone, bytesTotal)
        }
        dao.updateProgress(id, status.name, bytesDone, bytesTotal, error)
        _batchProgress.value = batchTracker.getTotalProgress(dao.getAll().map { it.toDomain() })
    }

    private fun scheduleWorker() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "omako_download_queue",
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    private fun DownloadTaskEntity.toDomain(): DownloadTask = DownloadTask(
        id = id,
        workId = workId,
        rjCode = rjCode,
        workTitle = workTitle,
        trackTitle = trackTitle,
        relPath = relPath,
        fileType = runCatching { TrackNodeType.valueOf(fileType) }.getOrDefault(TrackNodeType.AUDIO),
        downloadUrl = downloadUrl,
        subtitleUrl = subtitleUrl,
        subtitleFileName = subtitleFileName,
        coverUrl = coverUrl,
        metadataJson = metadataJson,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        bytesDone = bytesDone,
        bytesTotal = bytesTotal,
        errorMessage = errorMessage,
        createdAt = createdAt
    )
}
