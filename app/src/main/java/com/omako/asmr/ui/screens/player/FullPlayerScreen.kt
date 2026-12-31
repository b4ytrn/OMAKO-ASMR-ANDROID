package com.omako.asmr.ui.screens.player

import android.graphics.Bitmap
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.snapshotFlow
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
import coil3.BitmapImage
import coil3.compose.AsyncImage
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.domain.model.BuiltInAudioFxPresets
import com.omako.asmr.domain.parser.LocalAudioDurationReader
import com.omako.asmr.player.FloatingLyricOverlayService
import com.omako.asmr.player.LoopMode
import com.omako.asmr.player.PlaybackController
import com.omako.asmr.player.SleepTimerAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val coverUrl = work?.mainCoverUrl?.ifBlank { work.samCoverUrl }.orEmpty()

    var coverColors by remember(coverUrl, palette.key) {
        mutableStateOf(palette.accent to palette.accentDuo)
    }
    val glowPrimary by animateColorAsState(
        targetValue = coverColors.first,
        animationSpec = tween(550),
        label = "coverGlowPrimary"
    )
    val glowSecondary by animateColorAsState(
        targetValue = coverColors.second,
        animationSpec = tween(550),
        label = "coverGlowSecondary"
    )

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
        // Blurred ambient cover backdrop + dynamic cover-derived mesh gradient
        if (coverUrl.isNotBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { success ->
                    val bmp = (success.result.image as? BitmapImage)?.bitmap
                    if (bmp != null) {
                        scope.launch {
                            val extracted = withContext(Dispatchers.Default) {
                                extractCoverGradientColors(bmp, palette.accent, palette.accentDuo)
                            }
                            coverColors = extracted
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .blur(if (config.blurCovers) 56.dp else 44.dp)
                    .alpha(if (config.blurCovers) 0.14f else 0.22f)
            )
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowPrimary.copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.24f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowSecondary.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.38f),
                    radius = size.width * 0.85f
                )
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0.0f to palette.bgMain.copy(alpha = 0.36f),
                    0.45f to palette.bgMain.copy(alpha = 0.56f),
                    0.75f to palette.bgMain.copy(alpha = 0.92f),
                    1.0f to palette.bgMain
                )
            )
        }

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
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = palette.bgSurface.copy(alpha = 0.62f),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close", tint = palette.textPrimary, modifier = Modifier.size(22.dp))
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = work != null) {
                                work?.let { onOpenWork(it.id, it.isOffline) }
                            }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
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

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = if (config.floatingLyricsEnabled) palette.accentDim.copy(alpha = 0.85f) else palette.bgSurface.copy(alpha = 0.62f),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable(onClick = toggleFloatingLyrics)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PictureInPictureAlt,
                                    contentDescription = "Floating Desktop Lyrics",
                                    tint = if (config.floatingLyricsEnabled) palette.accent else palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            color = if (playerState.sleepTimer.active) palette.warning.copy(alpha = 0.18f) else palette.bgSurface.copy(alpha = 0.62f),
                            shape = CircleShape,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { showSleepDialog = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Bedtime,
                                    contentDescription = "Sleep Timer",
                                    tint = if (playerState.sleepTimer.active) palette.warning else palette.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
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

            // Segmented Pill Switcher (Player | Lyrics | Queue)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = palette.bgSurface.copy(alpha = 0.65f),
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Player", "Lyrics", "Queue").forEachIndexed { idx, label ->
                            val selected = selectedTab == idx
                            Surface(
                                color = if (selected) palette.accent else Color.Transparent,
                                shape = CircleShape,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { selectedTab = idx }
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) palette.bgMain else palette.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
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
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                // Colored ambient aura behind cover card
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 286.dp)
                                        .fillMaxWidth(0.86f)
                                        .aspectRatio(4f / 3f)
                                        .graphicsLayer {
                                            scaleX = 1.14f
                                            scaleY = 1.18f
                                        }
                                        .blur(26.dp)
                                        .background(
                                            brush = Brush.radialGradient(
                                                colors = listOf(
                                                    glowPrimary.copy(alpha = 0.55f),
                                                    glowSecondary.copy(alpha = 0.32f),
                                                    Color.Transparent
                                                )
                                            ),
                                            shape = RoundedCornerShape(28.dp)
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 280.dp)
                                        .fillMaxWidth(0.84f)
                                        .aspectRatio(4f / 3f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(palette.bgSurface)
                                ) {
                                    AsyncImage(
                                        model = coverUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .blur(20.dp)
                                            .alpha(0.35f)
                                    )
                                    AsyncImage(
                                        model = coverUrl,
                                        contentDescription = work?.title,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(if (config.blurCovers) Modifier.blur(24.dp) else Modifier)
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            Text(
                                text = track?.title ?: "No track loaded",
                                color = palette.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(5.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val sourceIsOffline = track?.localUri != null || work?.isOffline == true
                                if (playerState.queue.isNotEmpty() && playerState.currentIndex >= 0) {
                                    Text(
                                        text = "Track ${playerState.currentIndex + 1} / ${playerState.queue.size}",
                                        color = palette.textSecondary,
                                        fontSize = 12.sp
                                    )
                                    Text("•", color = palette.textMuted, fontSize = 12.sp)
                                }
                                Text(
                                    text = if (sourceIsOffline) "OFFLINE" else "STREAM",
                                    color = if (sourceIsOffline) palette.success else palette.accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            val activeLine = playerState.lrcDocument?.lines?.getOrNull(playerState.activeLyricIndex)
                            if (activeLine != null) {
                                Spacer(Modifier.height(14.dp))
                                Surface(
                                    color = palette.bgSurface.copy(alpha = 0.68f),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, palette.border.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { selectedTab = 1 }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        val trans = activeLine.translatedText
                                        val hasTrans = !trans.isNullOrBlank()
                                        if (config.lyricsMode != "translated" || !hasTrans) {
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
                                        if (config.lyricsMode != "original" && hasTrans && trans != activeLine.text) {
                                            Text(
                                                text = trans!!,
                                                color = palette.subtitle,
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
                        var autoScrollEnabled by remember(track?.id) { mutableStateOf(true) }
                        var isProgrammaticScroll by remember { mutableStateOf(false) }

                        LaunchedEffect(listState) {
                            listState.interactionSource.interactions.collect { interaction ->
                                if (interaction is DragInteraction.Start) {
                                    autoScrollEnabled = false
                                }
                            }
                        }

                        LaunchedEffect(listState) {
                            snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                                if (scrolling && !isProgrammaticScroll) {
                                    autoScrollEnabled = false
                                }
                            }
                        }

                        LaunchedEffect(playerState.activeLyricIndex, autoScrollEnabled) {
                            val idx = playerState.activeLyricIndex
                            if (autoScrollEnabled && idx >= 0) {
                                isProgrammaticScroll = true
                                try {
                                    listState.animateScrollToItem((idx - 2).coerceAtLeast(0))
                                } finally {
                                    isProgrammaticScroll = false
                                }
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
                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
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
                                                    .clickable {
                                                        playbackController.seekTo(line.timeMs)
                                                        autoScrollEnabled = true
                                                    }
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

                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = !autoScrollEnabled && playerState.activeLyricIndex >= 0,
                                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 12.dp)
                                    ) {
                                        Surface(
                                            color = palette.bgElevated.copy(alpha = 0.95f),
                                            shape = RoundedCornerShape(20.dp),
                                            border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.55f)),
                                            shadowElevation = 6.dp,
                                            modifier = Modifier.clickable {
                                                autoScrollEnabled = true
                                                val targetIdx = (playerState.activeLyricIndex - 2).coerceAtLeast(0)
                                                scope.launch {
                                                    isProgrammaticScroll = true
                                                    try {
                                                        listState.animateScrollToItem(targetIdx)
                                                    } finally {
                                                        isProgrammaticScroll = false
                                                    }
                                                }
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MyLocation,
                                                    contentDescription = "Sync Lyrics",
                                                    tint = palette.accent,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = "Sync Lyrics",
                                                    color = palette.accent,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val queue = playerState.queue
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Up Next (${queue.size} tracks)",
                                color = palette.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                            )
                            if (queue.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Queue is empty", color = palette.textMuted, fontSize = 14.sp)
                                }
                            } else {
                                Surface(
                                    color = palette.bgSurface.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    LazyColumn(
                                        contentPadding = PaddingValues(vertical = 4.dp),
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        itemsIndexed(queue) { idx, qTrack ->
                                            val isCurrent = idx == playerState.currentIndex
                                            if (idx > 0) {
                                                HorizontalDivider(
                                                    color = palette.border.copy(alpha = 0.35f),
                                                    thickness = 0.5.dp,
                                                    modifier = Modifier.padding(horizontal = 14.dp)
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(if (isCurrent) palette.accentDim.copy(alpha = 0.35f) else Color.Transparent)
                                                    .clickable { playbackController.playIndex(idx) }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (isCurrent) "▶" else "${idx + 1}",
                                                    color = if (isCurrent) palette.accent else palette.textMuted,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    modifier = Modifier.width(24.dp)
                                                )
                                                Text(
                                                    text = qTrack.title,
                                                    color = if (isCurrent) palette.accent else palette.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (qTrack.durationSec > 0.0) {
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(
                                                        text = LocalAudioDurationReader.formatDuration(qTrack.durationSec),
                                                        color = palette.textSecondary,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                                Spacer(Modifier.width(4.dp))
                                                IconButton(
                                                    onClick = { playbackController.removeFromQueue(idx) },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = "Hapus dari queue",
                                                        tint = palette.textSecondary,
                                                        modifier = Modifier.size(16.dp)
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

            // Bottom Scrubber & Transport Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                palette.bgSidebar.copy(alpha = 0.90f),
                                palette.bgSidebar
                            )
                        )
                    )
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
                    SeekStepIconButton(
                        stepSeconds = config.seekStepSeconds,
                        isForward = false,
                        tint = palette.textPrimary,
                        onClick = { playbackController.seekBySeconds(-config.seekStepSeconds) }
                    )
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
                    SeekStepIconButton(
                        stepSeconds = config.seekStepSeconds,
                        isForward = true,
                        tint = palette.textPrimary,
                        onClick = { playbackController.seekBySeconds(config.seekStepSeconds) }
                    )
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

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    val fxActive = playerState.fxState.presetKey != "off" ||
                        com.omako.asmr.player.OmakoPcmAudioProcessor.requiresFullDspChain(playerState.fxState)
                    val presetLabel = BuiltInAudioFxPresets.all
                        .firstOrNull { it.key == playerState.fxState.presetKey }
                        ?.displayName
                        ?: if (playerState.fxState.presetKey == "custom") "Custom" else playerState.fxState.presetKey

                    Surface(
                        color = palette.bgSurface.copy(alpha = 0.85f),
                        shape = CircleShape,
                        border = BorderStroke(
                            1.dp,
                            if (fxActive) palette.accent.copy(alpha = 0.45f) else palette.border.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenFx)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = if (fxActive) palette.accent else palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Audio FX",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (fxActive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(palette.accent)
                                )
                                Text(
                                    text = presetLabel,
                                    color = palette.accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                Icons.Default.ExpandLess,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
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

@Composable
private fun SeekStepIconButton(
    stepSeconds: Int,
    isForward: Boolean,
    tint: Color,
    onClick: () -> Unit
) {
    val label = if (isForward) "+${stepSeconds}s" else "-${stepSeconds}s"
    val builtInVector = when (stepSeconds) {
        5 -> if (isForward) Icons.Default.Forward5 else Icons.Default.Replay5
        10 -> if (isForward) Icons.Default.Forward10 else Icons.Default.Replay10
        30 -> if (isForward) Icons.Default.Forward30 else Icons.Default.Replay30
        else -> null
    }

    IconButton(onClick = onClick) {
        if (builtInVector != null) {
            Icon(
                imageVector = builtInVector,
                contentDescription = label,
                tint = tint
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Replay,
                    contentDescription = label,
                    tint = tint,
                    modifier = if (isForward) {
                        Modifier.graphicsLayer { scaleX = -1f }
                    } else {
                        Modifier
                    }
                )
                Text(
                    text = stepSeconds.toString(),
                    color = tint,
                    fontSize = 7.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.offset(y = 1.5.dp)
                )
            }
        }
    }
}

private fun extractCoverGradientColors(
    bitmap: Bitmap,
    fallbackPrimary: Color,
    fallbackSecondary: Color
): Pair<Color, Color> {
    return runCatching {
        val soft = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bitmap.config == Bitmap.Config.HARDWARE
        ) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            bitmap
        } ?: return fallbackPrimary to fallbackSecondary

        val scaled = Bitmap.createScaledBitmap(soft, 16, 16, true)
        if (soft !== bitmap) soft.recycle()

        val hsv = FloatArray(3)
        data class Candidate(val hue: Float, val sat: Float, val valBri: Float, val score: Float)
        val candidates = mutableListOf<Candidate>()

        for (y in 0 until scaled.height) {
            for (x in 0 until scaled.width) {
                val px = scaled.getPixel(x, y)
                if (android.graphics.Color.alpha(px) < 128) continue
                android.graphics.Color.colorToHSV(px, hsv)
                val sat = hsv[1]
                val bri = hsv[2]
                if (bri < 0.08f) continue
                val score = sat * 1.6f + (1f - abs(bri - 0.55f)) * 0.6f
                candidates.add(Candidate(hsv[0], sat, bri, score))
            }
        }
        if (scaled !== soft) scaled.recycle()

        if (candidates.isEmpty()) return fallbackPrimary to fallbackSecondary
        candidates.sortByDescending { it.score }

        val first = candidates.first()
        val firstColor = Color(
            android.graphics.Color.HSVToColor(
                floatArrayOf(
                    first.hue,
                    first.sat.coerceIn(0.32f, 0.85f),
                    first.valBri.coerceIn(0.48f, 0.84f)
                )
            )
        )

        val second = candidates.firstOrNull { cand ->
            val d = abs(cand.hue - first.hue)
            val hueDiff = minOf(d, 360f - d)
            hueDiff >= 28f && cand.sat >= 0.2f
        }
        val secondColor = if (second != null) {
            Color(
                android.graphics.Color.HSVToColor(
                    floatArrayOf(
                        second.hue,
                        second.sat.coerceIn(0.32f, 0.85f),
                        second.valBri.coerceIn(0.45f, 0.82f)
                    )
                )
            )
        } else {
            Color(
                android.graphics.Color.HSVToColor(
                    floatArrayOf(
                        (first.hue + 40f) % 360f,
                        first.sat.coerceIn(0.30f, 0.80f),
                        first.valBri.coerceIn(0.42f, 0.78f)
                    )
                )
            )
        }
        firstColor to secondColor
    }.getOrDefault(fallbackPrimary to fallbackSecondary)
}
