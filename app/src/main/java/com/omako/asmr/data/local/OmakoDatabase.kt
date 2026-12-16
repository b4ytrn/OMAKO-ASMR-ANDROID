package com.omako.asmr.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playback_history")
data class PlaybackHistoryEntity(
    @PrimaryKey val workId: Long,
    val rjCode: String,
    val title: String,
    val circleName: String,
    val vasJson: String,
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

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey val id: String,
    val workId: Long,
    val rjCode: String,
    val workTitle: String,
    val trackTitle: String,
    val relPath: String,
    val fileType: String,
    val downloadUrl: String,
    val subtitleUrl: String?,
    val subtitleFileName: String?,
    val coverUrl: String?,
    val metadataJson: String?,
    val status: String,
    val bytesDone: Long,
    val bytesTotal: Long,
    val errorMessage: String?,
    val createdAt: Long
)

@Entity(tableName = "audio_fx_presets")
data class AudioFxPresetEntity(
    @PrimaryKey val key: String,
    val displayName: String,
    val stateJson: String,
    val updatedAt: Long
)

@Entity(tableName = "cached_works")
data class CachedWorkEntity(
    @PrimaryKey val workId: Long,
    val workJson: String,
    val tracksJson: String?,
    val updatedAt: Long
)

@Dao
interface PlaybackHistoryDao {
    @Query("SELECT * FROM playback_history ORDER BY playedAt DESC")
    fun observeAll(): Flow<List<PlaybackHistoryEntity>>

    @Query("SELECT * FROM playback_history WHERE workId = :workId LIMIT 1")
    suspend fun getByWorkId(workId: Long): PlaybackHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE workId = :workId")
    suspend fun deleteByWorkId(workId: Long)

    @Query("DELETE FROM playback_history")
    suspend fun clearAll()
}

@Dao
interface DownloadTaskDao {
    @Query("SELECT * FROM download_tasks ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks ORDER BY createdAt ASC")
    suspend fun getAll(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<DownloadTaskEntity>)

    @Query("UPDATE download_tasks SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE download_tasks SET status = :status, bytesDone = :bytesDone, bytesTotal = :bytesTotal, errorMessage = :error WHERE id = :id")
    suspend fun updateProgress(id: String, status: String, bytesDone: Long, bytesTotal: Long, error: String? = null)

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'CANCELLED')")
    suspend fun clearFinished()

    @Query("DELETE FROM download_tasks")
    suspend fun deleteAll()
}

@Dao
interface AudioFxPresetDao {
    @Query("SELECT * FROM audio_fx_presets ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<AudioFxPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AudioFxPresetEntity)

    @Query("DELETE FROM audio_fx_presets WHERE `key` = :key")
    suspend fun deleteByKey(key: String)
}

@Dao
interface CachedWorkDao {
    @Query("SELECT * FROM cached_works WHERE workId = :workId LIMIT 1")
    suspend fun getById(workId: Long): CachedWorkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedWorkEntity)
}

@Database(
    entities = [
        PlaybackHistoryEntity::class,
        DownloadTaskEntity::class,
        AudioFxPresetEntity::class,
        CachedWorkEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class OmakoDatabase : RoomDatabase() {
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun audioFxPresetDao(): AudioFxPresetDao
    abstract fun cachedWorkDao(): CachedWorkDao
}
