package com.omako.asmr.data.repository

import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.HostNormalizer
import com.omako.asmr.data.local.CachedWorkDao
import com.omako.asmr.data.local.CachedWorkEntity
import com.omako.asmr.data.remote.KikoeruApi
import com.omako.asmr.data.remote.dto.TrackNodeDto
import com.omako.asmr.data.remote.dto.WorkDto
import com.omako.asmr.data.remote.dto.toDomain
import com.omako.asmr.domain.model.TrackNodeType
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.SubtitlePairing
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

data class WorkDetailBundle(
    val work: WorkItem,
    val tree: List<WorkTrackNode>,
    val audioTracks: List<WorkTrackNode>
)

@Singleton
class WorkDetailRepository @Inject constructor(
    private val api: KikoeruApi,
    private val configRepository: ConfigRepository,
    private val cachedWorkDao: CachedWorkDao,
    private val json: Json
) {
    suspend fun getWorkDetail(workId: Long): WorkDetailBundle {
        val cfg = configRepository.current()
        val host = HostNormalizer.normalize(cfg.serverUrl)

        return try {
            val workDto = api.getWorkDetail(workId)
            val trackDtos = api.getWorkTracks(workId)

            cachedWorkDao.upsert(
                CachedWorkEntity(
                    workId = workId,
                    workJson = json.encodeToString(workDto),
                    tracksJson = json.encodeToString(trackDtos),
                    updatedAt = System.currentTimeMillis()
                )
            )

            buildBundle(workDto, trackDtos, host)
        } catch (ex: Throwable) {
            val cached = cachedWorkDao.getById(workId)
            if (cached != null && cached.tracksJson != null) {
                val workDto = json.decodeFromString<WorkDto>(cached.workJson)
                val trackDtos = json.decodeFromString<List<TrackNodeDto>>(cached.tracksJson)
                buildBundle(workDto, trackDtos, host)
            } else {
                throw ex
            }
        }
    }

    suspend fun fetchRawText(url: String): String {
        return api.fetchRawText(url).string()
    }

    private fun buildBundle(
        workDto: WorkDto,
        trackDtos: List<TrackNodeDto>,
        host: String
    ): WorkDetailBundle {
        val work = workDto.toDomain(host)
        val rawTree = trackDtos.mapIndexed { idx, dto -> dto.toDomain(host, "", "$idx") }
        val pairedTree = SubtitlePairing.pairSubtitles(rawTree)
        val audios = flattenAudios(pairedTree)
        return WorkDetailBundle(work = work, tree = pairedTree, audioTracks = audios)
    }

    companion object {
        fun flattenAudios(nodes: List<WorkTrackNode>): List<WorkTrackNode> {
            val out = mutableListOf<WorkTrackNode>()
            fun walk(list: List<WorkTrackNode>) {
                for (n in list) {
                    if (n.type == TrackNodeType.AUDIO) out.add(n)
                    if (n.children.isNotEmpty()) walk(n.children)
                }
            }
            walk(nodes)
            return out
        }

        fun flattenDownloadable(nodes: List<WorkTrackNode>): List<WorkTrackNode> {
            val out = mutableListOf<WorkTrackNode>()
            fun walk(list: List<WorkTrackNode>) {
                for (n in list) {
                    if (n.type == TrackNodeType.AUDIO || n.type == TrackNodeType.IMAGE) out.add(n)
                    if (n.children.isNotEmpty()) walk(n.children)
                }
            }
            walk(nodes)
            return out
        }
    }
}
