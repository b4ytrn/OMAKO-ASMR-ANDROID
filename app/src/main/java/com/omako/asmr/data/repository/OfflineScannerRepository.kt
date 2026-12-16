package com.omako.asmr.data.repository

import android.content.Context
import android.net.Uri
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class OfflineWorkBundle(
    val work: WorkItem,
    val tree: List<WorkTrackNode>,
    val audioTracks: List<WorkTrackNode>,
    val folderPathOrUri: String,
    val savedRelPaths: Set<String>
)

private data class ScannedFileEntry(
    val name: String,
    val relPath: String,
    val uri: Uri,
    val sizeBytes: Long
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

    private val rjRegex = Regex("\\[(RJ\\d{6,8})\\]\\s*(.*)", RegexOption.IGNORE_CASE)

    suspend fun rescan(): List<OfflineWorkBundle> = withContext(Dispatchers.IO) {
        val cfg = configRepository.current()
        val bundles = if (cfg.downloadsTreeUri.isNotBlank()) {
            scanSafTree(cfg.downloadsTreeUri)
        } else {
            scanLocalDirectory(storagePathResolver.getDefaultDownloadsRoot())
        }

        val sorted = bundles.sortedByDescending { it.work.id }
        _offlineWorks.value = sorted
        _bundlesById.value = sorted.associateBy { it.work.id }
        _savedWorkIds.value = sorted.map { it.work.id }.toSet()
        sorted
    }

    fun getBundle(workId: Long): OfflineWorkBundle? = _bundlesById.value[workId]

    fun isSaved(workId: Long): Boolean = _savedWorkIds.value.contains(workId)

    fun findLocalAudioUri(workId: Long, relPath: String): Pair<Uri, Uri?>? {
        val bundle = _bundlesById.value[workId] ?: return null
        val match = bundle.audioTracks.firstOrNull {
            it.relPath.equals(relPath, ignoreCase = true) ||
                it.title.equals(relPath.substringAfterLast('/'), ignoreCase = true)
        } ?: return null
        val audioUri = match.localUri?.let { Uri.parse(it) } ?: return null
        val subUri = (match.pairedLocalSubtitleUri ?: match.pairedSubtitleNode?.localUri)?.let { Uri.parse(it) }
        return audioUri to subUri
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
        rescan()
        deleted
    }

    private fun scanLocalDirectory(root: File): List<OfflineWorkBundle> {
        if (!root.exists() || !root.isDirectory) return emptyList()
        val dirs = root.listFiles()?.filter { it.isDirectory } ?: return emptyList()
        return dirs.mapNotNull { workDir ->
            val files = mutableListOf<ScannedFileEntry>()
            var metadataText: String? = null
            var coverUri: Uri? = null

            workDir.walkTopDown().forEach { f ->
                if (!f.isFile || f.name.endsWith(".part") || f.name.endsWith(".tmp")) return@forEach
                val rel = f.relativeTo(workDir).invariantSeparatorsPath
                when {
                    f.name.equals("metadata.json", ignoreCase = true) -> {
                        metadataText = runCatching { f.readText() }.getOrNull()
                    }
                    f.name.equals("cover.jpg", ignoreCase = true) -> {
                        coverUri = Uri.fromFile(f)
                    }
                    SubtitlePairing.isAudioFile(f.name) ||
                        SubtitlePairing.isImageFile(f.name) ||
                        SubtitlePairing.isSubtitleFile(f.name) ||
                        SubtitlePairing.isTextFile(f.name) -> {
                        files.add(ScannedFileEntry(f.name, rel, Uri.fromFile(f), f.length()))
                    }
                }
            }

            if (files.none { SubtitlePairing.isAudioFile(it.name) || SubtitlePairing.isImageFile(it.name) }) {
                return@mapNotNull null
            }

            buildBundle(
                folderName = workDir.name,
                folderPathOrUri = workDir.absolutePath,
                metadataText = metadataText,
                coverUri = coverUri,
                entries = files
            )
        }
    }

    private fun scanSafTree(treeUriStr: String): List<OfflineWorkBundle> {
        val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: return emptyList()
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return emptyList()
        return root.listFiles().filter { it.isDirectory }.mapNotNull { workDir ->
            val files = mutableListOf<ScannedFileEntry>()
            var metadataText: String? = null
            var coverUri: Uri? = null

            fun walk(dir: DocumentFile, prefix: String) {
                for (child in dir.listFiles()) {
                    val name = child.name ?: continue
                    val rel = if (prefix.isEmpty()) name else "$prefix/$name"
                    if (child.isDirectory) {
                        walk(child, rel)
                    } else if (!name.endsWith(".part") && !name.endsWith(".tmp")) {
                        when {
                            name.equals("metadata.json", ignoreCase = true) -> {
                                metadataText = runCatching {
                                    context.contentResolver.openInputStream(child.uri)?.bufferedReader()?.use { it.readText() }
                                }.getOrNull()
                            }
                            name.equals("cover.jpg", ignoreCase = true) -> {
                                coverUri = child.uri
                            }
                            SubtitlePairing.isAudioFile(name) ||
                                SubtitlePairing.isImageFile(name) ||
                                SubtitlePairing.isSubtitleFile(name) ||
                                SubtitlePairing.isTextFile(name) -> {
                                files.add(ScannedFileEntry(name, rel, child.uri, child.length()))
                            }
                        }
                    }
                }
            }

            walk(workDir, "")
            if (files.none { SubtitlePairing.isAudioFile(it.name) || SubtitlePairing.isImageFile(it.name) }) {
                return@mapNotNull null
            }

            buildBundle(
                folderName = workDir.name ?: "Work",
                folderPathOrUri = workDir.uri.toString(),
                metadataText = metadataText,
                coverUri = coverUri,
                entries = files
            )
        }
    }

    private fun buildBundle(
        folderName: String,
        folderPathOrUri: String,
        metadataText: String?,
        coverUri: Uri?,
        entries: List<ScannedFileEntry>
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

        val leafNodes = entries.map { entry ->
            val type = when {
                SubtitlePairing.isAudioFile(entry.name) -> TrackNodeType.AUDIO
                SubtitlePairing.isImageFile(entry.name) -> TrackNodeType.IMAGE
                SubtitlePairing.isTextFile(entry.name) -> TrackNodeType.TEXT
                else -> TrackNodeType.OTHER
            }
            val duration = if (type == TrackNodeType.AUDIO) {
                durationReader.readDurationSeconds(entry.uri)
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
            savedRelPaths = savedRelPaths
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
