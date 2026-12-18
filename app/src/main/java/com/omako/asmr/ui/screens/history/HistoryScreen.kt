package com.omako.asmr.ui.screens.history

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.HistoryRepository
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.PlaybackHistoryItem
import com.omako.asmr.domain.parser.LocalAudioDurationReader
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.ui.components.EmptyStateView
import com.omako.asmr.ui.components.PillBadge
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val offlineScannerRepository: OfflineScannerRepository,
    private val workDetailRepository: WorkDetailRepository,
    private val playbackController: PlaybackController,
    private val configRepository: ConfigRepository,
    private val translatorClient: GoogleTranslatorClient
) : ViewModel() {

    val listState = LazyListState()

    val historyFlow = historyRepository.observeHistory()
    val savedIdsFlow = offlineScannerRepository.savedWorkIds
    val configFlow = configRepository.configFlow

    private val _translateTitles = MutableStateFlow(false)
    val translateTitles: StateFlow<Boolean> = _translateTitles.asStateFlow()

    private val _translatedMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val translatedMap: StateFlow<Map<String, String>> = _translatedMap.asStateFlow()

    init {
        viewModelScope.launch {
            _translateTitles.value = configRepository.current().translateTitlesDefault
        }
    }

    fun toggleTranslateTitles(items: List<PlaybackHistoryItem>) {
        val next = !_translateTitles.value
        _translateTitles.value = next
        if (next) {
            viewModelScope.launch {
                val cfg = configRepository.current()
                val lang = if (cfg.subtitleTranslateTarget == "off") "en" else cfg.subtitleTranslateTarget
                val map = translatorClient.translateTexts(items.map { it.title }, lang)
                _translatedMap.update { it + map }
            }
        }
    }

    fun resumeWork(item: PlaybackHistoryItem, fromStart: Boolean, onToast: (String) -> Unit) {
        viewModelScope.launch {
            val offline = offlineScannerRepository.getBundle(item.workId)
            val bundleResult = if (offline != null) {
                Result.success(Triple(offline.work, offline.audioTracks, true))
            } else {
                runCatching {
                    val b = workDetailRepository.getWorkDetail(item.workId)
                    Triple(b.work, b.audioTracks, false)
                }
            }
            bundleResult.onSuccess { (work, tracks, _) ->
                if (tracks.isEmpty()) {
                    onToast("No audio tracks found")
                    return@onSuccess
                }
                val idx = tracks.indexOfFirst {
                    it.relPath == item.lastTrackRelPath || it.title == item.lastTrackTitle
                }.coerceAtLeast(0)
                val pos = if (fromStart) 0L else item.positionMs
                playbackController.playWork(work, tracks, idx, pos)
            }.onFailure {
                onToast("Failed to resume: ${it.localizedMessage}")
            }
        }
    }

    fun removeItem(workId: Long) = viewModelScope.launch { historyRepository.remove(workId) }
    fun clearAll() = viewModelScope.launch { historyRepository.clearAll() }
}

@Composable
fun HistoryScreen(
    onOpenWork: (Long, Boolean) -> Unit,
    onToast: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    val palette = LocalOmakoPalette.current
    val history by viewModel.historyFlow.collectAsState(initial = emptyList())
    val savedIds by viewModel.savedIdsFlow.collectAsState()
    val config by viewModel.configFlow.collectAsState(initial = com.omako.asmr.core.config.AppConfig())
    val translateTitles by viewModel.translateTitles.collectAsState()
    val translatedMap by viewModel.translatedMap.collectAsState()
    var showClearConfirm by remember { mutableStateOf(false) }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = palette.bgElevated,
            title = { Text("Clear Playback History?", color = palette.textPrimary) },
            text = { Text("Remove all ${history.size} items from playback history?", color = palette.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAll()
                    showClearConfirm = false
                    onToast("Cleared history")
                }) { Text("Clear All", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgMain)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.bgSidebar)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Playback History", color = palette.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = translateTitles,
                    onClick = { viewModel.toggleTranslateTitles(history) },
                    label = { Text("Translate", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = palette.bgSurface,
                        selectedContainerColor = palette.accentDim,
                        selectedLabelColor = palette.accent
                    )
                )
                IconButton(
                    onClick = { if (history.isNotEmpty()) showClearConfirm = true }
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear All", tint = palette.danger)
                }
            }
        }

        if (history.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.History,
                title = "No playback history yet",
                subtitle = "Works you play will appear here so you can resume anytime."
            )
        } else {
            LazyColumn(
                state = viewModel.listState,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(history, key = { it.workId }) { item ->
                    val isSaved = savedIds.contains(item.workId)
                    val titleToShow = if (translateTitles) translatedMap[item.title] ?: item.title else item.title
                    var showMenu by remember { mutableStateOf(false) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.bgSurface)
                            .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                            .clickable { viewModel.resumeWork(item, fromStart = false, onToast = onToast) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = item.mainCoverUrl.ifBlank { item.samCoverUrl },
                            contentDescription = titleToShow,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .width(96.dp)
                                .height(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.bgElevated)
                                .then(if (config.blurCovers) Modifier.blur(14.dp) else Modifier)
                                .clickable { onOpenWork(item.workId, isSaved) }
                        )

                        Spacer(Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                PillBadge(item.rjCode, palette.bgElevated, palette.accent)
                                if (item.hasSubtitle) PillBadge("SUB", palette.bgElevated, palette.subtitle)
                                if (isSaved) PillBadge("SAVED", palette.success, palette.bgMain)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = titleToShow,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.lastTrackTitle,
                                color = palette.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            val frac = if (item.durationMs > 0L) {
                                (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = palette.accent,
                                trackColor = palette.border
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "▶ ${LocalAudioDurationReader.formatDurationMs(item.positionMs)} / ${LocalAudioDurationReader.formatDurationMs(item.durationMs)}",
                                color = palette.accent,
                                fontSize = 11.sp
                            )
                        }

                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More", tint = palette.textSecondary)
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                modifier = Modifier.background(palette.bgElevated)
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Resume", color = palette.textPrimary) },
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, tint = palette.accent) },
                                    onClick = { showMenu = false; viewModel.resumeWork(item, fromStart = false, onToast = onToast) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Play from Start", color = palette.textPrimary) },
                                    onClick = { showMenu = false; viewModel.resumeWork(item, fromStart = true, onToast = onToast) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Open Details", color = palette.textPrimary) },
                                    onClick = { showMenu = false; onOpenWork(item.workId, isSaved) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Remove", color = palette.danger) },
                                    onClick = { showMenu = false; viewModel.removeItem(item.workId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
