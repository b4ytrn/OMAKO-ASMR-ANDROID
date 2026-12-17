package com.omako.asmr.data.remote.dto

import com.omako.asmr.core.storage.FilenameSanitizer
import com.omako.asmr.domain.model.PlaylistItem
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.VoiceActor
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkMetadataJson
import com.omako.asmr.domain.model.WorkTag
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.SubtitlePairing
import com.omako.asmr.domain.parser.TagLocalizer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class LoginRequestDto(
    val name: String,
    val password: String
)

@Serializable
data class CreatePlaylistRequestDto(
    val name: String,
    val privacy: Int = 0,
    val locale: String = "zh-CN",
    val description: String = "",
    val works: List<String> = emptyList()
)

@Serializable
data class DeletePlaylistRequestDto(
    val id: String
)

@Serializable
data class EditPlaylistMetadataRequestDto(
    val id: String,
    val name: String,
    val privacy: Int = 0,
    val description: String = ""
)

@Serializable
data class ModifyPlaylistWorksRequestDto(
    val id: String,
    val works: List<String>
)

@Serializable
data class PaginationDto(
    val currentPage: Int = 1,
    val pageSize: Int = 40,
    val totalCount: Int = 0
)

@Serializable
data class WorksResponseDto(
    val works: List<WorkDto> = emptyList(),
    val pagination: PaginationDto = PaginationDto()
)

@Serializable
data class CircleDto(
    val id: Long = 0,
    val name: String = ""
)

@Serializable
data class VaDto(
    val id: JsonElement? = null,
    val name: String = ""
)

@Serializable
data class TagDto(
    val id: Long = 0,
    val name: String = "",
    val i18n: JsonObject? = null
)

@Serializable
data class WorkDto(
    val id: Long = 0,
    @SerialName("source_id") val sourceId: String? = null,
    val title: String = "",
    val name: String? = null,
    @SerialName("circle_id") val circleId: Long? = null,
    @SerialName("circle_name") val circleName: String? = null,
    val circle: CircleDto? = null,
    val release: String? = null,
    @SerialName("rate_average_2dp") val rateAverage2dp: JsonElement? = null,
    @SerialName("review_count") val reviewCount: Int? = null,
    @SerialName("dl_count") val dlCount: Int? = null,
    val price: Int? = null,
    @SerialName("has_subtitle") val hasSubtitle: Boolean? = null,
    val nsfw: Boolean? = null,
    val description: String? = null,
    val mainCoverUrl: String? = null,
    val samCoverUrl: String? = null,
    val vas: List<VaDto> = emptyList(),
    val tags: List<TagDto> = emptyList()
)

@Serializable
data class TrackNodeDto(
    val type: String = "other",
    val title: String = "",
    val hash: String? = null,
    val size: Long? = null,
    val duration: Double? = null,
    val mediaStreamUrl: String? = null,
    val mediaDownloadUrl: String? = null,
    val children: List<TrackNodeDto> = emptyList()
)

@Serializable
data class PlaylistsResponseDto(
    val playlists: List<PlaylistDto> = emptyList(),
    val pagination: PaginationDto? = null
)

@Serializable
data class PlaylistDto(
    val id: JsonElement? = null,
    val name: String = "",
    val description: String? = null,
    val privacy: Int? = null,
    @SerialName("works_count") val worksCount: Int? = null,
    val worksCountAlt: Int? = null,
    @SerialName("mainCoverUrl") val mainCoverUrl: String? = null
)

fun WorkDto.toDomain(host: String): WorkItem {
    val cleanHost = host.trimEnd('/')
    val rj = FilenameSanitizer.formatRjCode(id, sourceId)
    val resolvedMain = resolveUrl(cleanHost, mainCoverUrl) ?: "$cleanHost/api/cover/$id?type=main"
    val resolvedSam = resolveUrl(cleanHost, samCoverUrl) ?: "$cleanHost/api/cover/$id?type=sam"
    val parsedRating = (rateAverage2dp as? JsonPrimitive)?.doubleOrNull
        ?: (rateAverage2dp as? JsonPrimitive)?.contentOrNull?.toDoubleOrNull()
        ?: 0.0

    return WorkItem(
        id = id,
        rjCode = rj,
        title = title,
        circleId = circleId ?: circle?.id ?: 0L,
        circleName = circleName ?: circle?.name ?: name.orEmpty(),
        releaseDate = release.orEmpty(),
        rating = parsedRating,
        reviewCount = reviewCount ?: 0,
        dlCount = dlCount ?: 0,
        price = price ?: 0,
        hasSubtitle = hasSubtitle ?: false,
        nsfw = nsfw ?: false,
        description = description.orEmpty(),
        mainCoverUrl = resolvedMain,
        samCoverUrl = resolvedSam,
        vas = vas.map {
            val vaId = (it.id as? JsonPrimitive)?.contentOrNull.orEmpty()
            VoiceActor(vaId, it.name)
        },
        tags = tags.map { tag ->
            val enName = tag.i18n?.get("en-us")?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: tag.i18n?.get("en")?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: TagLocalizer.localize(tag.id.toInt(), tag.name)
            WorkTag(id = tag.id, name = tag.name, localizedName = enName)
        }
    )
}

fun WorkItem.toMetadataJson(): WorkMetadataJson {
    return WorkMetadataJson(
        id = id,
        source_id = rjCode,
        title = title,
        circle_id = circleId,
        circle_name = circleName,
        release = releaseDate,
        rate_average_2dp = rating,
        has_subtitle = hasSubtitle,
        description = description,
        vas = vas,
        tags = tags
    )
}

fun TrackNodeDto.toDomain(host: String, parentRelPath: String = "", indexPath: String = "0"): WorkTrackNode {
    val cleanHost = host.trimEnd('/')
    val relPath = if (parentRelPath.isEmpty()) title else "$parentRelPath/$title"
    val nodeType = when (type.lowercase()) {
        "folder" -> TrackNodeType.FOLDER
        "audio" -> TrackNodeType.AUDIO
        "image" -> TrackNodeType.IMAGE
        "text" -> TrackNodeType.TEXT
        else -> when {
            SubtitlePairing.isAudioFile(title) -> TrackNodeType.AUDIO
            SubtitlePairing.isImageFile(title) -> TrackNodeType.IMAGE
            SubtitlePairing.isTextFile(title) -> TrackNodeType.TEXT
            else -> TrackNodeType.OTHER
        }
    }

    val rawStream = mediaStreamUrl ?: hash?.let { "/api/media/stream/$it" }
    val rawDownload = mediaDownloadUrl ?: hash?.let { "/api/media/download/$it" }

    return WorkTrackNode(
        id = hash ?: "$relPath#$indexPath",
        title = title,
        type = nodeType,
        relPath = relPath,
        hash = hash,
        sizeBytes = size ?: 0L,
        durationSec = duration ?: 0.0,
        streamUrl = resolveUrl(cleanHost, rawStream),
        downloadUrl = resolveUrl(cleanHost, rawDownload),
        children = children.mapIndexed { idx, child ->
            child.toDomain(cleanHost, relPath, "$indexPath.$idx")
        }
    )
}

fun PlaylistDto.toDomain(host: String): PlaylistItem {
    val cleanHost = host.trimEnd('/')
    val rawId = (id as? JsonPrimitive)?.contentOrNull ?: ""
    val (displayName, isSystem) = formatSystemPlaylistName(name)
    return PlaylistItem(
        id = rawId,
        name = name,
        displayName = displayName,
        description = description.orEmpty(),
        privacy = privacy ?: 0,
        worksCount = worksCount ?: worksCountAlt ?: 0,
        isSystem = isSystem,
        coverUrl = resolveUrl(cleanHost, mainCoverUrl)
    )
}

fun formatSystemPlaylistName(name: String): Pair<String, Boolean> {
    val upper = name.trim().uppercase()
    return when {
        upper == "__SYS_PLAYLIST_LIKED__" || upper == "__SYS_PLAYLIST_LIKED" -> "♥ Liked Works" to true
        upper == "__SYS_PLAYLIST_MARKED__" || upper == "__SYS_PLAYLIST_MARKED" -> "★ Marked Works" to true
        upper.startsWith("__SYS_PLAYLIST_") -> {
            val inner = name.trim()
                .removePrefix("__sys_playlist_")
                .removePrefix("__SYS_PLAYLIST_")
                .removeSuffix("__")
                .split('_', '-', ' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { part ->
                    part.lowercase().replaceFirstChar { ch -> ch.uppercase() }
                }
            "★ $inner" to true
        }
        else -> name to false
    }
}

fun resolveUrl(host: String, pathOrUrl: String?): String? {
    if (pathOrUrl.isNullOrBlank()) return null
    val trimmed = pathOrUrl.trim()
    if (trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return trimmed
    }
    val cleanHost = host.trimEnd('/')
    val cleanPath = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    return "$cleanHost$cleanPath"
}

object TokenExtractor {
    private val tokenKeys = setOf("token", "jwt", "access_token")

    fun extractTokenRecursively(element: JsonElement?): String? {
        when (element) {
            is JsonObject -> {
                for (key in tokenKeys) {
                    val v = (element[key] as? JsonPrimitive)?.contentOrNull
                    if (!v.isNullOrBlank()) return v
                }
                for ((_, child) in element) {
                    val found = extractTokenRecursively(child)
                    if (!found.isNullOrBlank()) return found
                }
            }
            is JsonArray -> {
                for (child in element) {
                    val found = extractTokenRecursively(child)
                    if (!found.isNullOrBlank()) return found
                }
            }
            else -> Unit
        }
        return null
    }
}
