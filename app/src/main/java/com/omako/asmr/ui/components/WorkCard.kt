package com.omako.asmr.ui.components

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
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

@OptIn(ExperimentalFoundationApi::class)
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
    var showFullTitlePopup by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }

    if (showFullTitlePopup) {
        AlertDialog(
            onDismissRequest = { showFullTitlePopup = false },
            containerColor = palette.bgElevated,
            title = {
                Text(
                    text = work.rjCode,
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = displayTitle,
                        color = palette.textPrimary,
                        fontSize = 15.sp,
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
                }
            },
            confirmButton = {
                TextButton(onClick = { showFullTitlePopup = false }) {
                    Text("Close", color = palette.accent)
                }
            }
        )
    }

    val shape = RoundedCornerShape(12.dp)
    if (!isListMode) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
                .border(1.dp, palette.border, shape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showFullTitlePopup = true }
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .background(palette.bgElevated)
            ) {
                AsyncImage(
                    model = work.mainCoverUrl.ifBlank { work.samCoverUrl },
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurCovers) Modifier.blur(18.dp) else Modifier)
                )

                // Top-left RJ code pill
                PillBadge(
                    text = work.rjCode,
                    bg = Color(0xCC050609),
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
                        PillBadge(text = "SUB", bg = Color(0xCC050609), fg = palette.subtitle)
                    }
                    if (isSaved) {
                        PillBadge(text = "SAVED", bg = palette.success, fg = palette.bgMain)
                    }
                }

                if (onPlayAll != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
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

            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = displayTitle,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        WorkOverflowMenu(
                            expanded = showMenu,
                            onDismiss = { showMenu = false },
                            work = work,
                            onPlayAll = onPlayAll,
                            onDownloadAll = onDownloadAll,
                            onDownloadSelect = onDownloadSelect,
                            onAddToPlaylist = onAddToPlaylist,
                            onRemoveFromPlaylist = onRemoveFromPlaylist,
                            onFilterByCircle = onFilterByCircle,
                            onCopyRj = {
                                clipboard.setText(AnnotatedString(work.rjCode))
                                onToast?.invoke("Copied ${work.rjCode}")
                            }
                        )
                    }
                }

                if (work.circleName.isNotBlank()) {
                    Text(
                        text = work.circleName,
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(3.dp))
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
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
                .border(1.dp, palette.border, shape)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { showFullTitlePopup = true }
                )
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(112.dp)
                    .height(84.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.bgElevated)
            ) {
                AsyncImage(
                    model = work.mainCoverUrl.ifBlank { work.samCoverUrl },
                    contentDescription = displayTitle,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (blurCovers) Modifier.blur(16.dp) else Modifier)
                )
                PillBadge(
                    text = work.rjCode,
                    bg = Color(0xCC050609),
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

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (work.hasSubtitle) {
                        PillBadge(text = "SUB", bg = palette.bgElevated, fg = palette.subtitle)
                    }
                    if (isSaved) {
                        PillBadge(text = "SAVED", bg = palette.success, fg = palette.bgMain)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = displayTitle,
                    color = palette.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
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

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "More",
                        tint = palette.textSecondary
                    )
                }
                WorkOverflowMenu(
                    expanded = showMenu,
                    onDismiss = { showMenu = false },
                    work = work,
                    onPlayAll = onPlayAll,
                    onDownloadAll = onDownloadAll,
                    onDownloadSelect = onDownloadSelect,
                    onAddToPlaylist = onAddToPlaylist,
                    onRemoveFromPlaylist = onRemoveFromPlaylist,
                    onFilterByCircle = onFilterByCircle,
                    onCopyRj = {
                        clipboard.setText(AnnotatedString(work.rjCode))
                        onToast?.invoke("Copied ${work.rjCode}")
                    }
                )
            }
        }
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

@Composable
private fun WorkOverflowMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    work: WorkItem,
    onPlayAll: (() -> Unit)?,
    onDownloadAll: (() -> Unit)?,
    onDownloadSelect: (() -> Unit)?,
    onAddToPlaylist: (() -> Unit)?,
    onRemoveFromPlaylist: (() -> Unit)?,
    onFilterByCircle: (() -> Unit)?,
    onCopyRj: () -> Unit
) {
    val palette = LocalOmakoPalette.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.background(palette.bgElevated)
    ) {
        onPlayAll?.let {
            DropdownMenuItem(
                text = { Text("Play All", color = palette.textPrimary) },
                onClick = { onDismiss(); it() }
            )
        }
        if (onDownloadSelect != null) {
            DropdownMenuItem(
                text = { Text("Download...", color = palette.textPrimary) },
                onClick = { onDismiss(); onDownloadSelect() }
            )
        } else {
            onDownloadAll?.let {
                DropdownMenuItem(
                    text = { Text("Download All", color = palette.textPrimary) },
                    onClick = { onDismiss(); it() }
                )
            }
        }
        onAddToPlaylist?.let {
            DropdownMenuItem(
                text = { Text("Add to Playlist...", color = palette.textPrimary) },
                onClick = { onDismiss(); it() }
            )
        }
        onRemoveFromPlaylist?.let {
            DropdownMenuItem(
                text = { Text("Remove from Playlist", color = palette.danger) },
                onClick = { onDismiss(); it() }
            )
        }
        if (onFilterByCircle != null && work.circleName.isNotBlank()) {
            DropdownMenuItem(
                text = { Text("Filter by Circle", color = palette.textPrimary) },
                onClick = { onDismiss(); onFilterByCircle() }
            )
        }
        DropdownMenuItem(
            text = { Text("Copy ${work.rjCode}", color = palette.accent) },
            onClick = { onDismiss(); onCopyRj() }
        )
    }
}

@Composable
fun WorkSkeletonCard(
    isListMode: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmakoPalette.current
    val shape = RoundedCornerShape(12.dp)
    if (!isListMode) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
                .border(1.dp, palette.border, shape)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.33f)
                    .background(palette.bgElevated)
            )
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.fillMaxWidth(0.9f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(palette.bgElevated))
                Box(modifier = Modifier.fillMaxWidth(0.6f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(palette.bgElevated))
            }
        }
    } else {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(palette.bgSurface)
                .border(1.dp, palette.border, shape)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(108.dp)
                    .height(82.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.bgElevated)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.fillMaxWidth(0.85f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(palette.bgElevated))
                Box(modifier = Modifier.fillMaxWidth(0.55f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(palette.bgElevated))
            }
        }
    }
}
