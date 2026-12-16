package com.omako.asmr.domain.parser

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalAudioDurationReader @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun readDurationSeconds(uri: Uri): Double {
        val retriever = MediaMetadataRetriever()
        return try {
            if (uri.scheme == "file" && uri.path != null) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            ms / 1000.0
        } catch (_: Throwable) {
            0.0
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun readDurationSeconds(file: File): Double {
        if (!file.exists()) return 0.0
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            ms / 1000.0
        } catch (_: Throwable) {
            0.0
        } finally {
            runCatching { retriever.release() }
        }
    }

    companion object {
        fun formatDuration(seconds: Double): String {
            val totalSec = seconds.toLong().coerceAtLeast(0L)
            if (totalSec <= 0L) return "0:00"
            val hours = totalSec / 3600L
            val mins = (totalSec % 3600L) / 60L
            val secs = totalSec % 60L
            return if (hours > 0L) {
                "%d:%02d:%02d".format(hours, mins, secs)
            } else {
                "%02d:%02d".format(mins, secs)
            }
        }

        fun formatDurationMs(ms: Long): String = formatDuration(ms / 1000.0)
    }
}
