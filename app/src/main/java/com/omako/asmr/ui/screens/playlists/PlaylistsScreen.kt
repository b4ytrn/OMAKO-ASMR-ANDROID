package com.omako.asmr.ui.screens.playlists

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.data.repository.PlaylistRepository
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.PlaylistItem
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.download.DownloadQueueCoordinator
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.EmptyStateView
import com.omako.asmr.ui.components.WorkCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PlaylistsUiState(
    val playlists: List<PlaylistItem> = emptyList(),
    val selectedPlaylist: PlaylistItem? = null,
    val works: List<WorkItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val translateTitles: Boolean = false,
    val translatedMap: Map<String, String> = emptyMap(),
    val isLoading: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class PlaylistsViewModel @Inject constructor(
    private val playlistRepository: PlaylistRepository,
    private val workDetailRepository: WorkDetailRepository,
    private val playbackController: PlaybackController,
    private val downloadCoordinator: DownloadQueueCoordinator,
    private val configRepository: ConfigRepository,
    private val translatorClient: GoogleTranslatorClient,
    offlineScannerRepository: OfflineScannerRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlaylistsUiState())
    val uiState: StateFlow<PlaylistsUiState> = _uiState.asStateFlow()

    val savedIdsFlow = offlineScannerRepository.savedWorkIds
    val configFlow = configRepository.configFlow
    val playlistsListState = LazyListState()
    val worksGridState = LazyGridState()

    init {
        viewModelScope.launch {
            _uiState.update { it.copy(translateTitles = configRepository.current().translateTitlesDefault) }
            loadPlaylists()
        }
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            runCatching { playlistRepository.getPlaylists() }
                .onSuccess { list -> _uiState.update { it.copy(playlists = list, isLoading = false) } }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoading = false, error = "Sign in in Settings to view playlists (${err.localizedMessage})")
                    }
                }
        }
    }

    fun selectPlaylist(playlist: PlaylistItem, page: Int = 1) {
        viewModelScope.launch {
            _uiState.update { it.copy(selectedPlaylist = playlist, isLoading = true, error = null, page = page) }
            runCatching { playlistRepository.getPlaylistWorks(playlist.id, page) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            works = res.works,
                            page = res.currentPage,
                            totalPages = res.totalPages,
                            isLoading = false
                        )
                    }
                    if (_uiState.value.translateTitles) translateLoaded(res.works)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoading = false, error = err.localizedMessage) }
                }
        }
    }

    fun backToList() {
        _uiState.update { it.copy(selectedPlaylist = null, works = emptyList(), error = null) }
    }

    fun toggleTranslateTitles() {
        val next = !_uiState.value.translateTitles
        _uiState.update { it.copy(translateTitles = next) }
        if (next) {
            viewModelScope.launch { translateLoaded(_uiState.value.works) }
        }
    }

    private suspend fun translateLoaded(works: List<WorkItem>) {
        val cfg = configRepository.current()
        val lang = if (cfg.subtitleTranslateTarget == "off") "en" else cfg.subtitleTranslateTarget
        val map = translatorClient.translateTexts(works.map { it.title }, lang)
        _uiState.update { it.copy(translatedMap = it.translatedMap + map) }
    }

    fun createPlaylist(name: String, privacy: Int, description: String, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.createPlaylist(name, privacy, description) }
                .onSuccess { ok ->
                    onToast(if (ok) "Playlist created" else "Failed to create playlist")
                    if (ok) loadPlaylists()
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }

    fun deletePlaylist(playlist: PlaylistItem, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.deletePlaylist(playlist.id) }
                .onSuccess { ok ->
                    onToast(if (ok) "Playlist deleted" else "Failed to delete playlist")
                    if (ok) {
                        if (_uiState.value.selectedPlaylist?.id == playlist.id) {
                            backToList()
                        }
                        loadPlaylists()
                    }
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }

    fun updatePlaylist(
        playlist: PlaylistItem,
        name: String,
        privacy: Int,
        description: String,
        onToast: (String) -> Unit
    ) {
        viewModelScope.launch {
            runCatching { playlistRepository.updatePlaylist(playlist.id, name, privacy, description) }
                .onSuccess { ok ->
                    onToast(if (ok) "Playlist updated" else "Failed to update playlist")
                    if (ok) {
                        _uiState.update { st ->
                            val updatedSelected = if (st.selectedPlaylist?.id == playlist.id) {
                                st.selectedPlaylist.copy(
                                    name = name.trim(),
                                    displayName = name.trim(),
                                    privacy = privacy.coerceIn(0, 2),
                                    description = description.trim()
                                )
                            } else st.selectedPlaylist
                            st.copy(selectedPlaylist = updatedSelected)
                        }
                        loadPlaylists()
                    }
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }

    fun addWorkByRjCode(playlist: PlaylistItem, rawCode: String, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.addWorkByInputToPlaylist(playlist.id, rawCode) }
                .onSuccess { ok ->
                    if (ok) {
                        onToast("Added to ${playlist.displayName}")
                        selectPlaylist(playlist, _uiState.value.page)
                    } else {
                        onToast("Invalid RJ code or failed to add")
                    }
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }

    fun playAll(work: WorkItem, onToast: (String) -> Unit) {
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
                .onFailure { onToast("Failed: ${it.localizedMessage}") }
        }
    }

    fun downloadAll(work: WorkItem, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { workDetailRepository.getWorkDetail(work.id) }
                .onSuccess { bundle ->
                    downloadCoordinator.enqueueAllFromTree(bundle.work, bundle.tree)
                    onToast("Queued ${work.rjCode}")
                }
                .onFailure { onToast("Failed: ${it.localizedMessage}") }
        }
    }

    fun removeFromPlaylist(playlist: PlaylistItem, work: WorkItem, onToast: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { playlistRepository.removeWorkFromPlaylist(playlist.id, work) }
                .onSuccess { ok ->
                    if (ok) {
                        onToast("Removed ${work.rjCode} from ${playlist.displayName}")
                        _uiState.update { st -> st.copy(works = st.works.filterNot { it.id == work.id }) }
                    } else {
                        onToast("Failed to remove from playlist")
                    }
                }
                .onFailure { onToast("Error: ${it.localizedMessage}") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    onOpenWork: (Long, Boolean) -> Unit,
    onToast: (String) -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel()
) {
    val palette = LocalOmakoPalette.current
    val state by viewModel.uiState.collectAsState()
    val savedIds by viewModel.savedIdsFlow.collectAsState()
    val config by viewModel.configFlow.collectAsState(initial = com.omako.asmr.core.config.AppConfig())

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<PlaylistItem?>(null) }
    var deletingPlaylist by remember { mutableStateOf<PlaylistItem?>(null) }
    var showAddWorkDialog by remember { mutableStateOf(false) }
    var rjCodeInput by remember { mutableStateOf("") }

    BackHandler(enabled = state.selectedPlaylist != null) {
        viewModel.backToList()
    }

    if (showCreateDialog) {
        PlaylistEditorDialog(
            dialogTitle = "Create Playlist",
            confirmLabel = "Create",
            initialName = "",
            initialDescription = "",
            initialPrivacy = 0,
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, privacy, desc ->
                viewModel.createPlaylist(name, privacy, desc, onToast)
                showCreateDialog = false
            }
        )
    }

    editingPlaylist?.let { target ->
        PlaylistEditorDialog(
            dialogTitle = "Edit Playlist",
            confirmLabel = "Save",
            initialName = target.displayName,
            initialDescription = target.description,
            initialPrivacy = target.privacy,
            onDismiss = { editingPlaylist = null },
            onConfirm = { name, privacy, desc ->
                viewModel.updatePlaylist(target, name, privacy, desc, onToast)
                editingPlaylist = null
            }
        )
    }

    deletingPlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            containerColor = palette.bgElevated,
            title = { Text("Delete Playlist?", color = palette.textPrimary) },
            text = {
                Text(
                    "Delete \"${target.displayName}\"? This removes the playlist on the server.",
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deletePlaylist(target, onToast)
                    deletingPlaylist = null
                }) { Text("Delete", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    if (showAddWorkDialog && state.selectedPlaylist != null) {
        val selected = state.selectedPlaylist!!
        AlertDialog(
            onDismissRequest = { showAddWorkDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Add Work to Playlist", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = rjCodeInput,
                    onValueChange = { rjCodeInput = it },
                    label = { Text("RJ Code or Work ID (e.g. RJ123456)") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (rjCodeInput.isNotBlank()) {
                        viewModel.addWorkByRjCode(selected, rjCodeInput, onToast)
                        rjCodeInput = ""
                        showAddWorkDialog = false
                    }
                }) { Text("Add", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddWorkDialog = false }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    Scaffold(
        containerColor = palette.bgMain,
        floatingActionButton = {
            if (state.selectedPlaylist == null) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = palette.accent,
                    contentColor = palette.bgMain
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Create Playlist")
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (state.selectedPlaylist == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(palette.bgSidebar).padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Playlists", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { viewModel.loadPlaylists() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = palette.accent)
                    }
                }

                PullToRefreshBox(
                    isRefreshing = state.isLoading && state.playlists.isNotEmpty(),
                    onRefresh = { viewModel.loadPlaylists() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    when {
                        state.isLoading && state.playlists.isEmpty() -> CircularProgressIndicator(color = palette.accent, modifier = Modifier.align(Alignment.Center))
                        state.error != null -> EmptyStateView(
                            icon = Icons.Default.PlaylistPlay,
                            title = "Could not load playlists",
                            subtitle = state.error,
                            actionLabel = "Retry",
                            onAction = { viewModel.loadPlaylists() },
                            isError = true
                        )
                        state.playlists.isEmpty() -> EmptyStateView(
                            icon = Icons.Default.PlaylistPlay,
                            title = "No playlists yet",
                            subtitle = "Create a playlist with the + button below.",
                            actionLabel = "Refresh",
                            onAction = { viewModel.loadPlaylists() }
                        )
                        else -> {
                            LazyColumn(
                                state = viewModel.playlistsListState,
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(state.playlists, key = { it.id }) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.bgSurface)
                                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                                            .clickable { viewModel.selectPlaylist(pl) }
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.displayName, color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                            val privacyLabel = when (pl.privacy) {
                                                1 -> "Unlisted"
                                                2 -> "Public"
                                                else -> "Private"
                                            }
                                            Text(
                                                text = if (pl.isSystem) "${pl.worksCount} works" else "${pl.worksCount} works • $privacyLabel",
                                                color = palette.textSecondary,
                                                fontSize = 12.sp
                                            )
                                            if (pl.description.isNotBlank()) {
                                                Text(
                                                    text = pl.description,
                                                    color = palette.textMuted,
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        if (!pl.isSystem) {
                                            IconButton(onClick = { editingPlaylist = pl }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = palette.accent)
                                            }
                                            IconButton(onClick = { deletingPlaylist = pl }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = palette.danger)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val selected = state.selectedPlaylist!!
                Row(
                    modifier = Modifier.fillMaxWidth().background(palette.bgSidebar).padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.backToList() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = palette.textPrimary)
                    }
                    Text(selected.displayName, color = palette.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (!selected.isSystem) {
                        IconButton(onClick = { showAddWorkDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add Work", tint = palette.accent)
                        }
                        IconButton(onClick = { editingPlaylist = selected }) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Playlist", tint = palette.textSecondary)
                        }
                    }
                    FilterChip(
                        selected = state.translateTitles,
                        onClick = { viewModel.toggleTranslateTitles() },
                        label = { Text("Translate", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.bgSurface,
                            selectedContainerColor = palette.accentDim,
                            selectedLabelColor = palette.accent
                        )
                    )
                }

                PullToRefreshBox(
                    isRefreshing = state.isLoading && state.works.isNotEmpty(),
                    onRefresh = { viewModel.selectPlaylist(selected, state.page) },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    if (state.isLoading && state.works.isEmpty()) {
                        CircularProgressIndicator(color = palette.accent, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyVerticalGrid(
                            state = viewModel.worksGridState,
                            columns = GridCells.Adaptive(minSize = 160.dp),
                            contentPadding = PaddingValues(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(state.works, key = { it.id }) { work ->
                                val titleToShow = if (state.translateTitles) {
                                    state.translatedMap[work.title] ?: work.title
                                } else work.title

                                WorkCard(
                                    work = work,
                                    isSaved = savedIds.contains(work.id),
                                    blurCovers = config.blurCovers,
                                    displayTitle = titleToShow,
                                    isListMode = false,
                                    onClick = { onOpenWork(work.id, false) },
                                    onPlayAll = { viewModel.playAll(work, onToast) },
                                    onDownloadAll = { viewModel.downloadAll(work, onToast) },
                                    onRemoveFromPlaylist = if (!selected.isSystem) {
                                        { viewModel.removeFromPlaylist(selected, work, onToast) }
                                    } else null,
                                    onToast = onToast
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().background(palette.bgSidebar).padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = { if (state.page > 1) viewModel.selectPlaylist(selected, state.page - 1) },
                        enabled = state.page > 1
                    ) { Text("Prev", color = if (state.page > 1) palette.accent else palette.textMuted) }
                    Text("Page ${state.page} / ${state.totalPages}", color = palette.textPrimary, fontSize = 12.sp)
                    TextButton(
                        onClick = { if (state.page < state.totalPages) viewModel.selectPlaylist(selected, state.page + 1) },
                        enabled = state.page < state.totalPages
                    ) { Text("Next", color = if (state.page < state.totalPages) palette.accent else palette.textMuted) }
                }
            }
        }
    }
}

@Composable
private fun PlaylistEditorDialog(
    dialogTitle: String,
    confirmLabel: String,
    initialName: String,
    initialDescription: String,
    initialPrivacy: Int,
    onDismiss: () -> Unit,
    onConfirm: (name: String, privacy: Int, description: String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    var name by remember(initialName) { mutableStateOf(initialName) }
    var desc by remember(initialDescription) { mutableStateOf(initialDescription) }
    var privacy by remember(initialPrivacy) { mutableIntStateOf(initialPrivacy) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = { Text(dialogTitle, color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description") }
                )
                val options = listOf(0 to "Private", 1 to "Unlisted", 2 to "Public")
                options.forEach { (code, label) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { privacy = code }
                    ) {
                        RadioButton(selected = privacy == code, onClick = { privacy = code })
                        Text(label, color = palette.textPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank()) {
                    onConfirm(name, privacy, desc)
                }
            }) { Text(confirmLabel, color = palette.accent) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) }
        }
    )
}
