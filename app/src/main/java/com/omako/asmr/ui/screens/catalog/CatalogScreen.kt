package com.omako.asmr.ui.screens.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.CatalogOrder
import com.omako.asmr.data.repository.CatalogRepository
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.data.repository.PlaylistRepository
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.PlaylistItem
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.TagLocalizer
import com.omako.asmr.download.DownloadQueueCoordinator
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.AddToPlaylistDialog
import com.omako.asmr.ui.components.DownloadSelectSheet
import com.omako.asmr.ui.components.EmptyStateView
import com.omako.asmr.ui.components.WorkCard
import com.omako.asmr.ui.components.WorkSkeletonCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CatalogUiState(
    val query: String = "",
    val activeTagId: Long? = null,
    val activeVaName: String? = null,
    val order: CatalogOrder = CatalogOrder.CREATE_DATE,
    val sortDesc: Boolean = true,
    val subtitledOnly: Boolean = false,
    val translateTitles: Boolean = false,
    val isListMode: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 1,
    val totalCount: Int = 0,
    val works: List<WorkItem> = emptyList(),
    val translatedTitlesMap: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: String? = null,
    val playlists: List<PlaylistItem> = emptyList()
)

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val catalogRepository: CatalogRepository,
    private val workDetailRepository: WorkDetailRepository,
    private val playlistRepository: PlaylistRepository,
    private val translatorClient: GoogleTranslatorClient,
    private val configRepository: ConfigRepository,
    private val playbackController: PlaybackController,
    private val downloadCoordinator: DownloadQueueCoordinator,
    private val catalogFilterBus: CatalogFilterBus,
    val offlineScannerRepository: OfflineScannerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CatalogUiState())
    val uiState: StateFlow<CatalogUiState> = _uiState.asStateFlow()

    val configFlow = configRepository.configFlow
    val savedIdsFlow = offlineScannerRepository.savedWorkIds
    val gridState = LazyGridState()
    val listState = LazyListState()

    private var translateTarget = "id"

    init {
        viewModelScope.launch {
            val cfg = configRepository.current()
            translateTarget = cfg.subtitleTranslateTarget
            _uiState.update { it.copy(translateTitles = cfg.translateTitlesDefault) }
            loadWorks()
        }
        viewModelScope.launch {
            configRepository.configFlow.collectLatest { cfg ->
                translateTarget = cfg.subtitleTranslateTarget
            }
        }
        viewModelScope.launch {
            catalogFilterBus.events.collectLatest { evt ->
                when (evt) {
                    is CatalogFilterEvent.ByVa -> filterByVa(evt.vaName)
                    is CatalogFilterEvent.ByTagId -> filterByTagId(evt.tagId)
                    is CatalogFilterEvent.ByCircle -> filterByCircle(evt.circleName)
                }
            }
        }
    }

    fun loadWorks(pageOverride: Int? = null) {
        val targetPage = (pageOverride ?: _uiState.value.page).coerceAtLeast(1)
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, isLoadingMore = false, error = null, page = targetPage) }
            runCatching {
                catalogRepository.browseWorks(
                    query = _uiState.value.query,
                    tagId = _uiState.value.activeTagId,
                    vaName = _uiState.value.activeVaName,
                    order = _uiState.value.order,
                    sortDesc = _uiState.value.sortDesc,
                    page = targetPage,
                    subtitledOnly = _uiState.value.subtitledOnly
                )
            }.onSuccess { result ->
                _uiState.update {
                    it.copy(
                        works = result.works,
                        page = result.currentPage,
                        totalPages = result.totalPages,
                        totalCount = result.totalCount,
                        isLoading = false
                    )
                }
                if (_uiState.value.translateTitles) {
                    translateLoadedTitles(result.works)
                }
            }.onFailure { err ->
                _uiState.update { it.copy(isLoading = false, error = err.localizedMessage ?: "Failed to load catalog") }
            }
        }
    }

    fun loadNextPage() {
        val st = _uiState.value
        if (st.isLoading || st.isLoadingMore || st.page >= st.totalPages) return
        val nextPage = st.page + 1
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            runCatching {
                catalogRepository.browseWorks(
                    query = st.query,
                    tagId = st.activeTagId,
                    vaName = st.activeVaName,
                    order = st.order,
                    sortDesc = st.sortDesc,
                    page = nextPage,
                    subtitledOnly = st.subtitledOnly
                )
            }.onSuccess { result ->
                _uiState.update { cur ->
                    cur.copy(
                        works = (cur.works + result.works).distinctBy { it.id },
                        page = result.currentPage,
                        totalPages = result.totalPages,
                        totalCount = result.totalCount,
                        isLoadingMore = false
                    )
                }
                if (_uiState.value.translateTitles) {
                    translateLoadedTitles(result.works)
                }
            }.onFailure {
                _uiState.update { it.copy(isLoadingMore = false) }
            }
        }
    }

    fun submitSearch(rawQuery: String) {
        val q = rawQuery.trim()
        viewModelScope.launch {
            configRepository.addSearchHistory(q)
        }
        _uiState.update { it.copy(query = q, activeTagId = null, activeVaName = null, page = 1) }
        loadWorks(1)
    }

    fun filterByTag(tagName: String) {
        val tagQuery = "\$tag:$tagName\$"
        submitSearch(tagQuery)
    }

    fun filterByTagId(tagId: Long) {
        _uiState.update { it.copy(activeTagId = tagId, activeVaName = null, query = "", page = 1) }
        loadWorks(1)
    }

    fun filterByVa(vaName: String) {
        _uiState.update { it.copy(activeVaName = vaName, activeTagId = null, query = "", page = 1) }
        loadWorks(1)
    }

    fun filterByCircle(circleName: String) {
        submitSearch("\$circle:$circleName\$")
    }

    fun clearFilters() {
        _uiState.update { it.copy(query = "", activeTagId = null, activeVaName = null, page = 1) }
        loadWorks(1)
    }

    fun setOrder(order: CatalogOrder) {
        _uiState.update { it.copy(order = order, page = 1) }
        loadWorks(1)
    }

    fun toggleSortDirection() {
        _uiState.update { it.copy(sortDesc = !it.sortDesc, page = 1) }
        loadWorks(1)
    }

    fun toggleSubtitledOnly() {
        _uiState.update { it.copy(subtitledOnly = !it.subtitledOnly, page = 1) }
        loadWorks(1)
    }

    fun toggleTranslateTitles() {
        val next = !_uiState.value.translateTitles
        _uiState.update { it.copy(translateTitles = next) }
        if (next) {
            viewModelScope.launch { translateLoadedTitles(_uiState.value.works) }
        }
    }

    fun toggleGridListMode() {
        _uiState.update { it.copy(isListMode = !it.isListMode) }
    }

    private suspend fun translateLoadedTitles(works: List<WorkItem>) {
        val lang = if (translateTarget == "off") "en" else translateTarget
        val map = translatorClient.translateTexts(works.map { it.title }, lang)
        _uiState.update { it.copy(translatedTitlesMap = it.translatedTitlesMap + map) }
    }

    fun playWorkAll(work: WorkItem, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { workDetailRepository.getWorkDetail(work.id) }
                .onSuccess { bundle ->
                    if (bundle.audioTracks.isEmpty()) {
                        onToast("No audio tracks found")
                    } else {
                        playbackController.playWork(bundle.work, bundle.audioTracks, 0)
                        onToast("Playing ${bundle.work.rjCode}")
                    }
                }
                .onFailure { onToast("Failed to load tracks: ${it.localizedMessage}") }
        }
    }

    fun downloadWorkAll(work: WorkItem, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { workDetailRepository.getWorkDetail(work.id) }
                .onSuccess { bundle ->
                    downloadCoordinator.enqueueAllFromTree(bundle.work, bundle.tree)
                    onToast("Queued ${bundle.work.rjCode} for download")
                }
                .onFailure { onToast("Failed to queue: ${it.localizedMessage}") }
        }
    }

    fun loadWorkTreeForSelect(
        work: WorkItem,
        onLoaded: (WorkItem, List<WorkTrackNode>) -> Unit,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching { workDetailRepository.getWorkDetail(work.id) }
                .onSuccess { bundle -> onLoaded(bundle.work, bundle.tree) }
                .onFailure { onToast("Failed to load files: ${it.localizedMessage}") }
        }
    }

    fun enqueueSelected(work: WorkItem, nodes: List<WorkTrackNode>, onToast: (String) -> Unit) {
        viewModelScope.launch {
            downloadCoordinator.enqueueWork(work, nodes)
            onToast("Queued ${nodes.size} files")
        }
    }

    suspend fun translateTreeNodes(tree: List<WorkTrackNode>): Map<String, String> {
        val lang = if (translateTarget == "off") "en" else translateTarget
        val texts = mutableListOf<String>()
        fun collect(nodes: List<WorkTrackNode>) {
            nodes.forEach { n ->
                texts.add(n.title)
                if (n.children.isNotEmpty()) collect(n.children)
            }
        }
        collect(tree)
        if (texts.isEmpty()) return emptyMap()
        return translatorClient.translateTexts(texts, lang)
    }

    fun loadPlaylistsForPicker(onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.getPlaylists() }
                .onSuccess { list -> _uiState.update { it.copy(playlists = list) } }
                .onFailure { onToast("Sign in to access playlists") }
        }
    }

    fun addWorkToPlaylist(playlist: PlaylistItem, work: WorkItem, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.addWorkToPlaylist(playlist.id, work) }
                .onSuccess { ok ->
                    onToast(if (ok) "Added ${work.rjCode} to ${playlist.displayName}" else "Failed to add to playlist")
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    onOpenWork: (Long, Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onToast: (String) -> Unit,
    viewModel: CatalogViewModel = hiltViewModel()
) {
    val palette = LocalOmakoPalette.current
    val state by viewModel.uiState.collectAsState()
    val config by viewModel.configFlow.collectAsState(initial = com.omako.asmr.core.config.AppConfig())
    val savedIds by viewModel.savedIdsFlow.collectAsState()
    val keyboard = LocalSoftwareKeyboardController.current

    var searchInput by remember(state.query) { mutableStateOf(state.query) }
    var showHistoryMenu by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showMultiTagSheet by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var jumpInput by remember { mutableStateOf("") }

    var downloadSelectTarget by remember { mutableStateOf<Pair<WorkItem, List<WorkTrackNode>>?>(null) }
    var playlistTargetWork by remember { mutableStateOf<WorkItem?>(null) }

    if (showMultiTagSheet) {
        MultiTagFilterSheet(
            onDismiss = { showMultiTagSheet = false },
            onApplyQuery = { composed ->
                showMultiTagSheet = false
                searchInput = composed
                viewModel.submitSearch(composed)
            }
        )
    }

    downloadSelectTarget?.let { (work, tree) ->
        val savedRelPaths = viewModel.offlineScannerRepository.getBundle(work.id)?.savedRelPaths ?: emptySet()
        DownloadSelectSheet(
            work = work,
            tree = tree,
            savedRelPaths = savedRelPaths,
            initialTranslateTree = config.translateTreeDefault,
            onRequestTranslate = { viewModel.translateTreeNodes(tree) },
            onDismiss = { downloadSelectTarget = null },
            onConfirmDownload = { nodes ->
                viewModel.enqueueSelected(work, nodes, onToast)
                downloadSelectTarget = null
            }
        )
    }

    playlistTargetWork?.let { target ->
        AddToPlaylistDialog(
            playlists = state.playlists,
            onDismiss = { playlistTargetWork = null },
            onSelectPlaylist = { pl ->
                viewModel.addWorkToPlaylist(pl, target, onToast)
                playlistTargetWork = null
            }
        )
    }

    if (showJumpDialog) {
        AlertDialog(
            onDismissRequest = { showJumpDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Jump to Page (1..${state.totalPages})", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = jumpInput,
                    onValueChange = { jumpInput = it.filter { ch -> ch.isDigit() } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    label = { Text("Page") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = jumpInput.toIntOrNull()?.coerceIn(1, state.totalPages)
                    if (p != null) viewModel.loadWorks(p)
                    showJumpDialog = false
                    jumpInput = ""
                }) { Text("Go", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showJumpDialog = false }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    LaunchedEffect(viewModel.gridState, viewModel.listState, state.isListMode, state.works.size, state.page, state.totalPages) {
        snapshotFlow {
            if (state.isListMode) {
                val info = viewModel.listState.layoutInfo
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible to info.totalItemsCount
            } else {
                val info = viewModel.gridState.layoutInfo
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible to info.totalItemsCount
            }
        }.collectLatest { (lastVisible, totalItems) ->
            if (totalItems > 0 && lastVisible >= totalItems - 4 && state.page < state.totalPages && !state.isLoading && !state.isLoadingMore) {
                viewModel.loadNextPage()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgMain)
    ) {
        // Pill Search Bar + Circular Settings Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Surface(
                    color = palette.bgSurface,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchInput.isEmpty()) {
                                Text(
                                    text = "Search RJ, keyword, \$tag:...\$",
                                    color = palette.textMuted,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = searchInput,
                                onValueChange = { searchInput = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(palette.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    keyboard?.hide()
                                    viewModel.submitSearch(searchInput)
                                }),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (config.searchHistory.isNotEmpty()) {
                            IconButton(
                                onClick = { showHistoryMenu = true },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.History, contentDescription = "History", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                        if (searchInput.isNotEmpty() || state.activeTagId != null || state.activeVaName != null) {
                            IconButton(
                                onClick = {
                                    searchInput = ""
                                    viewModel.clearFilters()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = palette.textSecondary, modifier = Modifier.size(17.dp))
                            }
                        }
                        Surface(
                            color = palette.bgElevated,
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { showMultiTagSheet = true }
                        ) {
                            Text(
                                text = "Tags",
                                color = palette.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                DropdownMenu(
                    expanded = showHistoryMenu,
                    onDismissRequest = { showHistoryMenu = false },
                    modifier = Modifier.background(palette.bgElevated)
                ) {
                    config.searchHistory.forEach { past ->
                        DropdownMenuItem(
                            text = { Text(past, color = palette.textPrimary) },
                            onClick = {
                                showHistoryMenu = false
                                searchInput = past
                                viewModel.submitSearch(past)
                            }
                        )
                    }
                }
            }

            Surface(
                color = palette.bgSurface,
                shape = CircleShape,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSettings)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        // Clean Borderless Filter Pills Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    CatalogPillButton(
                        text = state.order.label,
                        selected = true,
                        onClick = { showSortMenu = true },
                        selectedBg = palette.bgElevated,
                        selectedFg = palette.accent
                    )
                    DropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false },
                        modifier = Modifier.background(palette.bgElevated)
                    ) {
                        CatalogOrder.entries.forEach { ord ->
                            DropdownMenuItem(
                                text = { Text(ord.label, color = palette.textPrimary) },
                                onClick = {
                                    showSortMenu = false
                                    viewModel.setOrder(ord)
                                }
                            )
                        }
                    }
                }

                CatalogPillButton(
                    text = if (state.sortDesc) "Desc" else "Asc",
                    selected = true,
                    icon = if (state.sortDesc) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                    onClick = { viewModel.toggleSortDirection() },
                    selectedBg = palette.bgElevated,
                    selectedFg = palette.textPrimary
                )

                CatalogPillButton(
                    text = "Subtitled",
                    selected = state.subtitledOnly,
                    onClick = { viewModel.toggleSubtitledOnly() },
                    selectedBg = palette.accentDim,
                    selectedFg = palette.accent
                )

                CatalogPillButton(
                    text = "Translate",
                    selected = state.translateTitles,
                    icon = Icons.Default.Translate,
                    onClick = { viewModel.toggleTranslateTitles() },
                    selectedBg = palette.accentDim,
                    selectedFg = palette.accent
                )
            }

            Spacer(Modifier.width(6.dp))
            IconButton(
                onClick = { viewModel.toggleGridListMode() },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (state.isListMode) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                    contentDescription = "Toggle Grid/List",
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Active VA/Tag Chip indicator
        if (state.activeVaName != null || state.activeTagId != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.activeVaName?.let { "Filtering VA: $it" } ?: "Filtering Tag ID: ${state.activeTagId}",
                    color = palette.accent,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { viewModel.clearFilters() }) {
                    Text("Clear", color = palette.danger, fontSize = 12.sp)
                }
            }
        }

        // Body with PullToRefresh + Infinite Scroll + Floating Page Pill
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            PullToRefreshBox(
                isRefreshing = state.isLoading && state.works.isNotEmpty(),
                onRefresh = { viewModel.loadWorks(1) },
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    state.isLoading && state.works.isEmpty() -> {
                        if (!state.isListMode) {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 160.dp),
                                contentPadding = PaddingValues(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(6) { WorkSkeletonCard(isListMode = false) }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(6) { WorkSkeletonCard(isListMode = true) }
                            }
                        }
                    }
                    state.error != null && state.works.isEmpty() -> {
                        EmptyStateView(
                            icon = Icons.Default.CloudOff,
                            title = "Failed to load catalog",
                            subtitle = state.error,
                            actionLabel = "Retry",
                            onAction = { viewModel.loadWorks(1) },
                            isError = true
                        )
                    }
                    state.works.isEmpty() -> {
                        EmptyStateView(
                            icon = Icons.Default.SearchOff,
                            title = "No works found",
                            subtitle = if (state.query.isNotBlank() || state.activeTagId != null || state.activeVaName != null) {
                                "Try adjusting your search or clearing active filters."
                            } else {
                                "Pull down to refresh or check server settings."
                            },
                            actionLabel = if (state.query.isNotBlank() || state.activeTagId != null || state.activeVaName != null) {
                                "Clear Filters"
                            } else {
                                "Refresh"
                            },
                            onAction = {
                                if (state.query.isNotBlank() || state.activeTagId != null || state.activeVaName != null) {
                                    searchInput = ""
                                    viewModel.clearFilters()
                                } else {
                                    viewModel.loadWorks(1)
                                }
                            }
                        )
                    }
                    !state.isListMode -> {
                        LazyVerticalGrid(
                            state = viewModel.gridState,
                            columns = GridCells.Adaptive(minSize = 160.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(state.works, key = { it.id }) { work ->
                                val titleToShow = if (state.translateTitles) {
                                    state.translatedTitlesMap[work.title] ?: work.title
                                } else work.title

                                WorkCard(
                                    work = work,
                                    isSaved = savedIds.contains(work.id),
                                    blurCovers = config.blurCovers,
                                    displayTitle = titleToShow,
                                    isListMode = false,
                                    onClick = { onOpenWork(work.id, false) },
                                    onPlayAll = { viewModel.playWorkAll(work, onToast) },
                                    onDownloadSelect = {
                                        viewModel.loadWorkTreeForSelect(
                                            work,
                                            onLoaded = { w, tree -> downloadSelectTarget = w to tree },
                                            onToast = onToast
                                        )
                                    },
                                    onAddToPlaylist = {
                                        viewModel.loadPlaylistsForPicker(onToast)
                                        playlistTargetWork = work
                                    },
                                    onFilterByCircle = {
                                        searchInput = "\$circle:${work.circleName}\$"
                                        viewModel.filterByCircle(work.circleName)
                                    },
                                    onToast = onToast
                                )
                            }
                            if (state.isLoadingMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        LazyColumn(
                            state = viewModel.listState,
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 56.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(state.works, key = { it.id }) { work ->
                                val titleToShow = if (state.translateTitles) {
                                    state.translatedTitlesMap[work.title] ?: work.title
                                } else work.title

                                WorkCard(
                                    work = work,
                                    isSaved = savedIds.contains(work.id),
                                    blurCovers = config.blurCovers,
                                    displayTitle = titleToShow,
                                    isListMode = true,
                                    onClick = { onOpenWork(work.id, false) },
                                    onPlayAll = { viewModel.playWorkAll(work, onToast) },
                                    onDownloadSelect = {
                                        viewModel.loadWorkTreeForSelect(
                                            work,
                                            onLoaded = { w, tree -> downloadSelectTarget = w to tree },
                                            onToast = onToast
                                        )
                                    },
                                    onAddToPlaylist = {
                                        viewModel.loadPlaylistsForPicker(onToast)
                                        playlistTargetWork = work
                                    },
                                    onFilterByCircle = {
                                        searchInput = "\$circle:${work.circleName}\$"
                                        viewModel.filterByCircle(work.circleName)
                                    },
                                    onToast = onToast
                                )
                            }
                            if (state.isLoadingMore) {
                                item {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(color = palette.accent, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.works.isNotEmpty()) {
                Surface(
                    color = palette.bgElevated.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { showJumpDialog = true }
                ) {
                    Text(
                        text = "Page ${state.page} / ${state.totalPages} • ${state.totalCount}",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogPillButton(
    text: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    selectedBg: Color,
    selectedFg: Color,
    onClick: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    Surface(
        color = if (selected) selectedBg else palette.bgSurface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) selectedFg else palette.textSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                color = if (selected) selectedFg else palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiTagFilterSheet(
    onDismiss: () -> Unit,
    onApplyQuery: (String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    var filterText by remember { mutableStateOf("") }
    var extraKeyword by remember { mutableStateOf("") }
    val selectedTags = remember { mutableStateListOf<String>() }

    val allTags = remember { TagLocalizer.getAllTags() }
    val filtered = remember(filterText, allTags) {
        if (filterText.isBlank()) allTags
        else allTags.filter {
            it.enName.contains(filterText, ignoreCase = true) ||
                it.jpName.contains(filterText, ignoreCase = true) ||
                it.id.toString() == filterText.trim()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Multi-Tag Filter", color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = filterText,
                onValueChange = { filterText = it },
                placeholder = { Text("Filter tags (English / Japanese)...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = extraKeyword,
                onValueChange = { extraKeyword = it },
                placeholder = { Text("Optional keyword, \$va:...\$ or \$circle:...\$", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                items(filtered, key = { it.id }) { entry ->
                    val isSelected = selectedTags.contains(entry.jpName)
                    Surface(
                        color = if (isSelected) palette.accentDim else palette.bgElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .border(1.dp, if (isSelected) palette.accent else palette.border, RoundedCornerShape(8.dp))
                            .clickable {
                                if (isSelected) selectedTags.remove(entry.jpName)
                                else selectedTags.add(entry.jpName)
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(entry.enName, color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(entry.jpName, color = palette.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val parts = selectedTags.map { "\$tag:$it\$" } +
                        listOfNotNull(extraKeyword.trim().takeIf { it.isNotEmpty() })
                    onApplyQuery(parts.joinToString(" "))
                },
                enabled = selectedTags.isNotEmpty() || extraKeyword.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Apply Filter (${selectedTags.size} tags)")
            }
        }
    }
}
