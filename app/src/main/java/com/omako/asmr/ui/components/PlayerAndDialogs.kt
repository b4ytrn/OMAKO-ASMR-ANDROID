package com.omako.asmr.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.AudioFxPreset
import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.BuiltInAudioFxPresets
import com.omako.asmr.domain.model.EchoMode
import com.omako.asmr.domain.model.PlaylistItem
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.LrcDocument
import com.omako.asmr.domain.parser.LrcLine
import com.omako.asmr.domain.parser.LrcVttSrtParser
import com.omako.asmr.player.PlayerUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun MiniPlayerBar(
    playerState: PlayerUiState,
    blurCovers: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit = {},
    onOpenFx: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val work = playerState.currentWork ?: return
    val track = playerState.currentTrack ?: return
    val palette = LocalOmakoPalette.current
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val animatedOffsetY by animateFloatAsState(
        targetValue = if (isDragging) dragY.coerceIn(-36f, 90f) else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "miniPlayerDragY"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = animatedOffsetY }
            .background(palette.bgSidebar)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        dragX = 0f
                        dragY = 0f
                        isDragging = true
                    },
                    onDragEnd = {
                        isDragging = false
                        when {
                            dragY < -65f && kotlin.math.abs(dragY) > kotlin.math.abs(dragX) -> onOpenFullPlayer()
                            dragY > 65f && kotlin.math.abs(dragY) > kotlin.math.abs(dragX) -> onDismiss()
                            dragX < -90f -> onNext()
                            dragX > 90f -> onPrevious()
                        }
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        isDragging = false
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragX += dragAmount.x
                        dragY += dragAmount.y
                    }
                )
            }
            .clickable(onClick = onOpenFullPlayer)
    ) {
        val progress = if (playerState.durationMs > 0L) {
            (playerState.positionMs.toFloat() / playerState.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = palette.accent,
            trackColor = palette.border
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = work.samCoverUrl.ifBlank { work.mainCoverUrl },
                contentDescription = work.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.bgElevated)
                    .then(if (blurCovers) Modifier.blur(12.dp) else Modifier)
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = work.title,
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onOpenFx) {
                Icon(
                    imageVector = Icons.Default.GraphicEq,
                    contentDescription = "Audio FX",
                    tint = if (playerState.fxState.presetKey != "off") palette.accent else palette.textSecondary
                )
            }
            IconButton(onClick = onTogglePlayPause) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                    tint = palette.textPrimary
                )
            }
            IconButton(onClick = onNext) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Next",
                    tint = palette.textPrimary
                )
            }
        }
    }
}

@Composable
fun ZoomableImageDialog(
    imageModel: Any,
    title: String,
    onDismiss: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF0050609))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(0.5f, 5.0f)
                        scale = nextScale
                        offset = if (nextScale <= 1f) Offset.Zero else offset + pan
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2f
                            }
                        }
                    )
                }
        ) {
            AsyncImage(
                model = imageModel,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color(0xAA050609))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    scale = 1f
                    offset = Offset.Zero
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = palette.accent)
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", color = palette.accent)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textPrimary)
                }
            }
        }
    }
}

@Composable
fun TextPreviewDialog(
    title: String,
    content: String,
    onDismiss: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = {
            Text(title, color = palette.textPrimary, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = content.ifBlank { "(Empty file)" },
                    color = palette.textSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = palette.accent)
            }
        }
    )
}

@Composable
private fun DownloadQuickSelectSegment(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadSelectSheet(
    work: WorkItem,
    tree: List<WorkTrackNode>,
    savedRelPaths: Set<String>,
    translatedMap: Map<String, String> = emptyMap(),
    initialTranslateTree: Boolean = false,
    onRequestTranslate: (suspend () -> Map<String, String>)? = null,
    onDismiss: () -> Unit,
    onConfirmDownload: (List<WorkTrackNode>) -> Unit
) {
    val palette = LocalOmakoPalette.current
    val allDownloadable = remember(tree) { WorkDetailRepository.flattenDownloadable(tree) }
    val selectedIds = remember(tree) {
        mutableStateMapOf<String, Boolean>().apply {
            allDownloadable.forEach { node ->
                val isAlreadySaved = savedRelPaths.contains(node.relPath)
                put(node.id, !isAlreadySaved)
            }
        }
    }
    val expandedFolders = remember(tree) { mutableStateMapOf<String, Boolean>() }
    var filterQuery by remember { mutableStateOf("") }
    var translateTree by remember(tree) { mutableStateOf(initialTranslateTree) }
    var localTranslatedMap by remember(tree) { mutableStateOf(translatedMap) }
    var isTranslating by remember(tree) { mutableStateOf(false) }

    val allTreeTitles = remember(tree) {
        fun collectTitles(nodes: List<WorkTrackNode>): List<String> = buildList {
            for (n in nodes) {
                val trimmed = n.title.trim()
                if (trimmed.isNotEmpty()) add(trimmed)
                if (n.children.isNotEmpty()) addAll(collectTitles(n.children))
            }
        }
        collectTitles(tree).distinct()
    }

    LaunchedEffect(translatedMap) {
        if (translatedMap.isNotEmpty()) {
            localTranslatedMap = localTranslatedMap + translatedMap
        }
    }

    LaunchedEffect(translateTree, tree) {
        val hasMissingTreeTranslation = allTreeTitles.any { !localTranslatedMap.containsKey(it) }
        if (translateTree && onRequestTranslate != null && hasMissingTreeTranslation) {
            isTranslating = true
            try {
                val result = runCatching { onRequestTranslate() }.getOrDefault(emptyMap())
                if (result.isNotEmpty()) {
                    localTranslatedMap = localTranslatedMap + result
                }
            } finally {
                isTranslating = false
            }
        }
    }

    fun folderLeaves(folder: WorkTrackNode): List<WorkTrackNode> =
        WorkDetailRepository.flattenDownloadable(folder.children)

    fun collectAllFolderIds(nodes: List<WorkTrackNode>): List<String> {
        val out = mutableListOf<String>()
        for (n in nodes) {
            if (n.type == TrackNodeType.FOLDER) {
                out.add(n.id)
                out.addAll(collectAllFolderIds(n.children))
            }
        }
        return out
    }

    fun formatBytesShort(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        if (kb < 1024.0) return "%.0f KB".format(kb)
        return "%.1f MB".format(kb / 1024.0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Download Files",
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${work.rjCode} • Audio & Bonus Images (${allDownloadable.size} files)",
                color = palette.textSecondary,
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = { Text("Filter folders & files...", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))

            // Tidy 2-row toolbar without horizontal scrolling
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onRequestTranslate != null) {
                    FilterChip(
                        selected = translateTree,
                        onClick = { translateTree = !translateTree },
                        label = {
                            Text(if (isTranslating) "Translating..." else "Translate", fontSize = 11.sp)
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.bgElevated,
                            selectedContainerColor = palette.accentDim,
                            selectedLabelColor = palette.accent
                        )
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        collectAllFolderIds(tree).forEach { expandedFolders[it] = true }
                    }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.UnfoldMore, contentDescription = "Expand All", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = {
                        collectAllFolderIds(tree).forEach { expandedFolders[it] = false }
                    }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.UnfoldLess, contentDescription = "Collapse All", tint = palette.textSecondary, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = palette.bgElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DownloadQuickSelectSegment("All", palette.accent, Modifier.weight(1f)) {
                        allDownloadable.forEach { selectedIds[it.id] = true }
                    }
                    DownloadQuickSelectSegment("Unsaved", palette.success, Modifier.weight(1f)) {
                        allDownloadable.forEach { selectedIds[it.id] = !savedRelPaths.contains(it.relPath) }
                    }
                    DownloadQuickSelectSegment("Audio", palette.accentDuo, Modifier.weight(1f)) {
                        allDownloadable.forEach { selectedIds[it.id] = it.type == TrackNodeType.AUDIO }
                    }
                    DownloadQuickSelectSegment("Clear", palette.textSecondary, Modifier.weight(1f)) {
                        allDownloadable.forEach { selectedIds[it.id] = false }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
            ) {
                val q = filterQuery.trim()
                fun flattenForDisplay(nodes: List<WorkTrackNode>, depth: Int): List<Pair<WorkTrackNode, Int>> {
                    val res = mutableListOf<Pair<WorkTrackNode, Int>>()
                    for (n in nodes) {
                        if (n.type == TrackNodeType.FOLDER) {
                            val leaves = folderLeaves(n)
                            if (leaves.isEmpty()) continue
                            val matchesFilter = q.isEmpty() || leaves.any {
                                val t = localTranslatedMap[it.title] ?: localTranslatedMap[it.title.trim()]
                                it.title.contains(q, ignoreCase = true) ||
                                    (t?.contains(q, ignoreCase = true) == true)
                            } || n.title.contains(q, ignoreCase = true)
                            if (!matchesFilter) continue
                            res.add(n to depth)
                            val isExp = if (q.isNotEmpty()) true else (expandedFolders[n.id] ?: true)
                            if (isExp) {
                                res.addAll(flattenForDisplay(n.children, depth + 1))
                            }
                        } else if (n.type == TrackNodeType.AUDIO || n.type == TrackNodeType.IMAGE) {
                            val trans = localTranslatedMap[n.title] ?: localTranslatedMap[n.title.trim()]
                            if (q.isEmpty() || n.title.contains(q, ignoreCase = true) ||
                                (trans?.contains(q, ignoreCase = true) == true)
                            ) {
                                res.add(n to depth)
                            }
                        }
                    }
                    return res
                }

                val rows = flattenForDisplay(tree, 0)
                items(rows, key = { it.first.id }) { (node, depth) ->
                    val displayTitle = if (translateTree) {
                        localTranslatedMap[node.title] ?: localTranslatedMap[node.title.trim()] ?: node.title
                    } else node.title
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = (depth * 14).dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (node.type == TrackNodeType.FOLDER) {
                            val leaves = folderLeaves(node)
                            val checkedCount = leaves.count { selectedIds[it.id] == true }
                            val tri = when {
                                checkedCount == 0 -> ToggleableState.Off
                                checkedCount == leaves.size -> ToggleableState.On
                                else -> ToggleableState.Indeterminate
                            }
                            val isExp = expandedFolders[node.id] ?: true
                            Icon(
                                imageVector = if (isExp) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                                contentDescription = "Toggle Folder",
                                tint = palette.accent,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { expandedFolders[node.id] = !isExp }
                            )
                            TriStateCheckbox(
                                state = tri,
                                onClick = {
                                    val target = tri != ToggleableState.On
                                    leaves.forEach { selectedIds[it.id] = target }
                                },
                                colors = CheckboxDefaults.colors(checkedColor = palette.accent)
                            )
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = palette.accentDuo,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "$displayTitle (${leaves.size})",
                                color = palette.accentDuo,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { expandedFolders[node.id] = !isExp }
                            )
                        } else {
                            val isSaved = savedRelPaths.contains(node.relPath)
                            Checkbox(
                                checked = selectedIds[node.id] == true,
                                onCheckedChange = { checked -> selectedIds[node.id] = checked },
                                colors = CheckboxDefaults.colors(checkedColor = palette.accent)
                            )
                            Icon(
                                imageVector = if (node.type == TrackNodeType.AUDIO) Icons.Default.AudioFile else Icons.Default.Image,
                                contentDescription = null,
                                tint = if (node.type == TrackNodeType.AUDIO) palette.accent else palette.success,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    color = palette.textPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (node.hasSubtitle) {
                                        PillBadge(text = "SUB", bg = palette.bgElevated, fg = palette.subtitle)
                                    }
                                    if (isSaved) {
                                        PillBadge(text = "SAVED", bg = palette.success, fg = palette.bgMain)
                                    }
                                    val sizeLabel = formatBytesShort(node.sizeBytes)
                                    if (sizeLabel.isNotEmpty()) {
                                        Text(sizeLabel, color = palette.textMuted, fontSize = 10.sp)
                                    }
                                }
                            }
                            PillBadge(text = node.formatBadge, bg = palette.bgElevated, fg = palette.textSecondary)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            val selectedList = allDownloadable.filter { selectedIds[it.id] == true }
            val totalSelectedBytes = selectedList.sumOf { it.sizeBytes.coerceAtLeast(0L) }
            val sizeText = formatBytesShort(totalSelectedBytes).let { if (it.isNotEmpty()) " • $it" else "" }
            Button(
                onClick = { onConfirmDownload(selectedList) },
                enabled = selectedList.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.bgMain),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Download Selected (${selectedList.size}$sizeText)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DownloadQuickSelectSegment(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioFxSheet(
    fxState: AudioFxState,
    customPresets: List<AudioFxPreset>,
    onUpdateFx: (AudioFxState) -> Unit,
    onApplyPreset: (AudioFxPreset) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (String) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var selectedFxTab by remember { mutableIntStateOf(0) }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = palette.bgElevated,
            title = { Text("Save Custom FX Preset", color = palette.textPrimary) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    label = { Text("Preset Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (presetNameInput.isNotBlank()) {
                        onSaveCustomPreset(presetNameInput)
                        presetNameInput = ""
                        showSaveDialog = false
                    }
                }) { Text("Save", color = palette.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel", color = palette.textSecondary) }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.bgSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("ASMR Audio FX", color = palette.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Row {
                    TextButton(onClick = { showSaveDialog = true }) { Text("Save Preset", color = palette.accent) }
                    TextButton(onClick = onReset) { Text("Reset", color = palette.danger) }
                }
            }

            // Compact 3-tab switcher
            val fxTabs = listOf("Presets & EQ", "Boost & Comp", "Spatial & Echo")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fxTabs.forEachIndexed { idx, label ->
                    val selected = selectedFxTab == idx
                    Surface(
                        color = if (selected) palette.accentDim else palette.bgElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                1.dp,
                                if (selected) palette.accent else palette.border,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { selectedFxTab = idx }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (selected) palette.accent else palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (selectedFxTab) {
                0 -> {
                    // Preset chips
                    Text("Presets", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    val allPresets = BuiltInAudioFxPresets.all + customPresets
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allPresets.chunked(3).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                rowItems.forEach { preset ->
                                    val active = fxState.presetKey == preset.key
                                    Surface(
                                        color = if (active) palette.accentDim else palette.bgElevated,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(1.dp, if (active) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                            .clickable { onApplyPreset(preset) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = preset.displayName,
                                                color = if (active) palette.accent else palette.textPrimary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (!preset.isBuiltIn) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Delete preset",
                                                    tint = palette.danger,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clickable { onDeleteCustomPreset(preset.key) }
                                                )
                                            }
                                        }
                                    }
                                }
                                repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.border)

                    // 3-Band EQ
                    FxSliderRow("Bass (140 Hz)", "%+.1f dB".format(fxState.eqBassDb), fxState.eqBassDb, -6f..8f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", eqBassDb = (it * 2f).roundToInt() / 2f))
                    }
                    FxSliderRow("Whisper / Mid (2.4 kHz)", "%+.1f dB".format(fxState.eqMidDb), fxState.eqMidDb, -6f..8f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", eqMidDb = (it * 2f).roundToInt() / 2f))
                    }
                    FxSliderRow("Treble / De-Ess (7.5 kHz)", "%+.1f dB".format(fxState.eqTrebleDb), fxState.eqTrebleDb, -8f..6f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", eqTrebleDb = (it * 2f).roundToInt() / 2f))
                    }
                }

                1 -> {
                    FxSliderRow("Whisper Compressor", "${(fxState.compAmount * 100).roundToInt()}%", fxState.compAmount, 0f..1f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", compAmount = it))
                    }
                    FxSliderRow("Volume Boost", "+%.1f dB".format(fxState.boostDb), fxState.boostDb, 0f..25f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", boostDb = (it * 2f).roundToInt() / 2f))
                    }
                    FxSwitchRow("Night Limiter (Anti-Kaget)", fxState.limiterEnabled) {
                        onUpdateFx(fxState.copy(presetKey = "custom", limiterEnabled = it))
                    }

                    HorizontalDivider(color = palette.border)

                    FxSwitchRow("Layered ASMR", fxState.layeredEnabled) {
                        onUpdateFx(fxState.copy(presetKey = "custom", layeredEnabled = it))
                    }
                    if (fxState.layeredEnabled) {
                        FxSliderRow("Layer Delay", "${fxState.layeredDelayMs} ms", fxState.layeredDelayMs.toFloat(), 5f..350f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", layeredDelayMs = it.roundToInt()))
                        }
                        FxSliderRow("Dry Level", "%.2f".format(fxState.layeredDry), fxState.layeredDry, 0.50f..1.00f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", layeredDry = it))
                        }
                        FxSliderRow("Layer Gain", "%.2f".format(fxState.layeredGain), fxState.layeredGain, 0.10f..1.00f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", layeredGain = it))
                        }
                    }
                }

                else -> {
                    FxSliderRow("3D Binaural Width", "%.2fx".format(fxState.spatialWidth), fxState.spatialWidth, 0.50f..2.00f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", spatialWidth = it))
                    }
                    FxSliderRow("Pitch + Formant", "%+.1f st".format(fxState.pitchSemitones), fxState.pitchSemitones, -4f..4f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", pitchSemitones = (it * 2f).roundToInt() / 2f))
                    }
                    FxSliderRow("Playback Speed", "%.2fx".format(fxState.speed), fxState.speed, 0.75f..1.35f) {
                        onUpdateFx(fxState.copy(presetKey = "custom", speed = (it * 20f).roundToInt() / 20f))
                    }

                    HorizontalDivider(color = palette.border)

                    Text("Echo / Reverb", color = palette.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        EchoMode.entries.forEach { mode ->
                            val selected = fxState.echoMode == mode
                            Surface(
                                color = if (selected) palette.accentDim else palette.bgElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, if (selected) palette.accent else palette.border, RoundedCornerShape(8.dp))
                                    .clickable { onUpdateFx(fxState.copy(presetKey = "custom", echoMode = mode)) }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                    Text(mode.label, color = if (selected) palette.accent else palette.textPrimary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    if (fxState.echoMode == EchoMode.CUSTOM) {
                        FxSliderRow("Echo Delay", "${fxState.echoDelayMs} ms", fxState.echoDelayMs.toFloat(), 20f..400f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", echoDelayMs = it.roundToInt()))
                        }
                        FxSliderRow("Echo Decay", "%.2f".format(fxState.echoDecay), fxState.echoDecay, 0.05f..0.80f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", echoDecay = it))
                        }
                        FxSliderRow("In Gain", "%.2f".format(fxState.echoInGain), fxState.echoInGain, 0.50f..1.00f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", echoInGain = it))
                        }
                        FxSliderRow("Out Gain", "%.2f".format(fxState.echoOutGain), fxState.echoOutGain, 0.50f..1.00f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", echoOutGain = it))
                        }
                        FxSliderRow("Tap2 Ratio", "%.2f".format(fxState.echoTap2Ratio), fxState.echoTap2Ratio, 0.00f..1.00f) {
                            onUpdateFx(fxState.copy(presetKey = "custom", echoTap2Ratio = it))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FxSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalOmakoPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = palette.textPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.bgMain, checkedTrackColor = palette.accent)
        )
    }
}

@Composable
private fun FxSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    val palette = LocalOmakoPalette.current
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = palette.textSecondary, fontSize = 12.sp)
            Text(valueLabel, color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.border
            )
        )
    }
}

@Composable
fun AddToPlaylistDialog(
    playlists: List<PlaylistItem>,
    onDismiss: () -> Unit,
    onSelectPlaylist: (PlaylistItem) -> Unit
) {
    val palette = LocalOmakoPalette.current
    var selected by remember { mutableStateOf(playlists.firstOrNull()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.bgElevated,
        title = { Text("Add to Playlist", color = palette.textPrimary) },
        text = {
            if (playlists.isEmpty()) {
                Text("No playlists loaded. Sign in in Settings and open Playlists first.", color = palette.textSecondary)
            } else {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(playlists, key = { it.id }) { pl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selected = pl }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected?.id == pl.id,
                                onClick = { selected = pl },
                                colors = RadioButtonDefaults.colors(selectedColor = palette.accent)
                            )
                            Text(pl.displayName, color = palette.textPrimary, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (selected != null) {
                TextButton(onClick = { onSelectPlaylist(selected!!) }) {
                    Text("Add", color = palette.accent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = palette.textSecondary) }
        }
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PinLockOverlay(
    onVerifyPin: suspend (String) -> Boolean,
    onUnlocked: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    val haptic = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var cooldownSec by remember { mutableIntStateOf(0) }
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(cooldownSec) {
        if (cooldownSec > 0) {
            delay(1000L)
            cooldownSec--
            if (cooldownSec == 0) {
                errorMsg = null
            }
        }
    }

    LaunchedEffect(pin) {
        if (pin.length == 4) {
            delay(110L)
            val ok = onVerifyPin(pin)
            if (ok) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                pin = ""
                errorMsg = null
                failedAttempts = 0
                cooldownSec = 0
                onUnlocked()
            } else {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                failedAttempts++
                if (failedAttempts >= 5 && failedAttempts % 5 == 0) {
                    cooldownSec = 15
                    errorMsg = "Too many attempts. Wait 15s"
                } else {
                    errorMsg = if (failedAttempts > 1) {
                        "Incorrect PIN ($failedAttempts×)"
                    } else {
                        "Incorrect PIN. Try again."
                    }
                }
                for (target in listOf(-24f, 24f, -16f, 16f, -8f, 0f)) {
                    shakeOffset.animateTo(target, animationSpec = tween(42))
                }
                pin = ""
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgMain)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {}
    ) {
        // Soft ambient top glow matching theme accent
        val glowColor = if (errorMsg != null || cooldownSec > 0) palette.danger else palette.accent
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.35f, size.height * 0.16f),
                    radius = size.width * 0.8f
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(palette.accentDuo.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.72f, size.height * 0.24f),
                    radius = size.width * 0.75f
                )
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 32.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            // Top Branding + Animated Dots
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    color = palette.bgSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (errorMsg != null || cooldownSec > 0) palette.danger else palette.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "OMAKO ASMR",
                        color = palette.textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = when {
                            cooldownSec > 0 -> "Wait ${cooldownSec}s before trying again"
                            errorMsg != null -> errorMsg!!
                            else -> "Enter 4-digit PIN to unlock"
                        },
                        color = if (errorMsg != null || cooldownSec > 0) palette.danger else palette.textSecondary,
                        fontSize = 13.sp
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .padding(vertical = 8.dp)
                        .graphicsLayer { translationX = shakeOffset.value }
                ) {
                    repeat(4) { idx ->
                        val filled = idx < pin.length
                        val isError = errorMsg != null || cooldownSec > 0
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.22f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "pinDotScale$idx"
                        )
                        val dotColor = when {
                            isError -> palette.danger
                            filled -> palette.accent
                            else -> Color.Transparent
                        }
                        val dotBorder = when {
                            isError -> palette.danger
                            filled -> palette.accent
                            else -> palette.textMuted.copy(alpha = 0.5f)
                        }
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                }
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(2.dp, dotBorder, CircleShape)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Ergonomic Borderless Keypad (no T9 clutter)
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "DEL")
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                rows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        row.forEach { key ->
                            if (key.isEmpty()) {
                                Spacer(modifier = Modifier.size(72.dp))
                            } else {
                                val isDel = key == "DEL"
                                val enabled = cooldownSec == 0
                                Surface(
                                    color = if (isDel) Color.Transparent else palette.bgSurface.copy(alpha = if (enabled) 0.94f else 0.45f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(CircleShape)
                                        .combinedClickable(
                                            enabled = enabled,
                                            onClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                errorMsg = null
                                                if (isDel) {
                                                    if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                                } else if (pin.length < 4) {
                                                    pin += key
                                                }
                                            },
                                            onLongClick = {
                                                if (isDel && pin.isNotEmpty()) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    errorMsg = null
                                                    pin = ""
                                                }
                                            }
                                        )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isDel) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = "Delete",
                                                tint = if (pin.isNotEmpty() && enabled) palette.textPrimary else palette.textMuted,
                                                modifier = Modifier.size(23.dp)
                                            )
                                        } else {
                                            Text(
                                                text = key,
                                                color = if (enabled) palette.textPrimary else palette.textMuted,
                                                fontSize = 25.sp,
                                                fontWeight = FontWeight.Medium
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
fun EmptyStateView(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    isError: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmakoPalette.current
    val tint = if (isError) palette.danger else palette.accent
    Box(
        modifier = modifier.fillMaxSize().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.12f))
                    .border(1.dp, tint.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                color = if (isError) palette.danger else palette.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = palette.textSecondary,
                    fontSize = 12.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.bgElevated,
                        contentColor = palette.accent
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private enum class SubtitleEditorMode {
    TIMELINE,
    RAW_TEXT
}

private data class EditableSubtitleCue(
    val uid: Long,
    val timeMs: Long,
    val timeText: String,
    val text: String,
    val hasTimestampError: Boolean = false
)

/**
 * Full-height in-app subtitle & local text editor supporting both Per-Timeline cue editing
 * (timestamps, +/- nudge, add/delete/sort lines) and Raw Text editing for `.lrc`, `.vtt`, and `.srt`.
 */
@Composable
fun SubtitleEditorDialog(
    title: String,
    initialContent: String,
    extension: String,
    isSubtitle: Boolean,
    isSaving: Boolean,
    onPreviewTimeMs: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val palette = LocalOmakoPalette.current
    val normalizedExt = remember(extension) { extension.lowercase().trimStart('.').ifBlank { "lrc" } }
    val initialDoc = remember(initialContent, normalizedExt, isSubtitle) {
        if (isSubtitle) LrcVttSrtParser.parse(initialContent, normalizedExt) else LrcDocument(emptyList())
    }

    var nextUid by remember(initialContent) { mutableIntStateOf(1) }
    fun buildCuesFromDoc(doc: LrcDocument): List<EditableSubtitleCue> {
        var counter = nextUid
        val mapped = doc.lines.map { line ->
            val id = counter++.toLong()
            EditableSubtitleCue(
                uid = id,
                timeMs = line.timeMs,
                timeText = LrcVttSrtParser.formatLrcTimestamp(line.timeMs),
                text = line.text
            )
        }
        nextUid = counter
        return mapped
    }

    var mode by remember(title, isSubtitle, initialContent) {
        mutableStateOf(
            if (isSubtitle && initialDoc.lines.isNotEmpty()) SubtitleEditorMode.TIMELINE
            else SubtitleEditorMode.RAW_TEXT
        )
    }
    var rawText by remember(initialContent) { mutableStateOf(initialContent) }
    var cues by remember(initialDoc) { mutableStateOf(buildCuesFromDoc(initialDoc)) }
    var offsetMs by remember(initialDoc) { mutableIntStateOf(initialDoc.offsetMs) }
    var showTimingTools by remember(title) { mutableStateOf(false) }
    var hasUnsavedChanges by remember(initialContent) { mutableStateOf(false) }
    var showDiscardPrompt by remember { mutableStateOf(false) }

    fun serializeCues(targetCues: List<EditableSubtitleCue> = cues): String {
        val sorted = targetCues.sortedBy { it.timeMs }.map { LrcLine(it.timeMs, it.text) }
        return LrcDocument(lines = sorted, offsetMs = offsetMs).toFormattedString(normalizedExt)
    }

    fun switchMode(targetMode: SubtitleEditorMode) {
        if (targetMode == mode) return
        if (targetMode == SubtitleEditorMode.RAW_TEXT) {
            rawText = serializeCues()
        } else {
            val parsed = LrcVttSrtParser.parse(rawText, normalizedExt)
            offsetMs = parsed.offsetMs
            cues = buildCuesFromDoc(parsed)
        }
        mode = targetMode
    }

    fun shiftAllCues(deltaMs: Long) {
        cues = cues.map { cue ->
            val shifted = (cue.timeMs + deltaMs).coerceAtLeast(0L)
            cue.copy(
                timeMs = shifted,
                timeText = LrcVttSrtParser.formatLrcTimestamp(shifted),
                hasTimestampError = false
            )
        }
        hasUnsavedChanges = true
    }

    fun insertCueAfter(index: Int?) {
        val baseTime = when {
            index != null && index in cues.indices -> (cues[index].timeMs + 2000L)
            cues.isNotEmpty() -> (cues.last().timeMs + 2000L)
            else -> 0L
        }
        val uid = nextUid++.toLong()
        val inserted = EditableSubtitleCue(
            uid = uid,
            timeMs = baseTime,
            timeText = LrcVttSrtParser.formatLrcTimestamp(baseTime),
            text = ""
        )
        val mutable = cues.toMutableList()
        val insertPos = if (index != null && index in cues.indices) index + 1 else mutable.size
        mutable.add(insertPos, inserted)
        cues = mutable
        hasUnsavedChanges = true
    }

    fun requestClose() {
        if (hasUnsavedChanges && !isSaving) {
            showDiscardPrompt = true
        } else {
            onDismiss()
        }
    }

    if (showDiscardPrompt) {
        AlertDialog(
            onDismissRequest = { showDiscardPrompt = false },
            containerColor = palette.bgElevated,
            title = { Text("Buang perubahan?", color = palette.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = { Text("Perubahan pada \"$title\" belum disimpan.", color = palette.textSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { showDiscardPrompt = false; onDismiss() }) {
                    Text("Buang", color = palette.danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardPrompt = false }) {
                    Text("Lanjut Edit", color = palette.accent)
                }
            }
        )
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Surface(
            color = palette.bgMain,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxSize(0.88f)
                .border(0.5.dp, palette.border.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.bgSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { requestClose() }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = palette.textSecondary)
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = title,
                                color = palette.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (hasUnsavedChanges) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(palette.warning)
                                )
                            }
                        }
                        Text(
                            text = if (isSubtitle) "${normalizedExt.uppercase()} • ${cues.size} cues" else "${normalizedExt.uppercase()} • Local text",
                            color = palette.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    val hasInvalidTimestamp = mode == SubtitleEditorMode.TIMELINE && cues.any { it.hasTimestampError }
                    Button(
                        onClick = {
                            val finalOutput = if (mode == SubtitleEditorMode.TIMELINE) {
                                serializeCues()
                            } else {
                                rawText
                            }
                            onSave(finalOutput)
                        },
                        enabled = !isSaving && !hasInvalidTimestamp,
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = palette.bgMain
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isSaving) "Menyimpan..." else "Simpan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Mode switcher (Per Baris vs Teks) for subtitle files
                if (isSubtitle) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.bgSurface)
                            .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        EditorModePill(
                            label = "Per Baris",
                            icon = Icons.Default.Schedule,
                            selected = mode == SubtitleEditorMode.TIMELINE,
                            onClick = { switchMode(SubtitleEditorMode.TIMELINE) },
                            modifier = Modifier.weight(1f)
                        )
                        EditorModePill(
                            label = "Teks",
                            icon = Icons.Default.Code,
                            selected = mode == SubtitleEditorMode.RAW_TEXT,
                            onClick = { switchMode(SubtitleEditorMode.RAW_TEXT) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HorizontalDivider(color = palette.border.copy(alpha = 0.45f), thickness = 0.5.dp)

                if (mode == SubtitleEditorMode.TIMELINE && isSubtitle) {
                    // Minimal default toolbar; timing shift tools expand only when toggled
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.bgMain)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EditorSmallActionChip(
                                label = "Atur Timing",
                                icon = Icons.Default.Schedule,
                                accent = showTimingTools
                            ) {
                                showTimingTools = !showTimingTools
                            }
                            Spacer(Modifier.weight(1f))
                            EditorSmallActionChip("Tambah Baris", icon = Icons.Default.Add, accent = true) {
                                insertCueAfter(null)
                            }
                        }
                        if (showTimingTools) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                EditorSmallActionChip("-0.5s") { shiftAllCues(-500L) }
                                EditorSmallActionChip("-0.1s") { shiftAllCues(-100L) }
                                EditorSmallActionChip("+0.1s") { shiftAllCues(100L) }
                                EditorSmallActionChip("+0.5s") { shiftAllCues(500L) }
                                EditorSmallActionChip("Urutkan", icon = Icons.Default.SwapVert) {
                                    cues = cues.sortedBy { it.timeMs }
                                    hasUnsavedChanges = true
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = palette.border.copy(alpha = 0.35f), thickness = 0.5.dp)

                    if (cues.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Belum ada baris subtitle", color = palette.textSecondary, fontSize = 13.sp)
                                Button(
                                    onClick = { insertCueAfter(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = palette.bgElevated, contentColor = palette.accent),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tambah Baris Pertama", fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            item { Spacer(Modifier.height(4.dp)) }
                            itemsIndexed(cues, key = { _, cue -> cue.uid }) { idx, cue ->
                                SubtitleTimelineCueCard(
                                    index = idx,
                                    cue = cue,
                                    showTimingTools = showTimingTools,
                                    onTimeTextChange = { newTimeStr ->
                                        val parsedMs = LrcVttSrtParser.parseFlexibleTimestampMs(newTimeStr)
                                        cues = cues.map { item ->
                                            if (item.uid == cue.uid) {
                                                item.copy(
                                                    timeText = newTimeStr,
                                                    timeMs = parsedMs ?: item.timeMs,
                                                    hasTimestampError = parsedMs == null
                                                )
                                            } else item
                                        }
                                        hasUnsavedChanges = true
                                    },
                                    onNudgeTime = { deltaMs ->
                                        cues = cues.map { item ->
                                            if (item.uid == cue.uid) {
                                                val nextMs = (item.timeMs + deltaMs).coerceAtLeast(0L)
                                                item.copy(
                                                    timeMs = nextMs,
                                                    timeText = LrcVttSrtParser.formatLrcTimestamp(nextMs),
                                                    hasTimestampError = false
                                                )
                                            } else item
                                        }
                                        hasUnsavedChanges = true
                                    },
                                    onTextChange = { newText ->
                                        cues = cues.map { item ->
                                            if (item.uid == cue.uid) item.copy(text = newText) else item
                                        }
                                        hasUnsavedChanges = true
                                    },
                                    onInsertBelow = { insertCueAfter(idx) },
                                    onDelete = {
                                        cues = cues.filterNot { it.uid == cue.uid }
                                        hasUnsavedChanges = true
                                    },
                                    onPreviewSeek = onPreviewTimeMs?.let { seekFn -> { seekFn(cue.timeMs) } }
                                )
                            }
                            item { Spacer(Modifier.height(10.dp)) }
                        }
                    }
                } else {
                    // Raw Text Editor Mode
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.bgSurface)
                                .border(0.5.dp, palette.border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            BasicTextField(
                                value = rawText,
                                onValueChange = {
                                    rawText = it
                                    hasUnsavedChanges = true
                                },
                                textStyle = TextStyle(
                                    color = palette.textPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp
                                ),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp)
                            )
                            if (rawText.isEmpty()) {
                                Text(
                                    text = "[00:00.00]Tulis isi subtitle di sini...",
                                    color = palette.textMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorModePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmakoPalette.current
    Surface(
        color = if (selected) palette.accent else palette.bgElevated,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) palette.bgMain else palette.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (selected) palette.bgMain else palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun EditorSmallActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    Surface(
        color = if (accent) palette.accent.copy(alpha = 0.16f) else palette.bgElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (accent) palette.accent else palette.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(3.dp))
            }
            Text(
                text = label,
                color = if (accent) palette.accent else palette.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun SubtitleTimelineCueCard(
    index: Int,
    cue: EditableSubtitleCue,
    showTimingTools: Boolean,
    onTimeTextChange: (String) -> Unit,
    onNudgeTime: (Long) -> Unit,
    onTextChange: (String) -> Unit,
    onInsertBelow: () -> Unit,
    onDelete: () -> Unit,
    onPreviewSeek: (() -> Unit)? = null
) {
    val palette = LocalOmakoPalette.current
    Surface(
        color = palette.bgSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                0.5.dp,
                if (cue.hasTimestampError) palette.danger else palette.border.copy(alpha = 0.45f),
                RoundedCornerShape(12.dp)
            )
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "#${index + 1}",
                    color = palette.textMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(28.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.bgElevated)
                        .border(
                            0.5.dp,
                            if (cue.hasTimestampError) palette.danger else palette.border.copy(alpha = 0.6f),
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    BasicTextField(
                        value = cue.timeText,
                        onValueChange = onTimeTextChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = if (cue.hasTimestampError) palette.danger else palette.accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(palette.accent),
                        modifier = Modifier.width(74.dp)
                    )
                }
                if (showTimingTools) {
                    Spacer(Modifier.width(6.dp))
                    EditorSmallActionChip("-0.2s") { onNudgeTime(-200L) }
                    Spacer(Modifier.width(4.dp))
                    EditorSmallActionChip("+0.2s") { onNudgeTime(200L) }
                }
                Spacer(Modifier.weight(1f))
                if (onPreviewSeek != null) {
                    IconButton(onClick = onPreviewSeek, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Dengar dari sini", tint = palette.accent, modifier = Modifier.size(16.dp))
                    }
                }
                if (showTimingTools) {
                    IconButton(onClick = onInsertBelow, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Add, contentDescription = "Sisipkan di bawah", tint = palette.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus baris", tint = palette.danger.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.bgElevated.copy(alpha = 0.65f))
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                BasicTextField(
                    value = cue.text,
                    onValueChange = onTextChange,
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth()
                )
                if (cue.text.isEmpty()) {
                    Text(
                        text = "Tulis teks lirik/dialog...",
                        color = palette.textMuted,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
