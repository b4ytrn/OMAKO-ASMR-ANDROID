package com.omako.asmr.ui.screens.player

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.domain.parser.LocalAudioDurationReader
import com.omako.asmr.player.FloatingLyricOverlayService
import com.omako.asmr.player.LoopMode
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.player.SleepTimerAction
import kotlinx.coroutines.launch

@Composable
fun FullPlayerScreen(
    playbackController: PlaybackController,
    configRepository: ConfigRepository,
    onOpenFx: () -> Unit,
    onClose: () -> Unit,
    onToast: (String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    val playerState by playbackController.state.collectAsState()
    val config by configRepository.configFlow.collectAsState(initial = AppConfig())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Cover+Controls, 1 = Lyrics, 2 = Queue
    var showSleepDialog by remember { mutableStateOf(false) }

    val work = playerState.currentWork
    val track = playerState.currentTrack

    if (showSleepDialog) {
        SleepTimerDialog(
            active = playerState.sleepTimer.active,
            remainingSec = playerState.sleepTimer.remainingSeconds,
            onStart = { mins, action ->
                playbackController.startSleepTimer(mins, action)
                showSleepDialog = false
                onToast("Sleep timer set: $mins min (${action.name.lowercase()})")
            },
            onCancelTimer = {
                playbackController.cancelSleepTimer()
                showSleepDialog = false
                onToast("Sleep timer cancelled")
            },
            onDismiss = { showSleepDialog = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgMain)
    ) {
        // Blurred ambient cover backdrop
        if (!work?.mainCoverUrl.isNullOrBlank()) {
            AsyncImage(
                model = work?.mainCoverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(40.dp)
                    .alpha(0.24f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(palette.bgMain.copy(alpha = 0.65f), palette.bgMain.copy(alpha = 0.94f))
                    )
                )
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = work?.rjCode ?: "Now Playing",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = work?.title ?: "",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = {
                    if (!Settings.canDrawOverlays(context)) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                        context.startActivity(intent)
                        onToast("Grant 'Display over other apps' permission")
                    } else {
                        val next = !config.floatingLyricsEnabled
                        scope.launch { configRepository.update { it.copy(floatingLyricsEnabled = next) } }
                        val svcIntent = Intent(context, FloatingLyricOverlayService::class.java)
                        if (next) context.startService(svcIntent) else context.stopService(svcIntent)
                    }
                }) {
                    Icon(
                        Icons.Default.PictureInPictureAlt,
                        contentDescription = "Floating Desktop Lyrics",
                        tint = if (config.floatingLyricsEnabled) palette.accent else palette.textSecondary
                    )
                }
                IconButton(onClick = { showSleepDialog = true }) {
                    Icon(
                        Icons.Default.Bedtime,
                        contentDescription = "Sleep Timer",
                        tint = if (playerState.sleepTimer.active) palette.warning else palette.textSecondary
                    )
                }
            }

            if (playerState.sleepTimer.active) {
                val rem = playerState.sleepTimer.remainingSeconds
                Text(
                    text = "Sleep Timer: %02d:%02d (%s)".format(rem / 60, rem % 60, playerState.sleepTimer.action.name.lowercase()),
                    color = palette.warning,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                )
            }

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = palette.accent
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Player", fontSize = 12.sp) })
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Lyrics", fontSize = 12.sp) },
                    icon = { Icon(Icons.Default.Lyrics, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (selectedTab) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            AsyncImage(
                                model = work?.mainCoverUrl ?: work?.samCoverUrl,
                                contentDescription = work?.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(236.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.bgSurface)
                                    .border(1.dp, palette.border, RoundedCornerShape(18.dp))
                                    .then(if (config.blurCovers) Modifier.blur(24.dp) else Modifier)
                            )

                            Spacer(Modifier.height(16.dp))

                            Text(
                                text = track?.title ?: "No track loaded",
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = work?.circleName ?: "",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val activeLine = playerState.lrcDocument?.lines?.getOrNull(playerState.activeLyricIndex)
                            if (activeLine != null) {
                                Spacer(Modifier.height(14.dp))
                                Surface(
                                    color = palette.bgSurface.copy(alpha = 0.88f),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                        .clickable { selectedTab = 1 }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        if (config.lyricsMode != "translated") {
                                            Text(
                                                text = activeLine.text,
                                                color = palette.textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                lineHeight = 21.sp,
                                                textAlign = TextAlign.Center,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        val trans = activeLine.translatedText
                                        if (config.lyricsMode != "original" && !trans.isNullOrBlank() && trans != activeLine.text) {
                                            Text(
                                                text = trans,
                                                color = palette.accent,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                lineHeight = 20.sp,
                                                textAlign = TextAlign.Center,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        val doc = playerState.lrcDocument
                        val listState = rememberLazyListState()
                        LaunchedEffect(playerState.activeLyricIndex) {
                            val idx = playerState.activeLyricIndex
                            if (idx >= 0) {
                                listState.animateScrollToItem((idx - 2).coerceAtLeast(0))
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            // Lyrics toolbar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(palette.bgSurface.copy(alpha = 0.7f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Offset controls
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            configRepository.update { it.copy(subtitleOffsetMs = (it.subtitleOffsetMs - 250).coerceIn(-5000, 5000)) }
                                        }
                                    }) { Text("-250ms", color = palette.accent, fontSize = 11.sp) }
                                    Text("${config.subtitleOffsetMs}ms", color = palette.textPrimary, fontSize = 11.sp)
                                    TextButton(onClick = {
                                        scope.launch {
                                            configRepository.update { it.copy(subtitleOffsetMs = (it.subtitleOffsetMs + 250).coerceIn(-5000, 5000)) }
                                        }
                                    }) { Text("+250ms", color = palette.accent, fontSize = 11.sp) }
                                }

                                // Font size & Mode
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        scope.launch {
                                            configRepository.update { it.copy(lyricsFontSizeSp = (it.lyricsFontSizeSp - 2).coerceIn(10, 28)) }
                                        }
                                    }) { Text("A-", color = palette.textPrimary, fontSize = 12.sp) }
                                    TextButton(onClick = {
                                        scope.launch {
                                            configRepository.update { it.copy(lyricsFontSizeSp = (it.lyricsFontSizeSp + 2).coerceIn(10, 28)) }
                                        }
                                    }) { Text("A+", color = palette.textPrimary, fontSize = 12.sp) }
                                    TextButton(onClick = {
                                        val nextMode = when (config.lyricsMode) {
                                            "both" -> "translated"
                                            "translated" -> "original"
                                            else -> "both"
                                        }
                                        scope.launch { configRepository.update { it.copy(lyricsMode = nextMode) } }
                                    }) {
                                        val label = when (config.lyricsMode) {
                                            "translated" -> "Trans"
                                            "original" -> "Orig"
                                            else -> "Both"
                                        }
                                        Text(label, color = palette.accentDuo, fontSize = 11.sp)
                                    }
                                    IconButton(onClick = {
                                        if (!Settings.canDrawOverlays(context)) {
                                            val intent = Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                            context.startActivity(intent)
                                            onToast("Grant Display Over Other Apps permission")
                                        } else {
                                            val next = !config.floatingLyricsEnabled
                                            scope.launch { configRepository.update { it.copy(floatingLyricsEnabled = next) } }
                                            val svcIntent = Intent(context, FloatingLyricOverlayService::class.java)
                                            if (next) context.startService(svcIntent) else context.stopService(svcIntent)
                                        }
                                    }) {
                                        Icon(
                                            Icons.Default.PictureInPictureAlt,
                                            contentDescription = "Floating Lyrics",
                                            tint = if (config.floatingLyricsEnabled) palette.accent else palette.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            if (doc == null || doc.lines.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = if (playerState.isTranslatingLyrics) "Loading / Translating lyrics..." else "No synced lyrics for this track",
                                        color = palette.textMuted,
                                        fontSize = 14.sp
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    contentPadding = PaddingValues(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(doc.lines) { idx, line ->
                                        val isActive = idx == playerState.activeLyricIndex
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isActive) palette.accentDim.copy(alpha = 0.45f) else Color.Transparent)
                                                .clickable { playbackController.seekTo(line.timeMs) }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            if (config.lyricsMode != "translated") {
                                                Text(
                                                    text = line.text,
                                                    color = if (isActive) palette.accent else palette.textPrimary,
                                                    fontSize = config.lyricsFontSizeSp.sp,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    lineHeight = (config.lyricsFontSizeSp + 6).sp
                                                )
                                            }
                                            val trans = line.translatedText
                                            if (config.lyricsMode != "original" && !trans.isNullOrBlank()) {
                                                Text(
                                                    text = trans,
                                                    color = if (isActive) palette.subtitle else palette.textSecondary,
                                                    fontSize = (config.lyricsFontSizeSp - 1).coerceAtLeast(10).sp,
                                                    lineHeight = (config.lyricsFontSizeSp + 4).sp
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

            // Bottom Scrubber & Transport Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.bgSidebar.copy(alpha = 0.92f))
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                var isDragging by remember { mutableStateOf(false) }
                var dragPosMs by remember { mutableFloatStateOf(0f) }

                val durMs = playerState.durationMs.coerceAtLeast(1L)
                val sliderVal = if (isDragging) dragPosMs else playerState.positionMs.toFloat().coerceIn(0f, durMs.toFloat())
                val bufFrac = (playerState.bufferedMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)

                Box(modifier = Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(
                        progress = { bufFrac },
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center)
                            .padding(horizontal = 8.dp)
                            .height(2.dp),
                        color = palette.textMuted.copy(alpha = 0.5f),
                        trackColor = palette.border
                    )
                    Slider(
                        value = sliderVal,
                        onValueChange = {
                            isDragging = true
                            dragPosMs = it
                        },
                        onValueChangeFinished = {
                            playbackController.seekTo(dragPosMs.toLong())
                            isDragging = false
                        },
                        valueRange = 0f..durMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = palette.accent,
                            activeTrackColor = palette.accent,
                            inactiveTrackColor = Color.Transparent
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        LocalAudioDurationReader.formatDurationMs(sliderVal.toLong()),
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                    Text(
                        LocalAudioDurationReader.formatDurationMs(playerState.durationMs),
                        color = palette.textSecondary,
                        fontSize = 11.sp
                    )
                }

                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { playbackController.toggleShuffle() }) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (playerState.shuffleEnabled) palette.accent else palette.textMuted
                        )
                    }
                    IconButton(onClick = { playbackController.previous() }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = palette.textPrimary, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { playbackController.seekBySeconds(-config.seekStepSeconds) }) {
                        Icon(Icons.Default.Replay10, contentDescription = "-10s", tint = palette.textPrimary)
                    }
                    Surface(
                        color = palette.accent,
                        shape = CircleShape,
                        modifier = Modifier.size(56.dp).clickable { playbackController.togglePlayPause() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = palette.bgMain,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    IconButton(onClick = { playbackController.seekBySeconds(config.seekStepSeconds) }) {
                        Icon(Icons.Default.Forward10, contentDescription = "+10s", tint = palette.textPrimary)
                    }
                    IconButton(onClick = { playbackController.next() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = palette.textPrimary, modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = { playbackController.cycleLoopMode() }) {
                        Icon(
                            if (playerState.loopMode == LoopMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Loop",
                            tint = if (playerState.loopMode == LoopMode.OFF) palette.textMuted else palette.accent
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = onOpenFx,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.accent)
                    ) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Audio FX (${playerState.fxState.presetKey})", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepTimerDialog(
    active: Boolean,
    remainingSec: Int,
    onStart: (Int, SleepTimerAction) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    var selectedMins by remember { mutableIntStateOf(30) }
    var customMins by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(SleepTimerAction.PAUSE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = { Text("Sleep Timer", color = palette.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (active) {
                    Text(
                        "Active: %02d:%02d remaining".format(remainingSec / 60, remainingSec % 60),
                        color = palette.warning,
                        fontSize = 13.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(15, 30, 45, 60, 90).forEach { m ->
                        Surface(
                            color = if (selectedMins == m && customMins.isBlank()) palette.accentDim else palette.bgSurface,
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier.clickable {
                                selectedMins = m
                                customMins = ""
                            }
                        ) {
                            Text(
                                "${m}m",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customMins,
                    onValueChange = { customMins = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Custom minutes") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { action = SleepTimerAction.PAUSE }) {
                    RadioButton(selected = action == SleepTimerAction.PAUSE, onClick = { action = SleepTimerAction.PAUSE })
                    Text("Pause Playback", color = palette.textPrimary, fontSize = 13.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { action = SleepTimerAction.STOP }) {
                    RadioButton(selected = action == SleepTimerAction.STOP, onClick = { action = SleepTimerAction.STOP })
                    Text("Stop Playback & Service", color = palette.textPrimary, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val mins = customMins.toIntOrNull()?.takeIf { it > 0 } ?: selectedMins
                onStart(mins, action)
            }) { Text("Start", color = palette.accent) }
        },
        dismissButton = {
            Row {
                if (active) {
                    TextButton(onClick = onCancelTimer) { Text("Stop Timer", color = palette.danger) }
                }
                TextButton(onClick = onDismiss) { Text("Close", color = palette.textSecondary) }
            }
        }
    )
}
