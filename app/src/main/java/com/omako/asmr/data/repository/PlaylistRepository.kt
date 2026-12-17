package com.omako.asmr.data.repository

import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.HostNormalizer
import com.omako.asmr.core.storage.FilenameSanitizer
import com.omako.asmr.data.remote.KikoeruApi
import com.omako.asmr.data.remote.dto.CreatePlaylistRequestDto
import com.omako.asmr.data.remote.dto.DeletePlaylistRequestDto
import com.omako.asmr.data.remote.dto.EditPlaylistMetadataRequestDto
import com.omako.asmr.data.remote.dto.ModifyPlaylistWorksRequestDto
import com.omako.asmr.data.remote.dto.toDomain
import com.omako.asmr.domain.model.PlaylistItem
import com.omako.asmr.domain.model.WorkItem
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaylistRepository @Inject constructor(
    private val api: KikoeruApi,
    private val configRepository: ConfigRepository
) {
    suspend fun getPlaylists(page: Int = 1): List<PlaylistItem> {
        val host = HostNormalizer.normalize(configRepository.current().serverUrl)
        return api.getPlaylists(page = page, pageSize = 50).playlists.map { it.toDomain(host) }
    }

    suspend fun getPlaylistWorks(playlistId: String, page: Int = 1): CatalogPageResult {
        val host = HostNormalizer.normalize(configRepository.current().serverUrl)
        val resp = api.getPlaylistWorks(playlistId = playlistId, page = page, pageSize = 40)
        val works = resp.works.map { it.toDomain(host) }
        return CatalogPageResult(
            works = works,
            currentPage = resp.pagination.currentPage.coerceAtLeast(1),
            pageSize = resp.pagination.pageSize.coerceAtLeast(1),
            totalCount = resp.pagination.totalCount.coerceAtLeast(works.size)
        )
    }

    suspend fun createPlaylist(name: String, privacy: Int, description: String = ""): Boolean {
        val resp = api.createPlaylist(
            CreatePlaylistRequestDto(
                name = name.trim(),
                privacy = privacy.coerceIn(0, 2),
                locale = "zh-CN",
                description = description.trim(),
                works = emptyList()
            )
        )
        return resp.isSuccessful
    }

    suspend fun deletePlaylist(playlistId: String): Boolean {
        val resp = api.deletePlaylist(DeletePlaylistRequestDto(id = playlistId))
        return resp.isSuccessful
    }

    suspend fun updatePlaylist(
        playlistId: String,
        name: String,
        privacy: Int,
        description: String = ""
    ): Boolean {
        val body = EditPlaylistMetadataRequestDto(
            id = playlistId,
            name = name.trim(),
            privacy = privacy.coerceIn(0, 2),
            description = description.trim()
        )
        val primary = api.editPlaylistMetadata(body)
        if (primary.isSuccessful) return true
        if (primary.code() == 404 || primary.code() == 405) {
            return api.updatePlaylistFallback(body).isSuccessful
        }
        return false
    }

    suspend fun addWorkToPlaylist(playlistId: String, work: WorkItem): Boolean {
        val rjCode = FilenameSanitizer.formatRjCode(work.id, work.rjCode)
        return addWorkCodesToPlaylist(playlistId, listOf(rjCode))
    }

    suspend fun addWorkByInputToPlaylist(playlistId: String, rawWorkInput: String): Boolean {
        val trimmed = rawWorkInput.trim().uppercase()
        if (trimmed.isBlank()) return false
        val numericId = trimmed.removePrefix("RJ").toLongOrNull() ?: return false
        val rjCode = FilenameSanitizer.formatRjCode(numericId, if (trimmed.startsWith("RJ")) trimmed else null)
        return addWorkCodesToPlaylist(playlistId, listOf(rjCode))
    }

    private suspend fun addWorkCodesToPlaylist(playlistId: String, works: List<String>): Boolean {
        val resp = api.addWorksToPlaylist(
            ModifyPlaylistWorksRequestDto(id = playlistId, works = works)
        )
        return resp.isSuccessful
    }

    suspend fun removeWorkFromPlaylist(playlistId: String, work: WorkItem): Boolean {
        val rjCode = FilenameSanitizer.formatRjCode(work.id, work.rjCode)
        val resp = api.removeWorksFromPlaylist(
            ModifyPlaylistWorksRequestDto(id = playlistId, works = listOf(rjCode))
        )
        return resp.isSuccessful
    }
}
