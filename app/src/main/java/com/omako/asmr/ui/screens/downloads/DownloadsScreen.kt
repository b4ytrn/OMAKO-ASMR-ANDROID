package com.omako.asmr.ui.screens.downloads

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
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
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.data.repository.OfflineWorkBundle
import com.omako.asmr.domain.model.DownloadStatus
import com.omako.asmr.domain.model.DownloadTask
import com.omako.asmr.domain.parser.TagLocalizer
import com.omako.asmr.download.DownloadQueueCoordinator
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.EmptyStateView
import com.omako.asmr.ui.components.FilterPillButton
import com.omako.asmr.ui.components.PillBadge
import com.omako.asmr.ui.components.WorkCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OfflineSortOrder(val label: String) {
    NEWEST("Newest"),
    RELEASE("Release Date"),
    RATING("Rating"),
    TITLE("Title"),
    TRACKS("Tracks")
}

data class OfflineFilterState(
    val query: String = "",
    val sortOrder: OfflineSortOrder = OfflineSortOrder.NEWEST,
    val sortDesc: Boolean = true,
    val subtitledOnly: Boolean = false,
    val selectedVa: String? = null,
    val selectedTag: String? = null,
    val isListMode: Boolean = false
) {
    val hasActiveFilters: Boolean
        get() = query.isNotBlank() || subtitledOnly || selectedVa != null || selectedTag != null
}

/** Filters and sorts downloaded works locally across RJ code, title, VA, tag, circle, and subtitles. */
internal fun filterAndSortOfflineWorks(
    works: List<OfflineWorkBundle>,
    filter: OfflineFilterState,
    translatedMap: Map<String, String> = emptyMap()
): List<OfflineWorkBundle> {
    val q = filter.query.trim().lowercase()
    val filtered = works.filter { bundle ->
        val w = bundle.work
        if (filter.subtitledOnly && !w.hasSubtitle) return@filter false
        if (filter.selectedVa != null && w.vas.none { it.name == filter.selectedVa }) {
            return@filter false
        }
        if (filter.selectedTag != null) {
            val matchesTag = w.tags.any { tag ->
                val localized = tag.localizedName?.takeIf { it.isNotBlank() }
                    ?: TagLocalizer.localize(tag.id.toInt(), tag.name)
                localized.equals(filter.selectedTag, ignoreCase = true) ||
                    tag.name.equals(filter.selectedTag, ignoreCase = true)
            }
            if (!matchesTag) return@filter false
        }
        if (q.isNotEmpty()) {
            val transTitle = translatedMap[w.title].orEmpty()
            val matchesQuery = w.rjCode.lowercase().contains(q) ||
                w.title.lowercase().contains(q) ||
                transTitle.lowercase().contains(q) ||
                w.circleName.lowercase().contains(q) ||
                w.vas.any { it.name.lowercase().contains(q) } ||
                w.tags.any { tag ->
                    val localized = tag.localizedName?.takeIf { it.isNotBlank() }
                        ?: TagLocalizer.localize(tag.id.toInt(), tag.name)
                    localized.lowercase().contains(q) || tag.name.lowercase().contains(q)
                }
            if (!matchesQuery) return@filter false
        }
        true
    }

    val comparator = when (filter.sortOrder) {
        OfflineSortOrder.NEWEST -> compareBy<OfflineWorkBundle> { it.work.id }
        OfflineSortOrder.RELEASE -> compareBy<OfflineWorkBundle> { it.work.releaseDate }
            .thenBy { it.work.id }
        OfflineSortOrder.RATING -> compareBy<OfflineWorkBundle> { it.work.rating }
            .thenBy { it.work.id }
        OfflineSortOrder.TITLE -> compareBy<OfflineWorkBundle> { it.work.title.lowercase() }
        OfflineSortOrder.TRACKS -> compareBy<OfflineWorkBundle> { it.audioTracks.size }
            .thenBy { it.work.id }
    }
    return if (filter.sortDesc) filtered.sortedWith(comparator.reversed()) else filtered.sortedWith(comparator)
}

@HiltViewModel
class DownloadsViewModel @Inject constructor(
    private val offlineScannerRepository: OfflineScannerRepository,
    private val coordinator: DownloadQueueCoordinator,
    private val playbackController: PlaybackController,
    private val configRepository: ConfigRepository,
    private val translatorClient: GoogleTranslatorClient
) : ViewModel() {

    val offlineWorks = offlineScannerRepository.offlineWorks
    val tasks = coordinator.tasksFlow
    val batchProgress = coordinator.batchProgress
    val configFlow = configRepository.configFlow

    private val _translateTitles = MutableStateFlow(false)
    val translateTitles: StateFlow<Boolean> = _translateTitles.asStateFlow()

    private val _translatedMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val translatedMap: StateFlow<Map<String, String>> = _translatedMap.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _filter = MutableStateFlow(OfflineFilterState())
    val filter: StateFlow<OfflineFilterState> = _filter.asStateFlow()

    val offlineGridState = LazyGridState()
    val offlineListState = LazyListState()
    val queueListState = LazyListState()

    fun selectTab(tab: Int) {
        _selectedTab.value = tab
    }

    fun updateSearchQuery(q: String) {
        _filter.update { it.copy(query = q) }
    }

    fun setSortOrder(order: OfflineSortOrder) {
        _filter.update { it.copy(sortOrder = order) }
    }

    fun toggleSortDirection() {
        _filter.update { it.copy(sortDesc = !it.sortDesc) }
    }

    fun toggleSubtitledOnly() {
        _filter.update { it.copy(subtitledOnly = !it.subtitledOnly) }
    }

    fun selectVaFilter(va: String?) {
        _filter.update { it.copy(selectedVa = if (it.selectedVa == va) null else va) }
    }

    fun selectTagFilter(tag: String?) {
        _filter.update { it.copy(selectedTag = if (it.selectedTag == tag) null else tag) }
    }

    fun toggleGridListMode() {
        _filter.update { it.copy(isListMode = !it.isListMode) }
    }

    fun clearFilters() {
        _filter.update {
            it.copy(
                query = "",
                subtitledOnly = false,
                selectedVa = null,
                selectedTag = null
            )
        }
    }

    init {
        viewModelScope.launch {
            _translateTitles.value = configRepository.current().translateTitlesDefault
            rescan()
        }
    }

    fun rescan(silent: Boolean = false, forceFull: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _isScanning.value = true
            val works = offlineScannerRepository.rescan(forceFull = forceFull)
            if (_translateTitles.value) translateOffline(works)
            if (!silent) _isScanning.value = false
        }
    }

    fun toggleTranslateTitles() {
        val next = !_translateTitles.value
        _translateTitles.value = next
        if (next) {
            viewModelScope.launch { translateOffline(offlineWorks.value) }
        }
    }

    private suspend fun translateOffline(works: List<OfflineWorkBundle>) {
        val cfg = configRepository.current()
        val lang = if (cfg.subtitleTranslateTarget == "off") "en" else cfg.subtitleTranslateTarget
        val map = translatorClient.translateTexts(works.map { it.work.title }, lang)
        _translatedMap.update { it + map }
    }

    fun playOfflineWork(bundle: OfflineWorkBundle) {
        if (bundle.audioTracks.isNotEmpty()) {
            playbackController.playWork(bundle.work, bundle.audioTracks, 0)
        }
    }

    fun deleteOfflineWork(workId: Long) {
        viewModelScope.launch { offlineScannerRepository.deleteOfflineWork(workId) }
    }

    fun pauseTask(id: String) = viewModelScope.launch { coordinator.pauseTask(id) }
    fun retryOrResumeTask(id: String) = viewModelScope.launch { coordinator.retryOrResumeTask(id) }
    fun cancelTask(id: String) = viewModelScope.launch { coordinator.cancelTask(id) }
    fun pauseAll() = viewModelScope.launch { coordinator.pauseAll() }
    fun resumeAll() = viewModelScope.launch { coordinator.resumeAll() }
    fun clearFinished() = viewModelScope.launch { coordinator.clearFinished() }
    fun cancelAll() = viewModelScope.launch { coordinator.cancelAll() }
    fun deleteAll() = viewModelScope.launch { coordinator.deleteAll() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    onOpenWork: (Long, Boolean) -> Unit,
    onToast: (String) -> Unit,
    viewModel: DownloadsViewModel = hiltViewModel()
) {
    val palette = LocalOmakoPalette.current
    val offlineWorks by viewModel.offlineWorks.collectAsState()
    val tasks by viewModel.tasks.collectAsState(initial = emptyList())
    val batch by viewModel.batchProgress.collectAsState()
    val config by viewModel.configFlow.collectAsState(initial = com.omako.asmr.core.config.AppConfig())
    val translateTitles by viewModel.translateTitles.collectAsState()
    val translatedMap by viewModel.translatedMap.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()

    val selectedTab by viewModel.selectedTab.collectAsState()
    val filter by viewModel.filter.collectAsState()
    var deleteConfirmTarget by remember { mutableStateOf<OfflineWorkBundle?>(null) }
    var confirmQueueAction by remember { mutableStateOf<String?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showVaMenu by remember { mutableStateOf(false) }
    var showTagMenu by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    val availableVas = remember(offlineWorks) {
        offlineWorks
            .flatMap { it.work.vas }
            .map { it.name.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    val availableTags = remember(offlineWorks) {
        offlineWorks
            .flatMap { bundle ->
                bundle.work.tags.map { tag ->
                    tag.localizedName?.takeIf { it.isNotBlank() }
                        ?: TagLocalizer.localize(tag.id.toInt(), tag.name)
                }.distinct()
            }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    val filteredOfflineWorks = remember(offlineWorks, filter, translatedMap) {
        filterAndSortOfflineWorks(offlineWorks, filter, translatedMap)
    }

    DisposableEffect(lifecycleOwner) {
        var skipFirstResume = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (skipFirstResume) {
                    skipFirstResume = false
                } else if (viewModel.offlineWorks.value.isEmpty()) {
                    viewModel.rescan(silent = true, forceFull = false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    confirmQueueAction?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmQueueAction = null },
            containerColor = palette.bgElevated,
            title = {
                Text(
                    if (action == "cancel_all") "Cancel All Downloads?" else "Delete All Queue Tasks?",
                    color = palette.textPrimary
                )
            },
            text = {
                Text(
                    if (action == "cancel_all") "Active and queued downloads will be cancelled."
                    else "All tasks in the download queue list will be removed.",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (action == "cancel_all") {
                        viewModel.cancelAll()
                        onToast("Cancelled all downloads")
                    } else {
                        viewModel.deleteAll()
                        onToast("Deleted queue tasks")
                    }
                    confirmQueueAction = null
                }) { Text("Confirm", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmQueueAction = null }) { Text("Back", color = palette.textSecondary) }
            }
        )
    }

    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            containerColor = palette.bgElevated,
            title = { Text("Delete Offline Work?", color = palette.textPrimary) },
            text = { Text("Delete ${target.work.rjCode} (${target.work.title}) from Downloads storage?", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteOfflineWork(target.work.id)
                    deleteConfirmTarget = null
                    onToast("Deleted ${target.work.rjCode}")
                }) { Text("Delete", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgMain)
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = palette.bgSidebar,
            contentColor = palette.accent,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = palette.accent
                )
            }
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { viewModel.selectTab(0) },
                text = { Text("Offline Library (${offlineWorks.size})", fontSize = 13.sp) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { viewModel.selectTab(1) },
                text = {
                    val active = tasks.count { it.status == DownloadStatus.QUEUED || it.status == DownloadStatus.DOWNLOADING }
                    Text("Queue ($active / ${tasks.size})", fontSize = 13.sp)
                }
            )
        }

        if (batch.activeCount > 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "Downloading ${batch.activeCount} file(s)",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${batch.percent}% • ${formatMb(batch.doneBytes)} / ${formatMb(batch.totalBytes)} MB",
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (batch.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = palette.accent,
                    trackColor = palette.border
                )
            }
        }

        if (selectedTab == 0) {
            // Pill Search Bar for Offline Catalog
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = palette.bgSurface,
                    shape = RoundedCornerShape(26.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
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
                            if (filter.query.isEmpty()) {
                                Text(
                                    text = "Search RJ, title, VA, tag, circle...",
                                    color = palette.textMuted,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = filter.query,
                                onValueChange = { viewModel.updateSearchQuery(it) },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.textPrimary, fontSize = 13.sp),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (filter.hasActiveFilters) {
                            IconButton(
                                onClick = { viewModel.clearFilters() },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear filters", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                Surface(
                    color = palette.bgSurface,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable {
                            viewModel.rescan(forceFull = true)
                            onToast("Rescanned offline library")
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = palette.accent, modifier = Modifier.size(19.dp))
                    }
                }
            }

            // Borderless Filter Pills Row (matches Online Catalog style)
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
                        FilterPillButton(
                            text = filter.sortOrder.label,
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
                            OfflineSortOrder.entries.forEach { ord ->
                                DropdownMenuItem(
                                    text = { Text(ord.label, color = if (filter.sortOrder == ord) palette.accent else palette.textPrimary) },
                                    onClick = {
                                        showSortMenu = false
                                        viewModel.setSortOrder(ord)
                                    }
                                )
                            }
                        }
                    }

                    FilterPillButton(
                        text = if (filter.sortDesc) "Desc" else "Asc",
                        selected = true,
                        icon = if (filter.sortDesc) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                        onClick = { viewModel.toggleSortDirection() },
                        selectedBg = palette.bgElevated,
                        selectedFg = palette.textPrimary
                    )

                    FilterPillButton(
                        text = "Subtitled",
                        selected = filter.subtitledOnly,
                        onClick = { viewModel.toggleSubtitledOnly() },
                        selectedBg = palette.accentDim,
                        selectedFg = palette.accent
                    )

                    if (availableVas.isNotEmpty()) {
                        OfflineCategoryFilterMenu(
                            defaultLabel = "VA",
                            clearLabel = "All VAs",
                            selectedValue = filter.selectedVa,
                            items = availableVas,
                            expanded = showVaMenu,
                            onExpandedChange = { showVaMenu = it },
                            onSelect = { viewModel.selectVaFilter(it) }
                        )
                    }

                    if (availableTags.isNotEmpty()) {
                        OfflineCategoryFilterMenu(
                            defaultLabel = "Tags",
                            clearLabel = "All Tags",
                            selectedValue = filter.selectedTag,
                            items = availableTags,
                            expanded = showTagMenu,
                            onExpandedChange = { showTagMenu = it },
                            onSelect = { viewModel.selectTagFilter(it) }
                        )
                    }

                    FilterPillButton(
                        text = "Translate",
                        selected = translateTitles,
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
                        imageVector = if (filter.isListMode) Icons.Default.GridView else Icons.AutoMirrored.Filled.ViewList,
                        contentDescription = "Toggle Grid/List",
                        tint = palette.accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (filter.hasActiveFilters) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Showing ${filteredOfflineWorks.size} of ${offlineWorks.size}",
                        color = palette.accent,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { viewModel.clearFilters() }) {
                        Text("Reset", color = palette.accentDuo, fontSize = 12.sp)
                    }
                }
            }

            PullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = { viewModel.rescan(forceFull = true) },
                modifier = Modifier.fillMaxSize()
            ) {
                if (offlineWorks.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.Download,
                        title = "No downloaded works yet",
                        subtitle = "Downloaded audio & bonus images will appear here for offline playback.",
                        actionLabel = "Rescan Folder",
                        onAction = { viewModel.rescan(forceFull = true); onToast("Rescanned offline library") }
                    )
                } else if (filteredOfflineWorks.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.SearchOff,
                        title = "No matching offline works",
                        subtitle = "Try a different keyword or clear active filters.",
                        actionLabel = "Reset Filters",
                        onAction = { viewModel.clearFilters() }
                    )
                } else if (filter.isListMode) {
                    LazyColumn(
                        state = viewModel.offlineListState,
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredOfflineWorks, key = { it.work.id }) { bundle ->
                            OfflineWorkCardItem(
                                bundle = bundle,
                                displayTitle = if (translateTitles) {
                                    translatedMap[bundle.work.title] ?: bundle.work.title
                                } else bundle.work.title,
                                blurCovers = config.blurCovers,
                                isListMode = true,
                                onOpenWork = { onOpenWork(bundle.work.id, true) },
                                onPlayAll = { viewModel.playOfflineWork(bundle) },
                                onFilterByCircle = { circle -> viewModel.updateSearchQuery(circle) },
                                onDelete = { deleteConfirmTarget = bundle },
                                onToast = onToast
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        state = viewModel.offlineGridState,
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(filteredOfflineWorks, key = { it.work.id }) { bundle ->
                            OfflineWorkCardItem(
                                bundle = bundle,
                                displayTitle = if (translateTitles) {
                                    translatedMap[bundle.work.title] ?: bundle.work.title
                                } else bundle.work.title,
                                blurCovers = config.blurCovers,
                                isListMode = false,
                                onOpenWork = { onOpenWork(bundle.work.id, true) },
                                onPlayAll = { viewModel.playOfflineWork(bundle) },
                                onFilterByCircle = { circle -> viewModel.updateSearchQuery(circle) },
                                onDelete = { deleteConfirmTarget = bundle },
                                onToast = onToast
                            )
                        }
                    }
                }
            }
        } else {
            // Queue controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSurface)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                TextButton(onClick = { viewModel.pauseAll() }) { Text("Pause All", color = palette.warning, fontSize = 11.sp) }
                TextButton(onClick = { viewModel.resumeAll() }) { Text("Resume", color = palette.accent, fontSize = 11.sp) }
                TextButton(onClick = { viewModel.clearFinished() }) { Text("Clear Done", color = palette.textSecondary, fontSize = 11.sp) }
                TextButton(onClick = { confirmQueueAction = "cancel_all" }) { Text("Cancel All", color = palette.danger, fontSize = 11.sp) }
                TextButton(onClick = { confirmQueueAction = "delete_all" }) { Text("Delete All", color = palette.danger, fontSize = 11.sp) }
            }

            if (tasks.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.DownloadDone,
                    title = "Download queue is empty",
                    subtitle = "Select files from any work to queue them here."
                )
            } else {
                LazyColumn(
                    state = viewModel.queueListState,
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(tasks, key = { it.id }) { task ->
                        DownloadTaskRow(
                            task = task,
                            onPause = { viewModel.pauseTask(task.id) },
                            onRetryOrResume = { viewModel.retryOrResumeTask(task.id) },
                            onCancel = { viewModel.cancelTask(task.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadTaskRow(
    task: DownloadTask,
    onPause: () -> Unit,
    onRetryOrResume: () -> Unit,
    onCancel: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    val statusColor = when (task.status) {
        DownloadStatus.COMPLETED -> palette.success
        DownloadStatus.DOWNLOADING -> palette.accent
        DownloadStatus.QUEUED -> palette.textSecondary
        DownloadStatus.PAUSED -> palette.warning
        DownloadStatus.FAILED, DownloadStatus.CANCELLED -> palette.danger
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(palette.bgSurface)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = task.trackTitle,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${task.rjCode} • ${task.workTitle}",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PillBadge(text = task.status.name, bg = palette.bgElevated, fg = statusColor)
        }

        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { task.progressFraction },
            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
            color = statusColor,
            trackColor = palette.border
        )

        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${formatMb(task.bytesDone)} / ${formatMb(task.bytesTotal)} MB" +
                    (task.errorMessage?.let { " • $it" } ?: ""),
                color = palette.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row {
                if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.QUEUED) {
                    IconButton(onClick = onPause, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause", tint = palette.warning, modifier = Modifier.size(18.dp))
                    }
                }
                if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.FAILED || task.status == DownloadStatus.CANCELLED) {
                    IconButton(onClick = onRetryOrResume, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Retry/Resume", tint = palette.accent, modifier = Modifier.size(18.dp))
                    }
                }
                if (task.status != DownloadStatus.COMPLETED && task.status != DownloadStatus.CANCELLED) {
                    IconButton(onClick = onCancel, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Cancel, contentDescription = "Cancel", tint = palette.danger, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

private fun formatMb(bytes: Long): String = "%.1f".format(bytes / (1024.0 * 1024.0))

@Composable
private fun OfflineCategoryFilterMenu(
    defaultLabel: String,
    clearLabel: String,
    selectedValue: String?,
    items: List<Pair<String, Int>>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (String?) -> Unit
) {
    val palette = LocalOmakoPalette.current
    Box {
        FilterPillButton(
            text = selectedValue ?: defaultLabel,
            selected = selectedValue != null,
            onClick = { onExpandedChange(true) },
            selectedBg = palette.accentDim,
            selectedFg = palette.accent
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { onExpandedChange(false) },
            modifier = Modifier.background(palette.bgElevated)
        ) {
            if (selectedValue != null) {
                DropdownMenuItem(
                    text = { Text(clearLabel, color = palette.accentDuo) },
                    onClick = {
                        onExpandedChange(false)
                        onSelect(null)
                    }
                )
            }
            items.forEach { (itemName, count) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            "$itemName ($count)",
                            color = if (selectedValue == itemName) palette.accent else palette.textPrimary
                        )
                    },
                    onClick = {
                        onExpandedChange(false)
                        onSelect(itemName)
                    }
                )
            }
        }
    }
}

@Composable
private fun OfflineWorkCardItem(
    bundle: OfflineWorkBundle,
    displayTitle: String,
    blurCovers: Boolean,
    isListMode: Boolean,
    onOpenWork: () -> Unit,
    onPlayAll: () -> Unit,
    onFilterByCircle: (String) -> Unit,
    onDelete: () -> Unit,
    onToast: (String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    val circle = bundle.work.circleName.takeIf { it.isNotBlank() }
    Box {
        WorkCard(
            work = bundle.work,
            isSaved = true,
            blurCovers = blurCovers,
            displayTitle = displayTitle,
            isListMode = isListMode,
            onClick = onOpenWork,
            onPlayAll = onPlayAll,
            onFilterByCircle = circle?.let { c -> { onFilterByCircle(c) } },
            onToast = onToast
        )
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp)
                .size(28.dp)
        ) {
            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.danger, modifier = Modifier.size(16.dp))
        }
    }
}
