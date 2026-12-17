package com.omako.asmr.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.omako.asmr.core.theme.LocalOmakoPalette
import kotlinx.coroutines.delay

enum class ToastTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

@Immutable
data class TopToastMessage(
    val id: Long,
    val message: String,
    val tone: ToastTone
)

@Stable
class TopToastState {
    var currentToast by mutableStateOf<TopToastMessage?>(null)
        private set

    private var nextId = 0L

    fun show(message: String, tone: ToastTone? = null) {
        val text = message.trim()
        if (text.isEmpty()) return
        currentToast = TopToastMessage(
            id = ++nextId,
            message = text,
            tone = tone ?: inferToastTone(text)
        )
    }

    fun dismiss() {
        currentToast = null
    }
}

@Composable
fun rememberTopToastState(): TopToastState = remember { TopToastState() }

@Composable
fun TopToastOverlay(
    state: TopToastState,
    modifier: Modifier = Modifier
) {
    val palette = LocalOmakoPalette.current
    val activeToast = state.currentToast
    var visible by remember { mutableStateOf(false) }
    var renderedToast by remember { mutableStateOf<TopToastMessage?>(null) }

    LaunchedEffect(activeToast?.id) {
        if (activeToast != null) {
            renderedToast = activeToast
            visible = true
            val displayMs = if (activeToast.message.length > 48) 3400L else 2400L
            delay(displayMs)
            visible = false
            delay(240L)
            if (state.currentToast?.id == activeToast.id) {
                state.dismiss()
            }
        } else {
            visible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, start = 16.dp, end = 16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        AnimatedVisibility(
            visible = visible && renderedToast != null,
            enter = slideInVertically(
                initialOffsetY = { -it - 36 },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(tween(180)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = tween(180)
            ),
            exit = slideOutVertically(
                targetOffsetY = { -it - 36 },
                animationSpec = tween(200)
            ) + fadeOut(tween(160)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(160)
            )
        ) {
            val toast = renderedToast ?: return@AnimatedVisibility
            val toneColor = when (toast.tone) {
                ToastTone.SUCCESS -> palette.success
                ToastTone.WARNING -> palette.warning
                ToastTone.ERROR -> palette.danger
                ToastTone.INFO -> palette.accent
            }
            val icon = pickToastIcon(toast.message, toast.tone)

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = palette.bgElevated.copy(alpha = 0.96f),
                shadowElevation = 16.dp,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, toneColor.copy(alpha = 0.42f)),
                modifier = Modifier
                    .widthIn(min = 148.dp, max = 380.dp)
                    .animateContentSize()
                    .pointerInput(toast.id) {
                        detectVerticalDragGestures { _, dragAmount ->
                            if (dragAmount < -18f) {
                                state.dismiss()
                            }
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        state.dismiss()
                    }
            ) {
                Row(
                    modifier = Modifier.padding(
                        start = 10.dp,
                        end = 16.dp,
                        top = 9.dp,
                        bottom = 9.dp
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        toneColor.copy(alpha = 0.25f),
                                        toneColor.copy(alpha = 0.10f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = toneColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Text(
                        text = toast.message,
                        color = palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

private fun inferToastTone(message: String): ToastTone {
    val lower = message.lowercase()
    return when {
        listOf(
            "fail", "error", "invalid", "gagal", "expired",
            "cannot", "unable", "no audio", "tidak dapat"
        ).any { it in lower } -> ToastTone.ERROR

        listOf(
            "allow ", "grant ", "sign in", "permission"
        ).any { it in lower } -> ToastTone.WARNING

        listOf(
            "saved", "added", "signed in", "signed out", "updated",
            "enabled", "playing", "queued", "copied", "tersimpan",
            "berhasil", "cleared", "reset", "deleted", "removed",
            "downloaded", "4-digit pin"
        ).any { it in lower } -> ToastTone.SUCCESS

        else -> ToastTone.INFO
    }
}

private fun pickToastIcon(message: String, tone: ToastTone): ImageVector {
    val lower = message.lowercase()
    return when {
        "update" in lower -> Icons.Rounded.SystemUpdate
        "copied" in lower -> Icons.Rounded.ContentCopy
        "playing" in lower -> Icons.Rounded.PlayArrow
        tone == ToastTone.SUCCESS && ("queued" in lower || "download" in lower) ->
            Icons.Rounded.DownloadDone
        tone == ToastTone.ERROR -> Icons.Rounded.ErrorOutline
        tone == ToastTone.WARNING -> Icons.Rounded.WarningAmber
        tone == ToastTone.SUCCESS -> Icons.Rounded.CheckCircle
        else -> Icons.Rounded.Info
    }
}
