package com.omako.asmr.ui.screens.detail

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.omako.asmr.ui.components.TextPreviewDialog
import com.omako.asmr.ui.components.ZoomableImageDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    val previewText: Pair<String, String>? = null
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

    fun refreshLocalChanges(workId: Long) {
        if (_uiState.value.work == null) return
        viewModelScope.launch {
            val refreshed = offlineScannerRepository.rescanWork(workId) ?: return@launch
            val online = lastOnlineBundle
            if (_uiState.value.isOfflineView || online == null) {
                _uiState.update {
                    it.copy(
                        work = refreshed.work,
                        tree = refreshed.tree,
                        audioTracks = refreshed.audioTracks
                    )
                }
            } else {
                val (mergedTree, mergedAudios) = mergeLocalFilesIntoOnlineTree(online.tree, refreshed)
                _uiState.update {
                    it.copy(
                        tree = mergedTree,
                        audioTracks = mergedAudios
                    )
                }
            }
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
            val content = when {
                node.localUri != null -> {
                    val uri = Uri.parse(node.localUri)
                    runCatching {
                        if (uri.scheme == "file" && uri.path != null) {
                            File(uri.path!!).readText()
                        } else {
                            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        }
                    }.getOrNull() ?: "Cannot read local file"
                }
                !node.streamUrl.isNullOrBlank() -> {
                    runCatching { workDetailRepository.fetchRawText(node.streamUrl) }
                        .getOrElse { "Failed to load text: ${it.localizedMessage}" }
                }
                else -> "Preview unavailable"
            }
            _uiState.update { it.copy(previewText = node.title to content) }
        }
    }

    fun closeText() {
        _uiState.update { it.copy(previewText = null) }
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

    Scaffold(
        containerColor = palette.bgMain,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = state.work?.rjCode ?: "Work Detail",
                        color = palette.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.bgSidebar)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when {
                state.isLoading && state.work == null -> {
                    CircularProgressIndicator(color = palette.accent, modifier = Modifier.align(Alignment.Center))
                }
                state.error != null && state.work == null -> {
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
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        // Cover + Metadata Header
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(232.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(palette.bgSurface)
                                        .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                                        .clickable { viewModel.openCoverLightbox() }
                                ) {
                                    // Ambient blurred hero backdrop behind cover
                                    AsyncImage(
                                        model = work.mainCoverUrl.ifBlank { work.samCoverUrl },
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .blur(28.dp)
                                            .alpha(0.32f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        palette.bgMain.copy(alpha = 0.2f),
                                                        palette.bgMain.copy(alpha = 0.72f)
                                                    )
                                                )
                                            )
                                    )
                                    AsyncImage(
                                        model = work.mainCoverUrl.ifBlank { work.samCoverUrl },
                                        contentDescription = displayTitle,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .then(if (config.blurCovers) Modifier.blur(20.dp) else Modifier)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (work.hasSubtitle) PillBadge("SUB", palette.bgMain, palette.subtitle)
                                        if (offlineBundle != null) PillBadge("SAVED", palette.success, palette.bgMain)
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    AssistChip(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(work.rjCode))
                                            onToast("Copied ${work.rjCode}")
                                        },
                                        label = { Text(work.rjCode, color = palette.accent, fontWeight = FontWeight.Bold) },
                                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp), tint = palette.accent) },
                                        colors = AssistChipDefaults.assistChipColors(containerColor = palette.bgSurface)
                                    )
                                    if (work.rating > 0) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = palette.warning, modifier = Modifier.size(16.dp))
                                            Text(" %.2f".format(work.rating), color = palette.textPrimary, fontSize = 13.sp)
                                        }
                                    }
                                    if (work.dlCount > 0) {
                                        Text("${work.dlCount} DL", color = palette.textSecondary, fontSize = 12.sp)
                                    }
                                    if (work.releaseDate.isNotBlank()) {
                                        Text(work.releaseDate.take(10), color = palette.textMuted, fontSize = 12.sp)
                                    }
                                }

                                Text(
                                    text = displayTitle,
                                    color = palette.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 23.sp
                                )

                                if (work.circleName.isNotBlank()) {
                                    Text(
                                        text = "Circle: ${work.circleName}",
                                        color = palette.accentDuo,
                                        fontSize = 13.sp,
                                        modifier = Modifier.clickable { onFilterCatalogByCircle(work.circleName) }
                                    )
                                }

                                if (work.vas.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        work.vas.forEach { va ->
                                            AssistChip(
                                                onClick = { onFilterCatalogByVa(va.name) },
                                                label = { Text(va.name, color = palette.textPrimary, fontSize = 12.sp) },
                                                colors = AssistChipDefaults.assistChipColors(containerColor = palette.bgElevated)
                                            )
                                        }
                                    }
                                }

                                if (work.tags.isNotEmpty()) {
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        work.tags.forEach { tag ->
                                            val tagLabel = tag.localizedName?.takeIf { it.isNotBlank() }
                                                ?: TagLocalizer.localize(tag.id.toInt(), tag.name)
                                            AssistChip(
                                                onClick = { if (tag.id > 0) onFilterCatalogByTag(tag.id) },
                                                label = { Text(tagLabel, color = palette.textSecondary, fontSize = 11.sp) },
                                                colors = AssistChipDefaults.assistChipColors(containerColor = palette.bgSurface)
                                            )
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

                                // Action Buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play All", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Button(
                                        onClick = { showDownloadSelect = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.textPrimary),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Download", fontSize = 12.sp)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.quickAddToSystemPlaylist(isLike = true, onToast = onToast) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("♥ Like", color = palette.accentDuo, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.quickAddToSystemPlaylist(isLike = false, onToast = onToast) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("★ Mark", color = palette.warning, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.loadPlaylists(onToast)
                                            showPlaylistDialog = true
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.accentDuo)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Playlist", color = palette.textPrimary, fontSize = 12.sp)
                                    }
                                    if (offlineBundle != null) {
                                        OutlinedButton(
                                            onClick = {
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
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp), tint = palette.success)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Folder", color = palette.textPrimary, fontSize = 12.sp)
                                        }
                                    }
                                }

                                HorizontalDivider(color = palette.border)

                                // Tree Controls
                                OutlinedTextField(
                                    value = state.filterText,
                                    onValueChange = { viewModel.setFilterText(it) },
                                    placeholder = { Text("Filter tracks & files...", fontSize = 12.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = state.flatMode,
                                        onClick = { viewModel.toggleFlatMode() },
                                        label = { Text(if (state.flatMode) "Flat" else "Tree", fontSize = 11.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = palette.bgSurface,
                                            selectedContainerColor = palette.accentDim,
                                            selectedLabelColor = palette.accent
                                        )
                                    )
                                    FilterChip(
                                        selected = state.translateTree,
                                        onClick = { viewModel.toggleTranslateTree() },
                                        label = { Text("Translate Tree", fontSize = 11.sp) },
                                        leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = palette.bgSurface,
                                            selectedContainerColor = palette.accentDim,
                                            selectedLabelColor = palette.accent
                                        )
                                    )
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = {
                                        collectFolderIds(state.tree).forEach { expandedFolders[it] = true }
                                    }) {
                                        Icon(Icons.Default.UnfoldMore, contentDescription = "Expand All", tint = palette.textSecondary)
                                    }
                                    IconButton(onClick = {
                                        collectFolderIds(state.tree).forEach { expandedFolders[it] = false }
                                    }) {
                                        Icon(Icons.Default.UnfoldLess, contentDescription = "Collapse All", tint = palette.textSecondary)
                                    }
                                }
                            }
                        }

                        // Scrollable Bounded Folder Tree
                        item {
                            Surface(
                                color = palette.bgSidebar.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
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
                                        contentPadding = PaddingValues(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 160.dp, max = 420.dp)
                                    ) {
                                        items(treeRows, key = { it.first.id }) { (node, depth) ->
                                            val isExpanded = expandedFolders[node.id] ?: true
                                            val isSaved = savedPaths.contains(node.relPath) || node.localUri != null
                                            val nodeDisplayName = if (state.translateTree) {
                                                state.translatedMap[node.title] ?: node.title
                                            } else node.title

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
            .padding(start = (depth * 14).dp)
            .clip(RoundedCornerShape(8.dp))
            .background(palette.bgSurface)
            .border(1.dp, palette.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                color = palette.textPrimary,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (node.type != TrackNodeType.FOLDER) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PillBadge(node.formatBadge, palette.bgElevated, palette.textSecondary)
                    if (node.hasSubtitle) {
                        PillBadge("SUB", palette.bgElevated, palette.subtitle)
                    }
                    if (isSaved) {
                        PillBadge("SAVED", palette.success, palette.bgMain)
                    }
                    if (showDuration && node.type == TrackNodeType.AUDIO && node.durationSec > 0) {
                        Text(
                            text = LocalAudioDurationReader.formatDuration(node.durationSec),
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    if (node.sizeBytes > 0) {
                        Text(
                            text = formatFileSize(node.sizeBytes),
                            color = palette.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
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
