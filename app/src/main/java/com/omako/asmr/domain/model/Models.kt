package com.omako.asmr.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class VoiceActor(
    val id: String = "",
    val name: String
)

@Serializable
data class WorkTag(
    val id: Long = 0,
    val name: String,
    val localizedName: String? = null
)

@Serializable
data class WorkItem(
    val id: Long,
    val rjCode: String,
    val title: String,
    val translatedTitle: String? = null,
    val circleId: Long = 0,
    val circleName: String = "",
    val releaseDate: String = "",
    val rating: Double = 0.0,
    val reviewCount: Int = 0,
    val dlCount: Int = 0,
    val price: Int = 0,
    val hasSubtitle: Boolean = false,
    val nsfw: Boolean = false,
    val description: String = "",
    val mainCoverUrl: String = "",
    val samCoverUrl: String = "",
    val vas: List<VoiceActor> = emptyList(),
    val tags: List<WorkTag> = emptyList(),
    val isOffline: Boolean = false,
    val localFolderUri: String? = null
)

@Serializable
enum class TrackNodeType {
    FOLDER, AUDIO, IMAGE, TEXT, OTHER
}

@Serializable
data class WorkTrackNode(
    val id: String,
    val title: String,
    val translatedTitle: String? = null,
    val type: TrackNodeType,
    val relPath: String,
    val hash: String? = null,
    val sizeBytes: Long = 0L,
    val durationSec: Double = 0.0,
    val streamUrl: String? = null,
    val downloadUrl: String? = null,
    val localUri: String? = null,
    val pairedSubtitleNode: WorkTrackNode? = null,
    val pairedLocalSubtitleUri: String? = null,
    val pairedLocalSubtitlesByLang: Map<String, String> = emptyMap(),
    val children: List<WorkTrackNode> = emptyList()
) {
    val extension: String
        get() = title.substringAfterLast('.', "").lowercase()

    val formatBadge: String
        get() = when (type) {
            TrackNodeType.FOLDER -> "DIR"
            else -> extension.uppercase().ifBlank { "FILE" }
        }

    val hasSubtitle: Boolean
        get() = pairedSubtitleNode != null || pairedLocalSubtitleUri != null
}

data class PlaylistItem(
    val id: String,
    val name: String,
    val displayName: String,
    val description: String = "",
    val privacy: Int = 0,
    val worksCount: Int = 0,
    val isSystem: Boolean = false,
    val coverUrl: String? = null
)

@Serializable
data class PlaybackHistoryItem(
    val workId: Long,
    val rjCode: String,
    val title: String,
    val circleName: String,
    val vas: List<String>,
    val mainCoverUrl: String,
    val samCoverUrl: String,
    val hasSubtitle: Boolean,
    val rating: Double,
    val lastTrackTitle: String,
    val lastTrackRelPath: String,
    val positionMs: Long,
    val durationMs: Long,
    val playedAt: Long
)

enum class DownloadStatus {
    QUEUED, DOWNLOADING, PAUSED, COMPLETED, FAILED, CANCELLED
}

data class DownloadTask(
    val id: String,
    val workId: Long,
    val rjCode: String,
    val workTitle: String,
    val trackTitle: String,
    val relPath: String,
    val fileType: TrackNodeType,
    val downloadUrl: String,
    val subtitleUrl: String? = null,
    val subtitleFileName: String? = null,
    val coverUrl: String? = null,
    val metadataJson: String? = null,
    val status: DownloadStatus,
    val bytesDone: Long = 0L,
    val bytesTotal: Long = 0L,
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (bytesTotal > 0L) (bytesDone.toFloat() / bytesTotal.toFloat()).coerceIn(0f, 1f) else 0f
}

data class DownloadBatchProgress(
    val activeCount: Int = 0,
    val doneBytes: Long = 0L,
    val totalBytes: Long = 0L
) {
    val percent: Int
        get() = if (totalBytes > 0L) ((doneBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else 0
}

@Serializable
data class WorkMetadataJson(
    val id: Long,
    val source_id: String? = null,
    val title: String = "",
    val circle_id: Long = 0,
    val circle_name: String = "",
    val release: String = "",
    val rate_average_2dp: Double = 0.0,
    val has_subtitle: Boolean = false,
    val description: String = "",
    val vas: List<VoiceActor> = emptyList(),
    val tags: List<WorkTag> = emptyList()
)
