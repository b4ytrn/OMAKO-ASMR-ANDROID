package com.omako.asmr.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.omako.asmr.core.theme.LocalOmakoPalette
import com.omako.asmr.domain.model.WorkItem

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WorkCard(
    work: WorkItem,
    isSaved: Boolean,
    blurCovers: Boolean,
    displayTitle: String,
    isListMode: Boolean,
    onClick: () -> Unit,
    onPlayAll: (() -> Unit)? = null,
    onDownloadAll: (() -> Unit)? = null,
    onDownloadSelect: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onFilterByCircle: (() -> Unit)? = null,
    onToast: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmakoPalette.current
    val clipboard = LocalClipboardManager.current
    var showActionSheet by remember { mutableStateOf(false) }

    if (showActionSheet) {
        ModalBottomSheet(
            onDismissRequest = { showActionSheet = false },
            containerColor = palette.bgElevated
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = work.rjCode,
                    color = palette.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = displayTitle,
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 21.sp
                )
                if (displayTitle != work.title) {
                    Text(
                        text = work.title,
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
                if (work.circleName.isNotBlank()) {
                    Text(
                        text = work.circleName,
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = palette.border.copy(alpha = 0.45f))
                Spacer(Modifier.height(4.dp))

                onPlayAll?.let {
                    SheetActionRow(Icons.Default.PlayArrow, "Play All", palette.accent) {
                        showActionSheet = false
                        it()
                    }
                }
                if (onDownloadSelect != null) {
                    SheetActionRow(Icons.Default.Download, "Download...", palette.textPrimary) {
                        showActionSheet = false
                        onDownloadSelect()
                    }
                } else {
                    onDownloadAll?.let {
                        SheetActionRow(Icons.Default.Download, "Download All", palette.textPrimary) {
                            showActionSheet = false
                            it()
                        }
                    }
                }
                onAddToPlaylist?.let {
                    SheetActionRow(Icons.Default.PlaylistAdd, "Add to Playlist...", palette.textPrimary) {
                        showActionSheet = false
                        it()
                    }
                }
                onRemoveFromPlaylist?.let {
                    SheetActionRow(Icons.Default.Delete, "Remove from Playlist", palette.danger) {
                        showActionSheet = false
                        it()
                    }
                }
                if (onFilterByCircle != null && work.circleName.isNotBlank()) {
                    SheetActionRow(Icons.Default.FilterList, "Filter by Circle (${work.circleName})", palette.textPrimary) {
                        showActionSheet = false
                        onFilterByCircle()
                    }
                }
                SheetActionRow(Icons.Default.ContentCopy, "Copy ${work.rjCode}", palette.accent) {
                    showActionSheet = false
                    clipboard.setText(AnnotatedString(work.rjCode))
                    onToast?.invoke("Copied ${work.rjCode}")
                }
            }
        }
    }

    val coverModel = work.mainCoverUrl.ifBlank { work.samCoverUrl }
    if (!isListMode) {
        val shape = RoundedCornerShape(14.dp)
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showActionSheet = true }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(palette.bgElevated)
            ) {
                // Soft ambient cover fill behind Fit image to eliminate empty letterbox bars
                AsyncImage(
                    model = coverModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(18.dp)
                        .alpha(0.32f)
                )
                AsyncImage(
                    model = coverModel,
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurCovers) Modifier.blur(18.dp) else Modifier)
                )

                // Top-left RJ code pill
                PillBadge(
                    text = work.rjCode,
                    bg = Color(0xB8050609),
                    fg = palette.textPrimary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )

                // Top-right SUB / SAVED pills
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (work.hasSubtitle) {
                        PillBadge(text = "SUB", bg = Color(0xB8050609), fg = palette.subtitle)
                    }
                    if (isSaved) {
                        PillBadge(text = "SAVED", bg = palette.success, fg = palette.bgMain)
                    }
                }

                if (onPlayAll != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(7.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC050609))
                            .border(1.dp, palette.accent.copy(alpha = 0.65f), CircleShape)
                            .clickable { onPlayAll() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Quick Play",
                            tint = palette.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                Text(
                    text = displayTitle,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (work.circleName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = work.circleName,
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (work.rating > 0.0 || work.dlCount > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (work.rating > 0.0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Star,
                                    contentDescription = null,
                                    tint = palette.warning,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = "%.2f".format(work.rating),
                                    color = palette.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                        if (work.dlCount > 0) {
                            Text(
                                text = "${work.dlCount} DL",
                                color = palette.textMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    } else {
        val shape = RoundedCornerShape(12.dp)
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showActionSheet = true }
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.bgElevated)
            ) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(14.dp)
                        .alpha(0.30f)
                )
                AsyncImage(
                    model = coverModel,
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurCovers) Modifier.blur(16.dp) else Modifier)
                )
                PillBadge(
                    text = work.rjCode,
                    bg = Color(0xB8050609),
                    fg = palette.textPrimary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                )
                if (onPlayAll != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xCC050609))
                            .border(1.dp, palette.accent.copy(alpha = 0.65f), CircleShape)
                            .clickable { onPlayAll() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Quick Play",
                            tint = palette.accent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                if (work.hasSubtitle || isSaved) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (work.hasSubtitle) {
                            PillBadge(text = "SUB", bg = palette.bgElevated, fg = palette.subtitle)
                        }
                        if (isSaved) {
                            PillBadge(text = "SAVED", bg = palette.success, fg = palette.bgMain)
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = displayTitle,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        work.circleName.takeIf { it.isNotBlank() },
                        work.vas.joinToString(", ") { it.name }.takeIf { it.isNotBlank() }
                    ).joinToString(" • "),
                    color = palette.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PillBadge(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
        )
    }
}

/** Shared borderless filter pill used across online and offline catalogs. */
@Composable
fun FilterPillButton(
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

@Composable
fun WorkSkeletonCard(
    isListMode: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmakoPalette.current
    val pulse by rememberInfiniteTransition(label = "skeletonPulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )
    val shimmerBlock = palette.bgElevated.copy(alpha = pulse)
    val shape = RoundedCornerShape(14.dp)
    if (!isListMode) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.33f)
                    .background(shimmerBlock)
            )
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.fillMaxWidth(0.9f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBlock))
                Box(modifier = Modifier.fillMaxWidth(0.6f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBlock))
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(palette.bgSurface)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(shimmerBlock)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.fillMaxWidth(0.85f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBlock))
                Box(modifier = Modifier.fillMaxWidth(0.55f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(shimmerBlock))
            }
        }
    }
}
