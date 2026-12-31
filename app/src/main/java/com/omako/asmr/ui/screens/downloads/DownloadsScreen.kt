package com.omako.asmr.ui.screens.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.omako.asmr.download.DownloadQueueCoordinator
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.EmptyStateView
import com.omako.asmr.ui.components.PillBadge
import com.omako.asmr.ui.components.WorkCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    val offlineGridState = LazyGridState()
    val queueListState = LazyListState()

    fun selectTab(tab: Int) {
        _selectedTab.value = tab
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
    var deleteConfirmTarget by remember { mutableStateOf<OfflineWorkBundle?>(null) }
    var confirmQueueAction by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current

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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = translateTitles,
                    onClick = { viewModel.toggleTranslateTitles() },
                    label = { Text("Translate Titles", fontSize = 12.sp) },
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.bgSurface,
                        selectedContainerColor = palette.accentDim,
                        selectedLabelColor = palette.accent
                    )
                )
                IconButton(onClick = { viewModel.rescan(forceFull = true); onToast("Rescanned offline library") }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Rescan", tint = palette.accent)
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
                } else {
                    LazyVerticalGrid(
                        state = viewModel.offlineGridState,
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(offlineWorks, key = { it.work.id }) { bundle ->
                            val titleToShow = if (translateTitles) {
                                translatedMap[bundle.work.title] ?: bundle.work.title
                            } else bundle.work.title

                            Box {
                                WorkCard(
                                    work = bundle.work,
                                    isSaved = true,
                                    blurCovers = config.blurCovers,
                                    displayTitle = titleToShow,
                                    isListMode = false,
                                    onClick = { onOpenWork(bundle.work.id, true) },
                                    onPlayAll = { viewModel.playOfflineWork(bundle) },
                                    onToast = onToast
                                )
                                IconButton(
                                    onClick = { deleteConfirmTarget = bundle },
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(28.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.danger, modifier = Modifier.size(16.dp))
                                }
                            }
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
