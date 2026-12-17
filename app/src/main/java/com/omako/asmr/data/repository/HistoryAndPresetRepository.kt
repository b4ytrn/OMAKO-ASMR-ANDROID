package com.omako.asmr.data.repository

import com.omako.asmr.data.local.AudioFxPresetDao
import com.omako.asmr.data.local.AudioFxPresetEntity
import com.omako.asmr.data.local.PlaybackHistoryDao
import com.omako.asmr.data.local.PlaybackHistoryEntity
import com.omako.asmr.domain.model.AudioFxPreset
import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.PlaybackHistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HistoryRepository @Inject constructor(
    private val historyDao: PlaybackHistoryDao,
    private val json: Json
) {
    fun observeHistory(): Flow<List<PlaybackHistoryItem>> = historyDao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun getAllHistory(): List<PlaybackHistoryItem> = historyDao.observeAll().first().map { it.toDomain() }

    suspend fun restoreHistory(items: List<PlaybackHistoryItem>) {
        items.forEach { item ->
            val existing = historyDao.getByWorkId(item.workId)
            if (existing == null || item.playedAt >= existing.playedAt) {
                saveProgress(item)
            }
        }
    }

    suspend fun getByWorkId(workId: Long): PlaybackHistoryItem? = historyDao.getByWorkId(workId)?.toDomain()

    suspend fun saveProgress(item: PlaybackHistoryItem) {
        historyDao.upsert(
            PlaybackHistoryEntity(
                workId = item.workId,
                rjCode = item.rjCode,
                title = item.title,
                circleName = item.circleName,
                vasJson = json.encodeToString(item.vas),
                mainCoverUrl = item.mainCoverUrl,
                samCoverUrl = item.samCoverUrl,
                hasSubtitle = item.hasSubtitle,
                rating = item.rating,
                lastTrackTitle = item.lastTrackTitle,
                lastTrackRelPath = item.lastTrackRelPath,
                positionMs = item.positionMs,
                durationMs = item.durationMs,
                playedAt = item.playedAt
            )
        )
    }

    suspend fun remove(workId: Long) = historyDao.deleteByWorkId(workId)

    suspend fun clearAll() = historyDao.clearAll()

    private fun PlaybackHistoryEntity.toDomain(): PlaybackHistoryItem {
        val vas = runCatching { json.decodeFromString<List<String>>(vasJson) }.getOrDefault(emptyList())
        return PlaybackHistoryItem(
            workId = workId,
            rjCode = rjCode,
            title = title,
            circleName = circleName,
            vas = vas,
            mainCoverUrl = mainCoverUrl,
            samCoverUrl = samCoverUrl,
            hasSubtitle = hasSubtitle,
            rating = rating,
            lastTrackTitle = lastTrackTitle,
            lastTrackRelPath = lastTrackRelPath,
            positionMs = positionMs,
            durationMs = durationMs,
            playedAt = playedAt
        )
    }
}

@Singleton
class FxPresetRepository @Inject constructor(
    private val dao: AudioFxPresetDao,
    private val json: Json
) {
    fun observeCustomPresets(): Flow<List<AudioFxPreset>> = dao.observeAll().map { entities ->
        entities.mapNotNull { entity ->
            val state = runCatching { json.decodeFromString<AudioFxState>(entity.stateJson) }.getOrNull()
                ?: return@mapNotNull null
            AudioFxPreset(
                key = entity.key,
                displayName = entity.displayName,
                isBuiltIn = false,
                state = state.copy(presetKey = entity.key)
            )
        }
    }

    suspend fun saveCustomPreset(name: String, state: AudioFxState) {
        val key = "custom_${System.currentTimeMillis()}"
        val savedState = state.copy(presetKey = key)
        dao.upsert(
            AudioFxPresetEntity(
                key = key,
                displayName = name.trim().ifBlank { "Custom Preset" },
                stateJson = json.encodeToString(savedState),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameCustomPreset(key: String, newName: String, state: AudioFxState) {
        dao.upsert(
            AudioFxPresetEntity(
                key = key,
                displayName = newName.trim().ifBlank { "Custom Preset" },
                stateJson = json.encodeToString(state.copy(presetKey = key)),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getAllCustomPresets(): List<AudioFxPreset> {
        return dao.observeAll().first().mapNotNull { entity ->
            val state = runCatching { json.decodeFromString<AudioFxState>(entity.stateJson) }.getOrNull()
                ?: return@mapNotNull null
            AudioFxPreset(
                key = entity.key,
                displayName = entity.displayName,
                isBuiltIn = false,
                state = state.copy(presetKey = entity.key)
            )
        }
    }

    suspend fun restoreCustomPresets(presets: List<Pair<String, Pair<String, AudioFxState>>>) {
        val now = System.currentTimeMillis()
        presets.forEach { (key, nameAndState) ->
            val (name, state) = nameAndState
            dao.upsert(
                AudioFxPresetEntity(
                    key = key,
                    displayName = name.trim().ifBlank { "Custom Preset" },
                    stateJson = json.encodeToString(state.copy(presetKey = key)),
                    updatedAt = now
                )
            )
        }
    }

    suspend fun deleteCustomPreset(key: String) = dao.deleteByKey(key)
}
