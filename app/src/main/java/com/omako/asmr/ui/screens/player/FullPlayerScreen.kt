package com.omako.asmr.ui.screens.player

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun FullPlayerScreen(
    playbackController: PlaybackController,
    configRepository: ConfigRepository,
    onOpenFx: () -> Unit,
    onOpenWork: (Long, Boolean) -> Unit = { _, _ -> },
    onClose: () -> Unit,
    onToast: (String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    val playerState by playbackController.state.collectAsState()
    val config by configRepository.configFlow.collectAsState(initial = AppConfig())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Cover+Controls, 1 = Lyrics
    var showSleepDialog by remember { mutableStateOf(false) }
    var pendingOverlayEnable by remember { mutableStateOf(false) }
    var dismissDragY by remember { mutableFloatStateOf(0f) }
    var isDismissDragging by remember { mutableStateOf(false) }
    val animatedDismissY by animateFloatAsState(
        targetValue = if (isDismissDragging) dismissDragY.coerceAtLeast(0f) else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "fullPlayerDismissY"
    )
    val swipeDownToCloseModifier = Modifier.pointerInput(onClose) {
        detectVerticalDragGestures(
            onDragStart = {
                dismissDragY = 0f
                isDismissDragging = true
            },
            onVerticalDrag = { change, dragAmount ->
                if (dragAmount > 0f || dismissDragY > 0f) {
                    change.consume()
                    dismissDragY = (dismissDragY + dragAmount).coerceAtLeast(0f)
                }
            },
            onDragEnd = {
                val shouldClose = dismissDragY > 180f
                isDismissDragging = false
                dismissDragY = 0f
                if (shouldClose) onClose()
            },
            onDragCancel = {
                isDismissDragging = false
                dismissDragY = 0f
            }
        )
    }

    BackHandler(enabled = true) {
        onClose()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingOverlayEnable) {
                pendingOverlayEnable = false
                if (Settings.canDrawOverlays(context)) {
                    scope.launch { playbackController.setFloatingLyricsEnabled(true) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val toggleFloatingLyrics: () -> Unit = {
        if (!Settings.canDrawOverlays(context)) {
            pendingOverlayEnable = true
            FloatingLyricOverlayService.requestOverlayPermission(context)
            onToast("Grant 'Display over other apps' permission")
        } else {
            val next = !config.floatingLyricsEnabled
            scope.launch { playbackController.setFloatingLyricsEnabled(next) }
        }
    }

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
            .graphicsLayer { translationY = animatedDismissY }
            .background(palette.bgMain)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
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
            // Drag handle + Top bar (swipe down to close)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(swipeDownToCloseModifier),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.textMuted.copy(alpha = 0.55f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = work != null) {
                            work?.let { onOpenWork(it.id, it.isOffline) }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = work?.rjCode ?: "Now Playing",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (work != null) {
                            Icon(
                                Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = "Open Work Detail",
                                tint = palette.accent,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Text(
                        text = work?.title ?: "",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = toggleFloatingLyrics) {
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

            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    val forward = targetState > initialState
                    val slideIn = slideInHorizontally(
                        initialOffsetX = { if (forward) it / 4 else -it / 4 },
                        animationSpec = tween(240, easing = FastOutSlowInEasing)
                    ) + fadeIn(tween(200))
                    val slideOut = slideOutHorizontally(
                        targetOffsetX = { if (forward) -it / 5 else it / 5 },
                        animationSpec = tween(200, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(160))
                    slideIn togetherWith slideOut
                },
                label = "playerTabSwitch",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { tab ->
                when (tab) {
                    0 -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(swipeDownToCloseModifier)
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
                                            val trans = line.translatedText
                                            val hasTrans = !trans.isNullOrBlank()
                                            if (config.lyricsMode != "translated" || !hasTrans) {
                                                Text(
                                                    text = line.text,
                                                    color = if (isActive) palette.accent else palette.textPrimary,
                                                    fontSize = config.lyricsFontSizeSp.sp,
                                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                                    lineHeight = (config.lyricsFontSizeSp + 6).sp
                                                )
                                            }
                                            if (config.lyricsMode != "original" && hasTrans && trans != line.text) {
                                                Text(
                                                    text = trans!!,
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
                playerState.errorMessage?.takeIf { it.isNotBlank() }?.let { errMsg ->
                    Text(
                        text = errMsg,
                        color = palette.danger,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        textAlign = TextAlign.Center
                    )
                }

                var isDragging by remember { mutableStateOf(false) }
                var dragPosMs by remember { mutableFloatStateOf(0f) }

                val durMs = playerState.durationMs.coerceAtLeast(1L)
                val activePosMs = if (isDragging) dragPosMs.toLong() else playerState.positionMs.coerceIn(0L, durMs)
                val progressFrac = (activePosMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                val bufFrac = (playerState.bufferedMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f)
                val trackSeed = remember(work?.id, track?.relPath) {
                    "${work?.id ?: 0}:${track?.relPath.orEmpty()}".hashCode()
                }

                WaveformAudioScrubber(
                    progress = progressFrac,
                    bufferedProgress = bufFrac,
                    isPlaying = playerState.isPlaying && !playerState.isBuffering,
                    isDragging = isDragging,
                    trackSeed = trackSeed,
                    currentTimeText = LocalAudioDurationReader.formatDurationMs(activePosMs),
                    totalTimeText = LocalAudioDurationReader.formatDurationMs(playerState.durationMs),
                    accentColor = palette.accent,
                    bufferedColor = palette.textSecondary.copy(alpha = 0.50f),
                    unplayedColor = palette.textMuted.copy(alpha = 0.35f),
                    timeTextColor = palette.textSecondary,
                    onScrubStart = { frac ->
                        isDragging = true
                        dragPosMs = frac * durMs.toFloat()
                    },
                    onScrubMove = { frac ->
                        dragPosMs = frac * durMs.toFloat()
                    },
                    onScrubEnd = { frac ->
                        val target = (frac * durMs.toFloat()).toLong().coerceIn(0L, durMs)
                        playbackController.seekTo(target)
                        isDragging = false
                    },
                    onScrubCancel = { isDragging = false },
                    onTapSeek = { frac ->
                        val target = (frac * durMs.toFloat()).toLong().coerceIn(0L, durMs)
                        playbackController.seekTo(target)
                    }
                )

                Spacer(Modifier.height(8.dp))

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
                            if (playerState.isBuffering) {
                                CircularProgressIndicator(
                                    color = palette.bgMain,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp)
                                )
                            } else {
                                Icon(
                                    if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = palette.bgMain,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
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

@Composable
private fun WaveformAudioScrubber(
    progress: Float,
    bufferedProgress: Float,
    isPlaying: Boolean,
    isDragging: Boolean,
    trackSeed: Int,
    currentTimeText: String,
    totalTimeText: String,
    accentColor: Color,
    bufferedColor: Color,
    unplayedColor: Color,
    timeTextColor: Color,
    onScrubStart: (Float) -> Unit,
    onScrubMove: (Float) -> Unit,
    onScrubEnd: (Float) -> Unit,
    onScrubCancel: () -> Unit,
    onTapSeek: (Float) -> Unit
) {
    val barCount = 64
    val baseAmplitudes = remember(trackSeed) {
        buildTrackWaveformAmplitudes(trackSeed, barCount)
    }

    val phase = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "waveformPhase")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "waveformTick"
        )
        anim
    } else {
        0f
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = currentTimeText,
            color = if (isDragging) accentColor else timeTextColor,
            fontSize = 11.sp,
            fontWeight = if (isDragging) FontWeight.SemiBold else FontWeight.Normal,
            style = TextStyle(fontFeatureSettings = "tnum")
        )

        var dragFraction by remember { mutableFloatStateOf(progress) }
        val latestOnScrubStart by rememberUpdatedState(onScrubStart)
        val latestOnScrubMove by rememberUpdatedState(onScrubMove)
        val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
        val latestOnScrubCancel by rememberUpdatedState(onScrubCancel)
        val latestOnTapSeek by rememberUpdatedState(onTapSeek)

        Canvas(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .pointerInput(trackSeed) {
                    detectTapGestures { offset ->
                        val w = size.width.coerceAtLeast(1)
                        latestOnTapSeek((offset.x / w).coerceIn(0f, 1f))
                    }
                }
                .pointerInput(trackSeed) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val w = size.width.coerceAtLeast(1)
                            dragFraction = (offset.x / w).coerceIn(0f, 1f)
                            latestOnScrubStart(dragFraction)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val w = size.width.coerceAtLeast(1)
                            dragFraction = (change.position.x / w).coerceIn(0f, 1f)
                            latestOnScrubMove(dragFraction)
                        },
                        onDragEnd = { latestOnScrubEnd(dragFraction) },
                        onDragCancel = { latestOnScrubCancel() }
                    )
                }
        ) {
            val width = size.width
            val height = size.height
            if (width <= 0f || height <= 0f) return@Canvas

            val endDotRadius = 2.dp.toPx()
            val sideInset = endDotRadius * 2f + 3.dp.toPx()
            val waveWidth = (width - sideInset * 2f).coerceAtLeast(1f)
            val step = waveWidth / barCount
            val barWidth = (step * 0.56f).coerceIn(1.6.dp.toPx(), 3.2.dp.toPx())
            val minBarH = 2.6.dp.toPx()
            val maxBarH = (height - 4.dp.toPx()).coerceAtLeast(minBarH)
            val centerY = height / 2f

            // Start & end accent/muted anchor dots matching modern player waveform style
            drawCircle(
                color = if (progress > 0f) accentColor else unplayedColor,
                radius = endDotRadius,
                center = Offset(endDotRadius, centerY)
            )
            drawCircle(
                color = if (progress >= 0.995f) accentColor else unplayedColor,
                radius = endDotRadius,
                center = Offset(width - endDotRadius, centerY)
            )

            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)
            for (i in 0 until barCount) {
                val barFrac = (i + 0.5f) / barCount
                val baseAmp = baseAmplitudes[i]

                // Dynamic audio-reactive pulse concentrated near the active playhead while playing
                val distFromHead = abs(barFrac - progress)
                val dynamicMod = if (isPlaying) {
                    val proximity = (1f - (distFromHead / 0.18f)).coerceIn(0f, 1f)
                    val wave = sin(phase + i * 0.65f) * 0.12f + sin(phase * 2f - i * 0.35f) * 0.08f
                    val globalBreath = sin(phase + i * 0.22f) * 0.04f
                    1f + (wave * (0.35f + 0.65f * proximity)) + globalBreath
                } else {
                    1f
                }

                val amp = (baseAmp * dynamicMod).coerceIn(0.08f, 1f)
                val barH = (minBarH + (maxBarH - minBarH) * amp).coerceIn(minBarH, maxBarH)
                val x = sideInset + i * step + (step - barWidth) / 2f
                val topY = centerY - barH / 2f

                val barColor = when {
                    barFrac <= progress -> accentColor
                    barFrac <= bufferedProgress -> bufferedColor
                    else -> unplayedColor
                }

                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, topY),
                    size = Size(barWidth, barH),
                    cornerRadius = corner
                )
            }
        }

        Text(
            text = totalTimeText,
            color = timeTextColor,
            fontSize = 11.sp,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
    }
}

private fun buildTrackWaveformAmplitudes(seed: Int, count: Int): FloatArray {
    var s = (seed.toLong() xor 0x5DEECE66DL)
    fun nextRand(): Float {
        s = (s * 25214903917L + 11L) and 0xFFFFFFFFFFFFL
        return ((s ushr 16).toInt() and 0xFFFF) / 65535f
    }

    val p1 = nextRand() * 6.28f
    val p2 = nextRand() * 6.28f
    val p3 = nextRand() * 6.28f
    val out = FloatArray(count)
    for (i in 0 until count) {
        val t = i.toFloat() / count.toFloat()
        // Combine multi-frequency envelope + subtle jitter to create expressive quiet/loud sections
        val envA = 0.5f + 0.5f * sin(t * 9.5f + p1)
        val envB = 0.5f + 0.5f * sin(t * 21.0f + p2)
        val envC = 0.5f + 0.5f * sin(t * 43.0f + p3)
        val raw = (envA * 0.45f + envB * 0.30f + envC * 0.15f + nextRand() * 0.25f)
        // Shape contrast so quiet gaps become small dots and active phrases rise smoothly
        val shaped = (raw * raw * 1.15f).coerceIn(0.08f, 0.96f)
        val edgeTaper = when {
            t < 0.06f -> 0.5f + 0.5f * (t / 0.06f)
            t > 0.94f -> 0.5f + 0.5f * ((1f - t) / 0.06f)
            else -> 1f
        }
        out[i] = (shaped * edgeTaper).coerceIn(0.08f, 0.96f)
    }
    return out
}
