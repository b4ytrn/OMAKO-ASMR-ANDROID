package com.omako.asmr.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.storage.FilenameSanitizer
import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkMetadataJson
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.LocalAudioDurationReader
import com.omako.asmr.domain.parser.SubtitlePairing
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class OfflineWorkBundle(
    val work: WorkItem,
    val tree: List<WorkTrackNode>,
    val audioTracks: List<WorkTrackNode>,
    val folderPathOrUri: String,
    val savedRelPaths: Set<String>,
    val lastModifiedMs: Long = 0L
)

data class LocalTrackResolution(
    val audioUri: Uri,
    val subtitleUri: Uri?,
    val translatedSubtitlesByLang: Map<String, Uri> = emptyMap()
)

@Serializable
private data class OfflineIndexSnapshot(
    val version: Int = 1,
    val rootKey: String = "",
    val bundles: List<OfflineWorkBundle> = emptyList()
)

private data class ScannedFileEntry(
    val name: String,
    val relPath: String,
    val uri: Uri,
    val sizeBytes: Long,
    val lastModifiedMs: Long = 0L
)

private data class SafChildEntry(
    val documentId: String,
    val name: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

@Singleton
class OfflineScannerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val configRepository: ConfigRepository,
    private val storagePathResolver: StoragePathResolver,
    private val durationReader: LocalAudioDurationReader,
    private val json: Json
) {
    private val _offlineWorks = MutableStateFlow<List<OfflineWorkBundle>>(emptyList())
    val offlineWorks: StateFlow<List<OfflineWorkBundle>> = _offlineWorks.asStateFlow()

    private val _savedWorkIds = MutableStateFlow<Set<Long>>(emptySet())
    val savedWorkIds: StateFlow<Set<Long>> = _savedWorkIds.asStateFlow()

    private val _bundlesById = MutableStateFlow<Map<Long, OfflineWorkBundle>>(emptyMap())
    val bundlesById: StateFlow<Map<Long, OfflineWorkBundle>> = _bundlesById.asStateFlow()

    private val scanMutex = Mutex()
    private val rjRegex = Regex("\\[(RJ\\d{6,8})\\]\\s*(.*)", RegexOption.IGNORE_CASE)
    private var loadedCacheRootKey: String? = null

    /**
     * Scans the offline library. Uses persistent disk index cache + incremental folder fingerprints
     * and skips reading MediaMetadataRetriever audio durations during bulk scans for fast startup.
     */
    suspend fun rescan(forceFull: Boolean = false): List<OfflineWorkBundle> = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val cfg = configRepository.current()
            val rootKey = cfg.downloadsTreeUri.ifBlank { "default" }
            ensureCacheLoaded(rootKey)

            val prevMap = if (loadedCacheRootKey == rootKey) _bundlesById.value else emptyMap()
            val bundles = if (cfg.downloadsTreeUri.isNotBlank()) {
                scanSafTree(cfg.downloadsTreeUri, prevMap, forceFull = forceFull)
            } else {
                scanLocalDirectory(storagePathResolver.getDefaultDownloadsRoot(), prevMap, forceFull = forceFull)
            }

            val sorted = bundles.sortedByDescending { it.work.id }
            publishAndSaveSnapshot(rootKey, sorted)
            sorted
        }
    }

    /**
     * Single-work rescan to pick up externally edited or newly added `.lrc` / media files
     * and lazily resolve audio durations for this work without scanning the entire Downloads folder.
     */
    suspend fun rescanWork(workId: Long): OfflineWorkBundle? = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val cfg = configRepository.current()
            val rootKey = cfg.downloadsTreeUri.ifBlank { "default" }
            ensureCacheLoaded(rootKey)
            val prev = _bundlesById.value[workId]

            val updated: OfflineWorkBundle? = if (cfg.downloadsTreeUri.isNotBlank()) {
                val treeUri = runCatching { Uri.parse(cfg.downloadsTreeUri) }.getOrNull()
                val rootDocId = treeUri?.let { runCatching { DocumentsContract.getTreeDocumentId(it) }.getOrNull() }
                if (treeUri != null && rootDocId != null) {
                    val match = querySafChildren(treeUri, rootDocId).firstOrNull { child ->
                        child.isDirectory && (
                            (prev != null && DocumentsContract.buildDocumentUriUsingTree(treeUri, child.documentId).toString() == prev.folderPathOrUri) ||
                                folderMatchesWorkId(child.name, workId)
                            )
                    }
                    match?.let {
                        scanSafWorkDir(
                            treeUri = treeUri,
                            workDirDocId = it.documentId,
                            workDirName = it.name,
                            dirLastModifiedMs = it.lastModifiedMs,
                            previousBundle = prev,
                            readDurations = true
                        )
                    }
                } else null
            } else {
                val root = storagePathResolver.getDefaultDownloadsRoot()
                val workDir = prev?.folderPathOrUri
                    ?.takeIf { !it.startsWith("content://") }
                    ?.let { File(it) }
                    ?.takeIf { it.exists() && it.isDirectory }
                    ?: root.listFiles()?.firstOrNull { it.isDirectory && folderMatchesWorkId(it.name, workId) }
                workDir?.let {
                    scanLocalWorkDir(
                        workDir = it,
                        previousBundle = prev,
                        readDurations = true,
                        forceFull = true
                    )
                }
            }

            if (updated != null) {
                val nextMap = _bundlesById.value.toMutableMap().apply { put(updated.work.id, updated) }
                publishAndSaveSnapshot(rootKey, nextMap.values.sortedByDescending { it.work.id })
            } else if (prev != null) {
                val nextMap = _bundlesById.value.toMutableMap().apply { remove(workId) }
                publishAndSaveSnapshot(rootKey, nextMap.values.sortedByDescending { it.work.id })
            }
            updated
        }
    }

    fun getBundle(workId: Long): OfflineWorkBundle? = _bundlesById.value[workId]

    fun isSaved(workId: Long): Boolean = _savedWorkIds.value.contains(workId)

    fun findLocalAudioResolution(workId: Long, relPath: String): LocalTrackResolution? {
        val bundle = _bundlesById.value[workId] ?: return null
        val normalizedRel = relPath.replace('\\', '/').trim('/')
        val sanitizedRel = FilenameSanitizer.sanitizeRelPathSegments(normalizedRel).joinToString("/")
        val rawTitle = normalizedRel.substringAfterLast('/')
        val sanitizedTitle = sanitizedRel.substringAfterLast('/')

        val match = bundle.audioTracks.firstOrNull {
            it.relPath.equals(normalizedRel, ignoreCase = true) ||
                it.relPath.equals(sanitizedRel, ignoreCase = true)
        } ?: bundle.audioTracks.firstOrNull {
            it.title.equals(rawTitle, ignoreCase = true) ||
                it.title.equals(sanitizedTitle, ignoreCase = true)
        } ?: return null

        val audioUri = match.localUri?.let { Uri.parse(it) } ?: return null
        val subUri = (match.pairedLocalSubtitleUri ?: match.pairedSubtitleNode?.localUri)?.let { Uri.parse(it) }
        val byLang = match.pairedLocalSubtitlesByLang.mapValues { Uri.parse(it.value) }
        return LocalTrackResolution(
            audioUri = audioUri,
            subtitleUri = subUri,
            translatedSubtitlesByLang = byLang
        )
    }

    fun findLocalAudioUri(workId: Long, relPath: String): Pair<Uri, Uri?>? {
        val res = findLocalAudioResolution(workId, relPath) ?: return null
        return res.audioUri to res.subtitleUri
    }

    suspend fun deleteOfflineWork(workId: Long): Boolean = withContext(Dispatchers.IO) {
        val bundle = _bundlesById.value[workId] ?: return@withContext false
        val target = bundle.folderPathOrUri
        val deleted = if (target.startsWith("content://")) {
            runCatching {
                DocumentFile.fromSingleUri(context, Uri.parse(target))?.delete() ?: false
            }.getOrDefault(false)
        } else {
            File(target).deleteRecursively()
        }
        rescan(forceFull = false)
        deleted
    }

    private fun indexFile(): File = File(storagePathResolver.getCacheRoot(), "offline_index.json")

    private fun ensureCacheLoaded(rootKey: String) {
        if (loadedCacheRootKey == rootKey && _bundlesById.value.isNotEmpty()) return
        if (loadedCacheRootKey != null && loadedCacheRootKey != rootKey) {
            _offlineWorks.value = emptyList()
            _bundlesById.value = emptyMap()
            _savedWorkIds.value = emptySet()
        }
        loadedCacheRootKey = rootKey
        val file = indexFile()
        if (!file.exists()) return
        val snapshot = runCatching {
            json.decodeFromString<OfflineIndexSnapshot>(file.readText(Charsets.UTF_8))
        }.getOrNull() ?: return
        if (snapshot.version != 1 || snapshot.rootKey != rootKey) return
        val sorted = snapshot.bundles.sortedByDescending { it.work.id }
        _offlineWorks.value = sorted
        _bundlesById.value = sorted.associateBy { it.work.id }
        _savedWorkIds.value = sorted.map { it.work.id }.toSet()
    }

    private fun publishAndSaveSnapshot(rootKey: String, sorted: List<OfflineWorkBundle>) {
        loadedCacheRootKey = rootKey
        _offlineWorks.value = sorted
        _bundlesById.value = sorted.associateBy { it.work.id }
        _savedWorkIds.value = sorted.map { it.work.id }.toSet()
        runCatching {
            val file = indexFile()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            val encoded = json.encodeToString(
                OfflineIndexSnapshot(version = 1, rootKey = rootKey, bundles = sorted)
            )
            tmp.writeText(encoded, Charsets.UTF_8)
            if (file.exists()) file.delete()
            if (!tmp.renameTo(file)) {
                file.writeText(encoded, Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    private fun folderMatchesWorkId(folderName: String?, workId: Long): Boolean {
        if (folderName.isNullOrBlank()) return false
        val match = rjRegex.find(folderName) ?: return false
        val digits = match.groupValues[1].removePrefix("RJ").removePrefix("rj").toLongOrNull()
        return digits == workId
    }

    private suspend fun scanLocalDirectory(
        root: File,
        prevMap: Map<Long, OfflineWorkBundle>,
        forceFull: Boolean
    ): List<OfflineWorkBundle> {
        if (!root.exists() || !root.isDirectory) return emptyList()
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        val prevByPath = prevMap.values.associateBy { it.folderPathOrUri }
        val semaphore = Semaphore(4)

        return coroutineScope {
            dirs.map { workDir ->
                async {
                    semaphore.withPermit {
                        val prev = prevByPath[workDir.absolutePath]
                            ?: prevMap.values.firstOrNull { folderMatchesWorkId(workDir.name, it.work.id) }
                        scanLocalWorkDir(
                            workDir = workDir,
                            previousBundle = prev,
                            readDurations = false,
                            forceFull = forceFull
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun scanLocalWorkDir(
        workDir: File,
        previousBundle: OfflineWorkBundle?,
        readDurations: Boolean,
        forceFull: Boolean
    ): OfflineWorkBundle? {
        val files = mutableListOf<ScannedFileEntry>()
        var metadataFile: File? = null
        var coverUri: Uri? = null
        var fingerprint = workDir.lastModified()

        workDir.walkTopDown().forEach { f ->
            if (!f.isFile || f.name.endsWith(".part") || f.name.endsWith(".tmp")) return@forEach
            val rel = f.relativeTo(workDir).invariantSeparatorsPath
            val mod = f.lastModified()
            val len = f.length()
            fingerprint = fingerprint * 31L + rel.hashCode() + len + mod
            when {
                f.name.equals("metadata.json", ignoreCase = true) -> {
                    metadataFile = f
                }
                f.name.equals("cover.jpg", ignoreCase = true) -> {
                    coverUri = Uri.fromFile(f)
                }
                SubtitlePairing.isAudioFile(f.name) ||
                    SubtitlePairing.isImageFile(f.name) ||
                    SubtitlePairing.isSubtitleFile(f.name) ||
                    SubtitlePairing.isTextFile(f.name) -> {
                    files.add(ScannedFileEntry(f.name, rel, Uri.fromFile(f), len, mod))
                }
            }
        }

        if (files.none { SubtitlePairing.isAudioFile(it.name) || SubtitlePairing.isImageFile(it.name) }) {
            return null
        }

        if (!forceFull && !readDurations && previousBundle != null && previousBundle.lastModifiedMs == fingerprint) {
            return previousBundle
        }

        val metadataText = metadataFile?.let { runCatching { it.readText() }.getOrNull() }
        return buildBundle(
            folderName = workDir.name,
            folderPathOrUri = workDir.absolutePath,
            metadataText = metadataText,
            coverUri = coverUri,
            entries = files,
            previousBundle = previousBundle,
            readDurations = readDurations,
            fingerprint = fingerprint
        )
    }

    private suspend fun scanSafTree(
        treeUriStr: String,
        prevMap: Map<Long, OfflineWorkBundle>,
        forceFull: Boolean
    ): List<OfflineWorkBundle> {
        val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return emptyList()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return emptyList()
        val topChildren = querySafChildren(treeUri, rootDocId).filter { it.isDirectory }
        val prevByPath = prevMap.values.associateBy { it.folderPathOrUri }
        val semaphore = Semaphore(4)

        return coroutineScope {
            topChildren.map { workEntry ->
                async {
                    semaphore.withPermit {
                        val dirUriStr = DocumentsContract.buildDocumentUriUsingTree(treeUri, workEntry.documentId).toString()
                        val prev = prevByPath[dirUriStr]
                            ?: prevMap.values.firstOrNull { folderMatchesWorkId(workEntry.name, it.work.id) }

                        if (!forceFull && prev != null && workEntry.lastModifiedMs > 0L && prev.lastModifiedMs == workEntry.lastModifiedMs) {
                            prev
                        } else {
                            scanSafWorkDir(
                                treeUri = treeUri,
                                workDirDocId = workEntry.documentId,
                                workDirName = workEntry.name,
                                dirLastModifiedMs = workEntry.lastModifiedMs,
                                previousBundle = prev,
                                readDurations = false
                            )
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }
    }

    private fun scanSafWorkDir(
        treeUri: Uri,
        workDirDocId: String,
        workDirName: String,
        dirLastModifiedMs: Long,
        previousBundle: OfflineWorkBundle?,
        readDurations: Boolean
    ): OfflineWorkBundle? {
        val files = mutableListOf<ScannedFileEntry>()
        var metadataUri: Uri? = null
        var coverUri: Uri? = null

        fun walk(dirDocId: String, prefix: String) {
            for (child in querySafChildren(treeUri, dirDocId)) {
                val rel = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                if (child.isDirectory) {
                    walk(child.documentId, rel)
                } else if (!child.name.endsWith(".part") && !child.name.endsWith(".tmp")) {
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, child.documentId)
                    when {
                        child.name.equals("metadata.json", ignoreCase = true) -> {
                            metadataUri = childUri
                        }
                        child.name.equals("cover.jpg", ignoreCase = true) -> {
                            coverUri = childUri
                        }
                        SubtitlePairing.isAudioFile(child.name) ||
                            SubtitlePairing.isImageFile(child.name) ||
                            SubtitlePairing.isSubtitleFile(child.name) ||
                            SubtitlePairing.isTextFile(child.name) -> {
                            files.add(ScannedFileEntry(child.name, rel, childUri, child.sizeBytes, child.lastModifiedMs))
                        }
                    }
                }
            }
        }

        walk(workDirDocId, "")
        if (files.none { SubtitlePairing.isAudioFile(it.name) || SubtitlePairing.isImageFile(it.name) }) {
            return null
        }

        val metadataText = metadataUri?.let { uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
        }
        val workDirUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, workDirDocId)
        return buildBundle(
            folderName = workDirName,
            folderPathOrUri = workDirUri.toString(),
            metadataText = metadataText,
            coverUri = coverUri,
            entries = files,
            previousBundle = previousBundle,
            readDurations = readDurations,
            fingerprint = dirLastModifiedMs
        )
    }

    /**
     * Queries direct children of a SAF directory via a single ContentResolver cursor instead of
     * DocumentFile.listFiles(), which avoids repeated IPC roundtrips per file property.
     */
    private fun querySafChildren(treeUri: Uri, parentDocId: String): List<SafChildEntry> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        return runCatching {
            val out = mutableListOf<SafChildEntry>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = if (idIdx >= 0) cursor.getString(idIdx) else null
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) else null
                    if (docId.isNullOrBlank() || name.isNullOrBlank()) continue
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else null
                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val mod = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    out.add(
                        SafChildEntry(
                            documentId = docId,
                            name = name,
                            isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                            sizeBytes = size,
                            lastModifiedMs = mod
                        )
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun buildBundle(
        folderName: String,
        folderPathOrUri: String,
        metadataText: String?,
        coverUri: Uri?,
        entries: List<ScannedFileEntry>,
        previousBundle: OfflineWorkBundle? = null,
        readDurations: Boolean = false,
        fingerprint: Long = 0L
    ): OfflineWorkBundle {
        val meta = metadataText?.let {
            runCatching { json.decodeFromString<WorkMetadataJson>(it) }.getOrNull()
        }

        val rjMatch = rjRegex.find(folderName)
        val parsedRj = meta?.source_id ?: rjMatch?.groupValues?.getOrNull(1)?.uppercase()
        val parsedId = meta?.id
            ?: parsedRj?.removePrefix("RJ")?.toLongOrNull()
            ?: folderName.hashCode().toLong().let { if (it < 0) -it else it }
        val rjCode = parsedRj ?: FilenameSanitizer.formatRjCode(parsedId)
        val title = meta?.title?.takeIf { it.isNotBlank() }
            ?: rjMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }
            ?: folderName

        val coverUrlStr = coverUri?.toString()
            ?: entries.firstOrNull { SubtitlePairing.isImageFile(it.name) }?.uri?.toString()
            ?: ""

        val prevAudioByRelPath = previousBundle?.audioTracks?.associateBy { it.relPath }.orEmpty()

        val leafNodes = entries.map { entry ->
            val type = when {
                SubtitlePairing.isAudioFile(entry.name) -> TrackNodeType.AUDIO
                SubtitlePairing.isImageFile(entry.name) -> TrackNodeType.IMAGE
                SubtitlePairing.isTextFile(entry.name) -> TrackNodeType.TEXT
                else -> TrackNodeType.OTHER
            }
            val duration = if (type == TrackNodeType.AUDIO) {
                val cachedPrev = prevAudioByRelPath[entry.relPath]
                if (cachedPrev != null && cachedPrev.sizeBytes == entry.sizeBytes && cachedPrev.durationSec > 0.0) {
                    cachedPrev.durationSec
                } else if (readDurations) {
                    durationReader.readDurationSeconds(entry.uri)
                } else {
                    0.0
                }
            } else {
                0.0
            }
            WorkTrackNode(
                id = "offline:${parsedId}:${entry.relPath}",
                title = entry.name,
                type = type,
                relPath = entry.relPath,
                sizeBytes = entry.sizeBytes,
                durationSec = duration,
                streamUrl = entry.uri.toString(),
                localUri = entry.uri.toString()
            )
        }

        val hierarchicalTree = SubtitlePairing.pairSubtitles(buildHierarchy(leafNodes))
        val audioTracks = WorkDetailRepository.flattenAudios(hierarchicalTree).map { audio ->
            audio.copy(pairedLocalSubtitleUri = audio.pairedSubtitleNode?.localUri)
        }
        val hasSubs = audioTracks.any { it.hasSubtitle } || entries.any { SubtitlePairing.isSubtitleFile(it.name) }

        val work = WorkItem(
            id = parsedId,
            rjCode = rjCode,
            title = title,
            circleId = meta?.circle_id ?: 0L,
            circleName = meta?.circle_name.orEmpty(),
            releaseDate = meta?.release.orEmpty(),
            rating = meta?.rate_average_2dp ?: 0.0,
            hasSubtitle = meta?.has_subtitle ?: hasSubs,
            description = meta?.description.orEmpty(),
            mainCoverUrl = coverUrlStr,
            samCoverUrl = coverUrlStr,
            vas = meta?.vas.orEmpty(),
            tags = meta?.tags.orEmpty(),
            isOffline = true,
            localFolderUri = folderPathOrUri
        )

        val savedRelPaths = entries.map { it.relPath }.toSet()
        return OfflineWorkBundle(
            work = work,
            tree = hierarchicalTree,
            audioTracks = audioTracks,
            folderPathOrUri = folderPathOrUri,
            savedRelPaths = savedRelPaths,
            lastModifiedMs = fingerprint
        )
    }

    companion object {
        fun buildHierarchy(leaves: List<WorkTrackNode>): List<WorkTrackNode> {
            class FolderBuilder(val name: String, val relPath: String) {
                val folders = linkedMapOf<String, FolderBuilder>()
                val files = mutableListOf<WorkTrackNode>()

                fun toNodes(): List<WorkTrackNode> {
                    val folderNodes = folders.values
                        .sortedBy { it.name.lowercase() }
                        .map { child ->
                            WorkTrackNode(
                                id = "dir:${child.relPath}",
                                title = child.name,
                                type = TrackNodeType.FOLDER,
                                relPath = child.relPath,
                                children = child.toNodes()
                            )
                        }
                    val fileNodes = files.sortedBy { it.title.lowercase() }
                    return folderNodes + fileNodes
                }
            }

            val root = FolderBuilder("", "")
            for (leaf in leaves) {
                val segments = leaf.relPath.replace('\\', '/').split('/').filter { it.isNotEmpty() }
                if (segments.size <= 1) {
                    root.files.add(leaf)
                } else {
                    var current = root
                    var pathAcc = ""
                    for (i in 0 until segments.size - 1) {
                        val seg = segments[i]
                        pathAcc = if (pathAcc.isEmpty()) seg else "$pathAcc/$seg"
                        current = current.folders.getOrPut(seg) { FolderBuilder(seg, pathAcc) }
                    }
                    current.files.add(leaf)
                }
            }
            return root.toNodes()
        }
    }
}
