package com.omako.asmr.ui.screens.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.storage.FilenameSanitizer
import com.omako.asmr.core.storage.StoragePathResolver
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.data.repository.OfflineWorkBundle
import com.omako.asmr.data.repository.PlaylistRepository
import com.omako.asmr.data.repository.WorkDetailBundle
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.PlaylistItem
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.LocalAudioDurationReader
import com.omako.asmr.domain.parser.SubtitlePairing
import com.omako.asmr.domain.parser.TagLocalizer
import com.omako.asmr.download.DownloadQueueCoordinator
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.AddToPlaylistDialog
import com.omako.asmr.ui.components.DownloadSelectSheet
import com.omako.asmr.ui.components.PillBadge
import com.omako.asmr.ui.components.SubtitleEditorDialog
import com.omako.asmr.ui.components.TextPreviewDialog
import com.omako.asmr.ui.components.ZoomableImageDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class WorkDetailUiState(
    val work: WorkItem? = null,
    val tree: List<WorkTrackNode> = emptyList(),
    val audioTracks: List<WorkTrackNode> = emptyList(),
    val isOfflineView: Boolean = false,
    val isLoading: Boolean = false,
    val error: String? = null,
    val translateTitle: Boolean = false,
    val translateTree: Boolean = false,
    val translatedMap: Map<String, String> = emptyMap(),
    val flatMode: Boolean = false,
    val filterText: String = "",
    val playlists: List<PlaylistItem> = emptyList(),
    val previewImage: Pair<String, Any>? = null,
    val previewText: Pair<String, String>? = null,
    val editingSubtitle: SubtitleEditTarget? = null,
    val isSavingSubtitle: Boolean = false
)

data class SubtitleEditTarget(
    val workId: Long,
    val node: WorkTrackNode,
    val content: String,
    val extension: String,
    val isSubtitle: Boolean
)

@HiltViewModel
class WorkDetailViewModel @Inject constructor(
    private val workDetailRepository: WorkDetailRepository,
    private val offlineScannerRepository: OfflineScannerRepository,
    private val playlistRepository: PlaylistRepository,
    private val translatorClient: GoogleTranslatorClient,
    private val configRepository: ConfigRepository,
    private val playbackController: PlaybackController,
    private val downloadCoordinator: DownloadQueueCoordinator,
    val storagePathResolver: StoragePathResolver
) : ViewModel() {

    private val _uiState = MutableStateFlow(WorkDetailUiState())
    val uiState: StateFlow<WorkDetailUiState> = _uiState.asStateFlow()

    val configFlow = configRepository.configFlow
    val bundlesByIdFlow = offlineScannerRepository.bundlesById
    private var lastOnlineBundle: WorkDetailBundle? = null

    fun load(workId: Long, preferOffline: Boolean) {
        viewModelScope.launch {
            val cfg = configRepository.current()
            _uiState.update {
                it.copy(
                    isLoading = true,
                    error = null,
                    translateTitle = cfg.translateTitlesDefault,
                    translateTree = cfg.translateTreeDefault
                )
            }

            val offlineBundle = offlineScannerRepository.rescanWork(workId)
                ?: if (preferOffline) {
                    offlineScannerRepository.rescan()
                    offlineScannerRepository.getBundle(workId)
                } else null

            if (preferOffline && offlineBundle != null) {
                lastOnlineBundle = null
                _uiState.update {
                    it.copy(
                        work = offlineBundle.work,
                        tree = offlineBundle.tree,
                        audioTracks = offlineBundle.audioTracks,
                        isOfflineView = true,
                        isLoading = false
                    )
                }
                maybeTranslate()
                return@launch
            }

            runCatching { workDetailRepository.getWorkDetail(workId) }
                .onSuccess { bundle ->
                    lastOnlineBundle = bundle
                    val latestOffline = offlineScannerRepository.rescanWork(workId) ?: offlineBundle
                    val (mergedTree, mergedAudios) = if (latestOffline != null) {
                        mergeLocalFilesIntoOnlineTree(bundle.tree, latestOffline)
                    } else {
                        bundle.tree to bundle.audioTracks
                    }
                    _uiState.update {
                        it.copy(
                            work = bundle.work,
                            tree = mergedTree,
                            audioTracks = mergedAudios,
                            isOfflineView = false,
                            isLoading = false
                        )
                    }
                    maybeTranslate()
                }
                .onFailure { err ->
                    if (offlineBundle != null) {
                        _uiState.update {
                            it.copy(
                                work = offlineBundle.work,
                                tree = offlineBundle.tree,
                                audioTracks = offlineBundle.audioTracks,
                                isOfflineView = true,
                                isLoading = false
                            )
                        }
                        maybeTranslate()
                    } else {
                        _uiState.update {
                            it.copy(isLoading = false, error = err.localizedMessage ?: "Failed to load work")
                        }
                    }
                }
        }
    }

    private fun applyRefreshedOfflineBundle(refreshed: OfflineWorkBundle?, closeSubtitleEditor: Boolean = false) {
        if (refreshed == null) {
            if (closeSubtitleEditor) {
                _uiState.update { it.copy(editingSubtitle = null, isSavingSubtitle = false) }
            }
            return
        }
        val online = lastOnlineBundle
        if (_uiState.value.isOfflineView || online == null) {
            _uiState.update {
                it.copy(
                    work = refreshed.work,
                    tree = refreshed.tree,
                    audioTracks = refreshed.audioTracks,
                    editingSubtitle = if (closeSubtitleEditor) null else it.editingSubtitle,
                    isSavingSubtitle = if (closeSubtitleEditor) false else it.isSavingSubtitle
                )
            }
        } else {
            val (mergedTree, mergedAudios) = mergeLocalFilesIntoOnlineTree(online.tree, refreshed)
            _uiState.update {
                it.copy(
                    tree = mergedTree,
                    audioTracks = mergedAudios,
                    editingSubtitle = if (closeSubtitleEditor) null else it.editingSubtitle,
                    isSavingSubtitle = if (closeSubtitleEditor) false else it.isSavingSubtitle
                )
            }
        }
    }

    fun refreshLocalChanges(workId: Long) {
        if (_uiState.value.work == null) return
        viewModelScope.launch {
            val refreshed = offlineScannerRepository.rescanWork(workId)
            applyRefreshedOfflineBundle(refreshed)
        }
    }

    private fun mergeLocalFilesIntoOnlineTree(
        onlineTree: List<WorkTrackNode>,
        offlineBundle: OfflineWorkBundle
    ): Pair<List<WorkTrackNode>, List<WorkTrackNode>> {
        fun normSanitized(relPath: String): String =
            FilenameSanitizer.sanitizeRelPathSegments(relPath).joinToString("/").lowercase()

        val localLeaves = mutableListOf<WorkTrackNode>()
        fun collectLeaves(nodes: List<WorkTrackNode>) {
            for (n in nodes) {
                if (n.type == TrackNodeType.FOLDER) {
                    collectLeaves(n.children)
                } else {
                    localLeaves.add(n)
                }
            }
        }
        collectLeaves(offlineBundle.tree)

        val localByKey = localLeaves.associateBy { normSanitized(it.relPath) }
        val matchedKeys = mutableSetOf<String>()

        fun attachLocal(nodes: List<WorkTrackNode>): List<WorkTrackNode> {
            return nodes.map { node ->
                if (node.type == TrackNodeType.FOLDER) {
                    node.copy(children = attachLocal(node.children))
                } else {
                    val key = normSanitized(node.relPath)
                    val local = localByKey[key]
                    if (local != null) {
                        matchedKeys.add(key)
                        node.copy(
                            localUri = local.localUri,
                            durationSec = if (node.durationSec > 0.0) node.durationSec else local.durationSec,
                            pairedLocalSubtitleUri = local.pairedLocalSubtitleUri ?: local.pairedSubtitleNode?.localUri,
                            pairedLocalSubtitlesByLang = local.pairedLocalSubtitlesByLang
                        )
                    } else {
                        node
                    }
                }
            }
        }

        var mergedTree = attachLocal(onlineTree)
        val extraLocals = localLeaves.filter { normSanitized(it.relPath) !in matchedKeys }
        if (extraLocals.isNotEmpty()) {
            fun insertExtra(
                nodes: List<WorkTrackNode>,
                dirSegments: List<String>,
                depth: Int,
                extra: WorkTrackNode
            ): List<WorkTrackNode> {
                if (depth >= dirSegments.size) {
                    return nodes + extra
                }
                val seg = dirSegments[depth]
                val segSanitized = FilenameSanitizer.sanitizeName(seg, 120)
                val existingIdx = nodes.indexOfFirst {
                    it.type == TrackNodeType.FOLDER &&
                        (it.title.equals(seg, ignoreCase = true) ||
                            FilenameSanitizer.sanitizeName(it.title, 120).equals(segSanitized, ignoreCase = true))
                }
                return if (existingIdx >= 0) {
                    val existing = nodes[existingIdx]
                    val updated = existing.copy(children = insertExtra(existing.children, dirSegments, depth + 1, extra))
                    nodes.toMutableList().apply { set(existingIdx, updated) }
                } else {
                    val folderRel = dirSegments.take(depth + 1).joinToString("/")
                    val newFolder = WorkTrackNode(
                        id = "dir:local:$folderRel",
                        title = seg,
                        type = TrackNodeType.FOLDER,
                        relPath = folderRel,
                        children = insertExtra(emptyList(), dirSegments, depth + 1, extra)
                    )
                    listOf(newFolder) + nodes
                }
            }

            for (extra in extraLocals) {
                val segs = extra.relPath.replace('\\', '/').split('/').filter { it.isNotEmpty() }
                val dirSegs = if (segs.size > 1) segs.dropLast(1) else emptyList()
                mergedTree = insertExtra(mergedTree, dirSegs, 0, extra)
            }
        }

        val pairedTree = SubtitlePairing.pairSubtitles(mergedTree)
        val audios = WorkDetailRepository.flattenAudios(pairedTree).map { audio ->
            audio.copy(
                pairedLocalSubtitleUri = audio.pairedLocalSubtitleUri ?: audio.pairedSubtitleNode?.localUri
            )
        }
        return pairedTree to audios
    }

    fun toggleFlatMode() {
        _uiState.update { it.copy(flatMode = !it.flatMode) }
    }

    fun setFilterText(text: String) {
        _uiState.update { it.copy(filterText = text) }
    }

    fun toggleTranslateTree() {
        val next = !_uiState.value.translateTree
        _uiState.update { it.copy(translateTree = next) }
        if (next) maybeTranslate()
    }

    suspend fun translateTreeAndReturn(): Map<String, String> {
        val st = _uiState.value
        val cfg = configRepository.current()
        val lang = if (cfg.subtitleTranslateTarget == "off") "en" else cfg.subtitleTranslateTarget
        val texts = mutableListOf<String>()
        fun collectTitles(nodes: List<WorkTrackNode>) {
            nodes.forEach { n ->
                texts.add(n.title)
                if (n.children.isNotEmpty()) collectTitles(n.children)
            }
        }
        collectTitles(st.tree)
        if (texts.isEmpty()) return st.translatedMap
        val map = translatorClient.translateTexts(texts, lang)
        _uiState.update { it.copy(translatedMap = it.translatedMap + map) }
        return _uiState.value.translatedMap
    }

    private fun maybeTranslate() {
        val st = _uiState.value
        if (!st.translateTitle && !st.translateTree) return
        viewModelScope.launch {
            val cfg = configRepository.current()
            val lang = if (cfg.subtitleTranslateTarget == "off") "en" else cfg.subtitleTranslateTarget
            val texts = mutableListOf<String>()
            if (st.translateTitle) {
                st.work?.title?.let { texts.add(it) }
            }
            if (st.translateTree) {
                fun collectTitles(nodes: List<WorkTrackNode>) {
                    nodes.forEach { n ->
                        texts.add(n.title)
                        if (n.children.isNotEmpty()) collectTitles(n.children)
                    }
                }
                collectTitles(st.tree)
            }
            if (texts.isNotEmpty()) {
                val map = translatorClient.translateTexts(texts, lang)
                _uiState.update { it.copy(translatedMap = it.translatedMap + map) }
            }
        }
    }

    fun playAll() {
        val work = _uiState.value.work ?: return
        val audios = _uiState.value.audioTracks
        if (audios.isEmpty()) return
        playbackController.playWork(work, audios, 0)
    }

    fun playTrack(track: WorkTrackNode) {
        val work = _uiState.value.work ?: return
        val audios = _uiState.value.audioTracks
        val idx = audios.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        playbackController.playWork(work, audios, idx)
    }

    fun playNext(track: WorkTrackNode) {
        val work = _uiState.value.work ?: return
        playbackController.playNextInQueue(work, track)
    }

    fun addToQueue(track: WorkTrackNode) {
        val work = _uiState.value.work ?: return
        playbackController.addToQueue(work, track)
    }

    fun downloadAll(onToast: (String) -> Unit) {
        val work = _uiState.value.work ?: return
        viewModelScope.launch {
            downloadCoordinator.enqueueAllFromTree(work, _uiState.value.tree)
            onToast("Queued all audio & images")
        }
    }

    fun downloadSelected(nodes: List<WorkTrackNode>, onToast: (String) -> Unit) {
        val work = _uiState.value.work ?: return
        viewModelScope.launch {
            downloadCoordinator.enqueueWork(work, nodes)
            onToast("Queued ${nodes.size} files")
        }
    }

    fun downloadSingle(node: WorkTrackNode, onToast: (String) -> Unit) {
        val work = _uiState.value.work ?: return
        viewModelScope.launch {
            downloadCoordinator.enqueueWork(work, listOf(node))
            onToast("Queued ${node.title}")
        }
    }

    fun openImage(node: WorkTrackNode) {
        val model: Any = node.localUri?.let { Uri.parse(it) } ?: node.streamUrl ?: node.downloadUrl ?: return
        _uiState.update { it.copy(previewImage = node.title to model) }
    }

    fun openCoverLightbox() {
        val work = _uiState.value.work ?: return
        val model: Any = work.mainCoverUrl.ifBlank { work.samCoverUrl }.takeIf { it.isNotBlank() } ?: return
        _uiState.update { it.copy(previewImage = "${work.rjCode} Cover" to model) }
    }

    fun closeImage() {
        _uiState.update { it.copy(previewImage = null) }
    }

    fun openTextNode(node: WorkTrackNode, context: android.content.Context) {
        viewModelScope.launch(Dispatchers.IO) {
            if (node.localUri != null) {
                val uri = Uri.parse(node.localUri)
                val localText = runCatching {
                    if (uri.scheme == "file" && uri.path != null) {
                        File(uri.path!!).readText(Charsets.UTF_8)
                    } else {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    }
                }.getOrNull()
                if (localText != null) {
                    val ext = node.extension.ifBlank { node.title.substringAfterLast('.', "txt") }
                    val isSub = SubtitlePairing.isSubtitleFile(node.title)
                    val targetWorkId = _uiState.value.work?.id ?: 0L
                    _uiState.update {
                        it.copy(
                            editingSubtitle = SubtitleEditTarget(
                                workId = targetWorkId,
                                node = node,
                                content = localText,
                                extension = ext,
                                isSubtitle = isSub
                            ),
                            isSavingSubtitle = false
                        )
                    }
                } else {
                    _uiState.update { it.copy(previewText = node.title to "Cannot read local file") }
                }
                return@launch
            }

            val remoteContent = if (!node.streamUrl.isNullOrBlank()) {
                runCatching { workDetailRepository.fetchRawText(node.streamUrl) }
                    .getOrElse { "Failed to load text: ${it.localizedMessage}" }
            } else {
                "Preview unavailable"
            }
            _uiState.update { it.copy(previewText = node.title to remoteContent) }
        }
    }

    fun closeText() {
        _uiState.update { it.copy(previewText = null) }
    }

    fun closeSubtitleEditor() {
        _uiState.update { it.copy(editingSubtitle = null, isSavingSubtitle = false) }
    }

    fun seekIfPlayingWork(workId: Long, timeMs: Long) {
        if (playbackController.state.value.currentWork?.id == workId) {
            playbackController.seekTo(timeMs)
        }
    }

    fun saveSubtitleEdit(
        target: SubtitleEditTarget,
        newContent: String,
        context: android.content.Context,
        onToast: (String) -> Unit
    ) {
        val localUriStr = target.node.localUri ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingSubtitle = true) }
            val writeResult = withContext(Dispatchers.IO) {
                runCatching {
                    val uri = Uri.parse(localUriStr)
                    if (uri.scheme == "file" && uri.path != null) {
                        val dest = File(uri.path!!)
                        val tmp = File(dest.parentFile, "${dest.name}.tmp")
                        tmp.writeText(newContent, Charsets.UTF_8)
                        if (!tmp.renameTo(dest)) {
                            dest.writeText(newContent, Charsets.UTF_8)
                            tmp.delete()
                        }
                    } else {
                        val out = runCatching { context.contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                            ?: context.contentResolver.openOutputStream(uri, "w")
                            ?: error("Cannot open output stream for ${target.node.title}")
                        out.use { stream ->
                            stream.write(newContent.toByteArray(Charsets.UTF_8))
                            stream.flush()
                        }
                    }
                }
            }
            writeResult.onSuccess {
                val workId = _uiState.value.work?.id ?: target.workId
                val refreshed = if (workId > 0L) offlineScannerRepository.rescanWork(workId) else null
                applyRefreshedOfflineBundle(refreshed, closeSubtitleEditor = true)
                if (workId > 0L) {
                    playbackController.reloadLyricsForWork(workId)
                }
                onToast("Saved ${target.node.title}")
            }.onFailure { err ->
                _uiState.update { it.copy(isSavingSubtitle = false) }
                onToast("Failed to save: ${err.localizedMessage ?: "Write error"}")
            }
        }
    }

    fun loadPlaylists(onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.getPlaylists() }
                .onSuccess { list -> _uiState.update { it.copy(playlists = list) } }
                .onFailure { onToast("Sign in in Settings to load playlists") }
        }
    }

    fun addToPlaylist(playlist: PlaylistItem, onToast: (String) -> Unit) {
        val work = _uiState.value.work ?: return
        viewModelScope.launch {
            runCatching { playlistRepository.addWorkToPlaylist(playlist.id, work) }
                .onSuccess { ok ->
                    onToast(if (ok) "Added to ${playlist.displayName}" else "Failed to add")
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }

    fun quickAddToSystemPlaylist(isLike: Boolean, onToast: (String) -> Unit) {
        val work = _uiState.value.work ?: return
        viewModelScope.launch {
            val playlists = _uiState.value.playlists.ifEmpty {
                runCatching { playlistRepository.getPlaylists() }.getOrElse {
                    onToast("Sign in in Settings to use Like/Mark")
                    return@launch
                }.also { list -> _uiState.update { it.copy(playlists = list) } }
            }
            val target = playlists.firstOrNull { pl ->
                val upper = pl.name.uppercase()
                if (isLike) upper.contains("LIKED") else upper.contains("MARKED")
            }
            if (target == null) {
                onToast(if (isLike) "Liked playlist not found" else "Marked playlist not found")
                return@launch
            }
            runCatching { playlistRepository.addWorkToPlaylist(target.id, work) }
                .onSuccess { ok ->
                    onToast(
                        if (ok) {
                            if (isLike) "♥ Added ${work.rjCode} to Liked" else "★ Added ${work.rjCode} to Marked"
                        } else "Failed to update playlist"
                    )
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WorkDetailScreen(
    workId: Long,
    preferOffline: Boolean,
    onBack: () -> Unit,
    onFilterCatalogByVa: (String) -> Unit,
    onFilterCatalogByTag: (Long) -> Unit,
    onFilterCatalogByCircle: (String) -> Unit,
    onToast: (String) -> Unit,
    viewModel: WorkDetailViewModel = hiltViewModel()
) {
    val palette = LocalOmakoPalette.current
    val state by viewModel.uiState.collectAsState()
    val config by viewModel.configFlow.collectAsState(initial = com.omako.asmr.core.config.AppConfig())
    val bundlesById by viewModel.bundlesByIdFlow.collectAsState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var descExpanded by remember { mutableStateOf(false) }
    var showDownloadSelect by remember { mutableStateOf(false) }
    var showPlaylistDialog by remember { mutableStateOf(false) }
    var showMoreActions by remember { mutableStateOf(false) }
    var showTrackSearch by remember { mutableStateOf(false) }
    val expandedFolders = remember { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(workId, preferOffline) {
        viewModel.load(workId, preferOffline)
    }

    DisposableEffect(lifecycleOwner, workId) {
        var skipFirstResume = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipFirstResume) {
                    skipFirstResume = false
                } else {
                    viewModel.refreshLocalChanges(workId)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    state.previewImage?.let { (title, model) ->
        ZoomableImageDialog(imageModel = model, title = title, onDismiss = { viewModel.closeImage() })
    }

    state.previewText?.let { (title, content) ->
        TextPreviewDialog(title = title, content = content, onDismiss = { viewModel.closeText() })
    }

    state.editingSubtitle?.let { target ->
        SubtitleEditorDialog(
            title = target.node.title,
            initialContent = target.content,
            extension = target.extension,
            isSubtitle = target.isSubtitle,
            isSaving = state.isSavingSubtitle,
            onPreviewTimeMs = { timeMs -> viewModel.seekIfPlayingWork(workId, timeMs) },
            onDismiss = { viewModel.closeSubtitleEditor() },
            onSave = { updated -> viewModel.saveSubtitleEdit(target, updated, context, onToast) }
        )
    }

    if (showDownloadSelect && state.work != null) {
        val savedPaths = bundlesById[workId]?.savedRelPaths ?: emptySet()
        DownloadSelectSheet(
            work = state.work!!,
            tree = state.tree,
            savedRelPaths = savedPaths,
            translatedMap = state.translatedMap,
            initialTranslateTree = state.translateTree,
            onRequestTranslate = { viewModel.translateTreeAndReturn() },
            onDismiss = { showDownloadSelect = false },
            onConfirmDownload = { nodes ->
                viewModel.downloadSelected(nodes, onToast)
                showDownloadSelect = false
            }
        )
    }

    if (showPlaylistDialog) {
        AddToPlaylistDialog(
            playlists = state.playlists,
            onDismiss = { showPlaylistDialog = false },
            onSelectPlaylist = { pl ->
                viewModel.addToPlaylist(pl, onToast)
                showPlaylistDialog = false
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgMain)
    ) {
        when {
            state.isLoading && state.work == null -> {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                CircularProgressIndicator(color = palette.accent, modifier = Modifier.align(Alignment.Center))
            }
            state.error != null && state.work == null -> {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                }
                Text(
                    text = state.error ?: "Error",
                    color = palette.danger,
                    modifier = Modifier.align(Alignment.Center).padding(20.dp)
                )
            }
            state.work != null -> {
                val work = state.work!!
                val offlineBundle = bundlesById[work.id]
                val savedPaths = offlineBundle?.savedRelPaths ?: emptySet()
                val displayTitle = if (state.translateTitle) {
                    state.translatedMap[work.title] ?: work.title
                } else work.title

                val treeRows = remember(state.tree, state.flatMode, state.filterText, expandedFolders.toMap()) {
                    buildTreeDisplayRows(
                        nodes = state.tree,
                        flatMode = state.flatMode,
                        filterText = state.filterText,
                        expandedMap = expandedFolders
                    )
                }

                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Full-bleed Gradient Hero Header
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(276.dp)
                                .clickable { viewModel.openCoverLightbox() }
                        ) {
                            AsyncImage(
                                model = work.mainCoverUrl.ifBlank { work.samCoverUrl },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .blur(26.dp)
                                    .alpha(0.42f)
                            )
                            AsyncImage(
                                model = work.mainCoverUrl.ifBlank { work.samCoverUrl },
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 12.dp, bottom = 52.dp, start = 20.dp, end = 20.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .then(if (config.blurCovers) Modifier.blur(22.dp) else Modifier)
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.0f to palette.bgMain.copy(alpha = 0.40f),
                                            0.45f to palette.bgMain.copy(alpha = 0.15f),
                                            0.78f to palette.bgMain.copy(alpha = 0.82f),
                                            1.0f to palette.bgMain
                                        )
                                    )
                            )

                            // Floating Back + Status Pills
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .align(Alignment.TopCenter),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = palette.bgMain.copy(alpha = 0.58f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onBack)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (work.hasSubtitle) PillBadge("SUB", palette.bgMain.copy(alpha = 0.78f), palette.subtitle)
                                    if (offlineBundle != null) PillBadge("SAVED", palette.success, palette.bgMain)
                                }
                            }

                            // Hero Metadata Overlay
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = work.rjCode,
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            clipboard.setText(AnnotatedString(work.rjCode))
                                            onToast("Copied ${work.rjCode}")
                                        }
                                    )
                                    if (work.rating > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = palette.warning, modifier = Modifier.size(13.dp))
                                            Text(" %.2f".format(work.rating), color = palette.textPrimary, fontSize = 12.sp)
                                        }
                                    }
                                    if (work.dlCount > 0) {
                                        Text("• ${work.dlCount} DL", color = palette.textSecondary, fontSize = 11.sp)
                                    }
                                    if (work.releaseDate.isNotBlank()) {
                                        Text("• ${work.releaseDate.take(10)}", color = palette.textMuted, fontSize = 11.sp)
                                    }
                                }
                                Text(
                                    text = displayTitle,
                                    color = palette.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 22.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (work.circleName.isNotBlank()) {
                                    Text(
                                        text = work.circleName,
                                        color = palette.accentDuo,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.clickable { onFilterCatalogByCircle(work.circleName) }
                                    )
                                }
                            }
                        }
                    }

                    // Single Clean CTA Row + VA/Tags + Description
                    item {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = {
                                        if (state.audioTracks.isEmpty()) {
                                            onToast("No audio tracks found")
                                        } else {
                                            viewModel.playAll()
                                            onToast("Playing ${work.rjCode}")
                                        }
                                    },
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain),
                                    modifier = Modifier.weight(1f).height(42.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(19.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Play All", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }

                                HeroActionIcon(
                                    icon = Icons.Default.Download,
                                    contentDescription = "Download",
                                    tint = palette.textPrimary,
                                    bg = palette.bgSurface,
                                    onClick = { showDownloadSelect = true }
                                )
                                HeroActionIcon(
                                    icon = Icons.Default.FavoriteBorder,
                                    contentDescription = "Like",
                                    tint = palette.accentDuo,
                                    bg = palette.bgSurface,
                                    onClick = { viewModel.quickAddToSystemPlaylist(isLike = true, onToast = onToast) }
                                )
                                HeroActionIcon(
                                    icon = Icons.Default.BookmarkBorder,
                                    contentDescription = "Mark",
                                    tint = palette.warning,
                                    bg = palette.bgSurface,
                                    onClick = { viewModel.quickAddToSystemPlaylist(isLike = false, onToast = onToast) }
                                )

                                Box {
                                    HeroActionIcon(
                                        icon = Icons.Default.MoreVert,
                                        contentDescription = "More Actions",
                                        tint = palette.textSecondary,
                                        bg = palette.bgSurface,
                                        onClick = { showMoreActions = true }
                                    )
                                    DropdownMenu(
                                        expanded = showMoreActions,
                                        onDismissRequest = { showMoreActions = false },
                                        modifier = Modifier.background(palette.bgElevated)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Add to Playlist...", color = palette.textPrimary) },
                                            leadingIcon = { Icon(Icons.Default.PlaylistAdd, contentDescription = null, tint = palette.accentDuo) },
                                            onClick = {
                                                showMoreActions = false
                                                viewModel.loadPlaylists(onToast)
                                                showPlaylistDialog = true
                                            }
                                        )
                                        if (offlineBundle != null) {
                                            DropdownMenuItem(
                                                text = { Text("Open Folder", color = palette.textPrimary) },
                                                leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null, tint = palette.success) },
                                                onClick = {
                                                    showMoreActions = false
                                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(
                                                            Uri.parse(
                                                                if (offlineBundle.folderPathOrUri.startsWith("content://"))
                                                                    offlineBundle.folderPathOrUri
                                                                else Uri.fromFile(File(offlineBundle.folderPathOrUri)).toString()
                                                            ),
                                                            "resource/folder"
                                                        )
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    runCatching { context.startActivity(intent) }
                                                        .onFailure { onToast("Folder: ${offlineBundle.folderPathOrUri}") }
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text("Copy ${work.rjCode}", color = palette.accent) },
                                            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, tint = palette.accent) },
                                            onClick = {
                                                showMoreActions = false
                                                clipboard.setText(AnnotatedString(work.rjCode))
                                                onToast("Copied ${work.rjCode}")
                                            }
                                        )
                                    }
                                }
                            }

                            if (work.vas.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    work.vas.forEach { va ->
                                        Surface(
                                            color = palette.bgElevated,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { onFilterCatalogByVa(va.name) }
                                        ) {
                                            Text(
                                                text = va.name,
                                                color = palette.textPrimary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (work.tags.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    work.tags.forEach { tag ->
                                        val tagLabel = tag.localizedName?.takeIf { it.isNotBlank() }
                                            ?: TagLocalizer.localize(tag.id.toInt(), tag.name)
                                        Surface(
                                            color = palette.bgSurface,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                                                if (tag.id > 0) onFilterCatalogByTag(tag.id)
                                            }
                                        ) {
                                            Text(
                                                text = tagLabel,
                                                color = palette.textSecondary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (work.description.isNotBlank()) {
                                Text(
                                    text = work.description,
                                    color = palette.textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    maxLines = if (descExpanded) Int.MAX_VALUE else 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable { descExpanded = !descExpanded }
                                )
                            }

                            // Section Header + Collapsible Track Search
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Tracks & Files (${state.audioTracks.size})",
                                    color = palette.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    color = if (state.flatMode) palette.accentDim else palette.bgSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.clip(RoundedCornerShape(14.dp)).clickable { viewModel.toggleFlatMode() }
                                ) {
                                    Text(
                                        text = if (state.flatMode) "Flat" else "Tree",
                                        color = if (state.flatMode) palette.accent else palette.textSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                IconButton(onClick = { viewModel.toggleTranslateTree() }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Default.Translate,
                                        contentDescription = "Translate Tree",
                                        tint = if (state.translateTree) palette.accent else palette.textSecondary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                IconButton(onClick = { showTrackSearch = !showTrackSearch }, modifier = Modifier.size(30.dp)) {
                                    Icon(
                                        Icons.Default.Search,
                                        contentDescription = "Filter Tracks",
                                        tint = if (showTrackSearch || state.filterText.isNotEmpty()) palette.accent else palette.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    collectFolderIds(state.tree).forEach { expandedFolders[it] = true }
                                }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.UnfoldMore, contentDescription = "Expand All", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = {
                                    collectFolderIds(state.tree).forEach { expandedFolders[it] = false }
                                }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Default.UnfoldLess, contentDescription = "Collapse All", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                                }
                            }

                            AnimatedVisibility(visible = showTrackSearch || state.filterText.isNotEmpty()) {
                                Surface(
                                    color = palette.bgSurface,
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                            if (state.filterText.isEmpty()) {
                                                Text("Filter tracks & files...", color = palette.textMuted, fontSize = 12.sp)
                                            }
                                            BasicTextField(
                                                value = state.filterText,
                                                onValueChange = { viewModel.setFilterText(it) },
                                                singleLine = true,
                                                textStyle = TextStyle(color = palette.textPrimary, fontSize = 12.sp),
                                                cursorBrush = SolidColor(palette.accent),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (state.filterText.isNotEmpty()) {
                                            Icon(
                                                Icons.Default.Clear,
                                                contentDescription = "Clear",
                                                tint = palette.textSecondary,
                                                modifier = Modifier.size(16.dp).clickable { viewModel.setFilterText("") }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Borderless Grouped Track List
                    item {
                        Surface(
                            color = palette.bgSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            if (treeRows.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (state.filterText.isBlank()) "No files available" else "No matching files",
                                        color = palette.textMuted,
                                        fontSize = 13.sp
                                    )
                                }
                            } else {
                                LazyColumn(
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 160.dp, max = 460.dp)
                                ) {
                                    itemsIndexed(treeRows, key = { _, pair -> pair.first.id }) { idx, (node, depth) ->
                                        val isExpanded = expandedFolders[node.id] ?: true
                                        val isSaved = savedPaths.contains(node.relPath) || node.localUri != null
                                        val nodeDisplayName = if (state.translateTree) {
                                            state.translatedMap[node.title] ?: node.title
                                        } else node.title

                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = palette.border.copy(alpha = 0.35f),
                                                thickness = 0.5.dp,
                                                modifier = Modifier.padding(start = (14 + (if (state.flatMode) 0 else depth) * 14).dp, end = 14.dp)
                                            )
                                        }

                                        TrackTreeRow(
                                            node = node,
                                            depth = if (state.flatMode) 0 else depth,
                                            displayName = nodeDisplayName,
                                            isExpanded = isExpanded,
                                            isSaved = isSaved,
                                            showDuration = state.isOfflineView,
                                            onToggleExpand = { expandedFolders[node.id] = !isExpanded },
                                            onClick = {
                                                when (node.type) {
                                                    TrackNodeType.FOLDER -> expandedFolders[node.id] = !isExpanded
                                                    TrackNodeType.AUDIO -> viewModel.playTrack(node)
                                                    TrackNodeType.IMAGE -> viewModel.openImage(node)
                                                    TrackNodeType.TEXT -> viewModel.openTextNode(node, context)
                                                    else -> onToast("Unsupported file type")
                                                }
                                            },
                                            onPlayNext = { viewModel.playNext(node); onToast("Playing next: ${node.title}") },
                                            onAddToQueue = { viewModel.addToQueue(node); onToast("Added to queue") },
                                            onDownload = { viewModel.downloadSingle(node, onToast) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroActionIcon(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    bg: Color,
    onClick: () -> Unit
) {
    Surface(
        color = bg,
        shape = CircleShape,
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun TrackTreeRow(
    node: WorkTrackNode,
    depth: Int,
    displayName: String,
    isExpanded: Boolean,
    isSaved: Boolean,
    showDuration: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    var showMenu by remember { mutableStateOf(false) }

    val icon = when (node.type) {
        TrackNodeType.FOLDER -> Icons.Default.Folder
        TrackNodeType.AUDIO -> Icons.Default.AudioFile
        TrackNodeType.IMAGE -> Icons.Default.Image
        TrackNodeType.TEXT -> Icons.Default.Description
        TrackNodeType.OTHER -> Icons.Default.Description
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                start = (12 + depth * 14).dp,
                end = 10.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (node.type == TrackNodeType.FOLDER) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(18.dp).clickable(onClick = onToggleExpand)
            )
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = when (node.type) {
                TrackNodeType.FOLDER -> palette.accentDuo
                TrackNodeType.AUDIO -> palette.accent
                TrackNodeType.IMAGE -> palette.success
                else -> palette.textSecondary
            },
            modifier = Modifier.size(19.dp)
        )
        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                color = palette.textPrimary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (node.type != TrackNodeType.FOLDER) {
                val metaParts = buildList {
                    add(node.formatBadge)
                    if (showDuration && node.type == TrackNodeType.AUDIO && node.durationSec > 0) {
                        add(LocalAudioDurationReader.formatDuration(node.durationSec))
                    }
                    if (node.sizeBytes > 0) {
                        add(formatFileSize(node.sizeBytes))
                    }
                    if (node.hasSubtitle) {
                        add("SUB")
                    }
                }
                if (metaParts.isNotEmpty() || isSaved) {
                    Spacer(Modifier.height(2.dp))
                    val baseMetaColor = if (node.hasSubtitle) palette.subtitle else palette.textSecondary
                    val metaAnnotated = buildAnnotatedString {
                        if (metaParts.isNotEmpty()) {
                            append(metaParts.joinToString(" • "))
                        }
                        if (isSaved) {
                            if (metaParts.isNotEmpty()) {
                                withStyle(SpanStyle(color = palette.textMuted)) {
                                    append(" • ")
                                }
                            }
                            withStyle(SpanStyle(color = palette.success, fontWeight = FontWeight.SemiBold)) {
                                append("✓ Saved")
                            }
                        }
                    }
                    Text(
                        text = metaAnnotated,
                        color = baseMetaColor,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (node.localUri != null && node.type == TrackNodeType.TEXT) {
            Icon(
                imageVector = Icons.Default.Edit,
                contentDescription = "Edit",
                tint = palette.textSecondary,
                modifier = Modifier.padding(horizontal = 4.dp).size(15.dp)
            )
        }

        if (node.type == TrackNodeType.AUDIO || node.type == TrackNodeType.IMAGE) {
            Box {
                IconButton(onClick = { showMenu = true }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(palette.bgElevated)
                ) {
                    if (node.type == TrackNodeType.AUDIO) {
                        DropdownMenuItem(text = { Text("Play Now", color = palette.textPrimary) }, onClick = { showMenu = false; onClick() })
                        DropdownMenuItem(text = { Text("Play Next", color = palette.textPrimary) }, onClick = { showMenu = false; onPlayNext() })
                        DropdownMenuItem(text = { Text("Add to Queue", color = palette.textPrimary) }, onClick = { showMenu = false; onAddToQueue() })
                    }
                    DropdownMenuItem(text = { Text("Download", color = palette.accent) }, onClick = { showMenu = false; onDownload() })
                }
            }
        }
    }
}

private fun buildTreeDisplayRows(
    nodes: List<WorkTrackNode>,
    flatMode: Boolean,
    filterText: String,
    expandedMap: Map<String, Boolean>
): List<Pair<WorkTrackNode, Int>> {
    val q = filterText.trim()
    if (flatMode || q.isNotEmpty()) {
        val flat = mutableListOf<Pair<WorkTrackNode, Int>>()
        fun walk(list: List<WorkTrackNode>) {
            for (n in list) {
                if (n.type != TrackNodeType.FOLDER) {
                    if (q.isEmpty() || n.title.contains(q, ignoreCase = true) || n.relPath.contains(q, ignoreCase = true)) {
                        flat.add(n to 0)
                    }
                }
                if (n.children.isNotEmpty()) walk(n.children)
            }
        }
        walk(nodes)
        return flat
    }

    val out = mutableListOf<Pair<WorkTrackNode, Int>>()
    fun walkTree(list: List<WorkTrackNode>, depth: Int) {
        for (n in list) {
            out.add(n to depth)
            if (n.type == TrackNodeType.FOLDER && (expandedMap[n.id] ?: true)) {
                walkTree(n.children, depth + 1)
            }
        }
    }
    walkTree(nodes, 0)
    return out
}

private fun collectFolderIds(nodes: List<WorkTrackNode>): List<String> {
    val out = mutableListOf<String>()
    for (n in nodes) {
        if (n.type == TrackNodeType.FOLDER) {
            out.add(n.id)
            out.addAll(collectFolderIds(n.children))
        }
    }
    return out
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "${bytes}B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "%.0f KB".format(kb)
    val mb = kb / 1024.0
    return "%.1f MB".format(mb)
}
