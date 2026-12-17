package com.omako.asmr.core.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.PlaybackHistoryItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "omako_asmr_config")

@Serializable
data class AppConfig(
    val serverUrl: String = DEFAULT_SERVER_URL,
    val username: String = "",
    val authToken: String = "",
    val serverCookie: String = "",
    val themeKey: String = "midnight",
    val uiLanguage: String = "en",
    val subtitleTranslateTarget: String = "id",
    val translateTitlesDefault: Boolean = false,
    val translateTreeDefault: Boolean = false,
    val blurCovers: Boolean = false,
    val downloadsTreeUri: String = "",
    val parallelDownloads: Int = 3,
    val pinHash: String = "",
    val autoLockOnBackground: Boolean = true,
    val pauseOnLock: Boolean = true,
    val lyricsMode: String = "both", // both, translated, original
    val lyricsFontSizeSp: Int = 16,
    val subtitleOffsetMs: Int = 0,
    val floatingLyricsEnabled: Boolean = false,
    val seekStepSeconds: Int = 10,
    val useCompatibilityAudioEngine: Boolean = false,
    val autoCheckUpdate: Boolean = true,
    val lastUpdateCheckAt: Long = 0L,
    val searchHistory: List<String> = emptyList(),
    // Audio FX persisted state
    val fxPresetKey: String = "off",
    val fxLayeredEnabled: Boolean = false,
    val fxLayeredDelayMs: Int = 45,
    val fxLayeredDry: Float = 1.0f,
    val fxLayeredGain: Float = 0.55f,
    val fxEqBassDb: Float = 0.0f,
    val fxEqMidDb: Float = 0.0f,
    val fxEqTrebleDb: Float = 0.0f,
    val fxCompAmount: Float = 0.0f,
    val fxBoostDb: Float = 0.0f,
    val fxLimiterEnabled: Boolean = false,
    val fxSpatialWidth: Float = 1.0f,
    val fxPitchSemitones: Float = 0.0f,
    val fxEchoMode: String = "off",
    val fxEchoInGain: Float = 0.85f,
    val fxEchoOutGain: Float = 0.88f,
    val fxEchoDelayMs: Int = 85,
    val fxEchoDecay: Float = 0.35f,
    val fxEchoTap2Ratio: Float = 0.50f,
    val fxSpeed: Float = 1.0f
) {
    companion object {
        const val DEFAULT_SERVER_URL = "https://api.asmr-200.com"
    }
}

object HostNormalizer {
    fun normalize(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return AppConfig.DEFAULT_SERVER_URL
        val withScheme = if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return if (withScheme.equals("http://api.asmr.one", ignoreCase = true) ||
            withScheme.equals("https://api.asmr.one", ignoreCase = true)
        ) {
            AppConfig.DEFAULT_SERVER_URL
        } else {
            withScheme
        }
    }

    fun isOfficial(host: String): Boolean {
        val lower = host.lowercase()
        return lower.contains("asmr.one") ||
            lower.contains("asmr-200.com") ||
            lower.contains("asmr-100.com") ||
            lower.contains("asmr-300.com")
    }
}

@Serializable
data class CustomFxPresetBackup(
    val key: String,
    val displayName: String,
    val state: AudioFxState
)

@Serializable
data class OmakoConfigBackup(
    val version: Int = 1,
    val exportedAt: Long = 0L,
    val config: AppConfig,
    val customPresets: List<CustomFxPresetBackup> = emptyList(),
    val playbackHistory: List<PlaybackHistoryItem> = emptyList()
)

@Singleton
class ConfigRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    private object Keys {
        val serverUrl = stringPreferencesKey("server_url")
        val username = stringPreferencesKey("username")
        val authToken = stringPreferencesKey("auth_token")
        val serverCookie = stringPreferencesKey("server_cookie")
        val themeKey = stringPreferencesKey("theme_key")
        val uiLanguage = stringPreferencesKey("ui_language")
        val subtitleTranslateTarget = stringPreferencesKey("subtitle_translate_target")
        val translateTitlesDefault = booleanPreferencesKey("translate_titles_default")
        val translateTreeDefault = booleanPreferencesKey("translate_tree_default")
        val blurCovers = booleanPreferencesKey("blur_covers")
        val downloadsTreeUri = stringPreferencesKey("downloads_tree_uri")
        val parallelDownloads = intPreferencesKey("parallel_downloads")
        val pinHash = stringPreferencesKey("pin_hash")
        val autoLockOnBackground = booleanPreferencesKey("auto_lock_on_background")
        val pauseOnLock = booleanPreferencesKey("pause_on_lock")
        val lyricsMode = stringPreferencesKey("lyrics_mode")
        val lyricsFontSizeSp = intPreferencesKey("lyrics_font_size_sp")
        val subtitleOffsetMs = intPreferencesKey("subtitle_offset_ms")
        val floatingLyricsEnabled = booleanPreferencesKey("floating_lyrics_enabled")
        val seekStepSeconds = intPreferencesKey("seek_step_seconds")
        val useCompatibilityAudioEngine = booleanPreferencesKey("use_compat_audio_engine")
        val autoCheckUpdate = booleanPreferencesKey("auto_check_update")
        val lastUpdateCheckAt = longPreferencesKey("last_update_check_at")
        val searchHistory = stringPreferencesKey("search_history_json")

        val fxPresetKey = stringPreferencesKey("fx_preset_key")
        val fxLayeredEnabled = booleanPreferencesKey("fx_layered_enabled")
        val fxLayeredDelayMs = intPreferencesKey("fx_layered_delay_ms")
        val fxLayeredDry = floatPreferencesKey("fx_layered_dry")
        val fxLayeredGain = floatPreferencesKey("fx_layered_gain")
        val fxEqBassDb = floatPreferencesKey("fx_eq_bass_db")
        val fxEqMidDb = floatPreferencesKey("fx_eq_mid_db")
        val fxEqTrebleDb = floatPreferencesKey("fx_eq_treble_db")
        val fxCompAmount = floatPreferencesKey("fx_comp_amount")
        val fxBoostDb = floatPreferencesKey("fx_boost_db")
        val fxLimiterEnabled = booleanPreferencesKey("fx_limiter_enabled")
        val fxSpatialWidth = floatPreferencesKey("fx_spatial_width")
        val fxPitchSemitones = floatPreferencesKey("fx_pitch_semitones")
        val fxEchoMode = stringPreferencesKey("fx_echo_mode")
        val fxEchoInGain = floatPreferencesKey("fx_echo_in_gain")
        val fxEchoOutGain = floatPreferencesKey("fx_echo_out_gain")
        val fxEchoDelayMs = intPreferencesKey("fx_echo_delay_ms")
        val fxEchoDecay = floatPreferencesKey("fx_echo_decay")
        val fxEchoTap2Ratio = floatPreferencesKey("fx_echo_tap2_ratio")
        val fxSpeed = floatPreferencesKey("fx_speed")
    }

    val configFlow: Flow<AppConfig> = context.dataStore.data.map { prefs ->
        val historyList = prefs[Keys.searchHistory]?.let { raw ->
            runCatching { json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()

        AppConfig(
            serverUrl = HostNormalizer.normalize(prefs[Keys.serverUrl] ?: AppConfig.DEFAULT_SERVER_URL),
            username = prefs[Keys.username] ?: "",
            authToken = prefs[Keys.authToken] ?: "",
            serverCookie = prefs[Keys.serverCookie] ?: "",
            themeKey = prefs[Keys.themeKey] ?: "midnight",
            uiLanguage = prefs[Keys.uiLanguage] ?: "en",
            subtitleTranslateTarget = prefs[Keys.subtitleTranslateTarget] ?: "id",
            translateTitlesDefault = prefs[Keys.translateTitlesDefault] ?: false,
            translateTreeDefault = prefs[Keys.translateTreeDefault] ?: false,
            blurCovers = prefs[Keys.blurCovers] ?: false,
            downloadsTreeUri = prefs[Keys.downloadsTreeUri] ?: "",
            parallelDownloads = (prefs[Keys.parallelDownloads] ?: 3).coerceIn(1, 6),
            pinHash = prefs[Keys.pinHash] ?: "",
            autoLockOnBackground = prefs[Keys.autoLockOnBackground] ?: true,
            pauseOnLock = prefs[Keys.pauseOnLock] ?: true,
            lyricsMode = prefs[Keys.lyricsMode] ?: "both",
            lyricsFontSizeSp = (prefs[Keys.lyricsFontSizeSp] ?: 16).coerceIn(10, 28),
            subtitleOffsetMs = (prefs[Keys.subtitleOffsetMs] ?: 0).coerceIn(-5000, 5000),
            floatingLyricsEnabled = prefs[Keys.floatingLyricsEnabled] ?: false,
            seekStepSeconds = (prefs[Keys.seekStepSeconds] ?: 10).coerceIn(5, 60),
            useCompatibilityAudioEngine = prefs[Keys.useCompatibilityAudioEngine] ?: false,
            autoCheckUpdate = prefs[Keys.autoCheckUpdate] ?: true,
            lastUpdateCheckAt = prefs[Keys.lastUpdateCheckAt] ?: 0L,
            searchHistory = historyList,
            fxPresetKey = prefs[Keys.fxPresetKey] ?: "off",
            fxLayeredEnabled = prefs[Keys.fxLayeredEnabled] ?: false,
            fxLayeredDelayMs = (prefs[Keys.fxLayeredDelayMs] ?: 45).coerceIn(5, 350),
            fxLayeredDry = (prefs[Keys.fxLayeredDry] ?: 1.0f).coerceIn(0.50f, 1.00f),
            fxLayeredGain = (prefs[Keys.fxLayeredGain] ?: 0.55f).coerceIn(0.10f, 1.00f),
            fxEqBassDb = (prefs[Keys.fxEqBassDb] ?: 0.0f).coerceIn(-6.0f, 8.0f),
            fxEqMidDb = (prefs[Keys.fxEqMidDb] ?: 0.0f).coerceIn(-6.0f, 8.0f),
            fxEqTrebleDb = (prefs[Keys.fxEqTrebleDb] ?: 0.0f).coerceIn(-8.0f, 6.0f),
            fxCompAmount = (prefs[Keys.fxCompAmount] ?: 0.0f).coerceIn(0.0f, 1.0f),
            fxBoostDb = (prefs[Keys.fxBoostDb] ?: 0.0f).coerceIn(0.0f, 25.0f),
            fxLimiterEnabled = prefs[Keys.fxLimiterEnabled] ?: false,
            fxSpatialWidth = (prefs[Keys.fxSpatialWidth] ?: 1.0f).coerceIn(0.50f, 2.00f),
            fxPitchSemitones = (prefs[Keys.fxPitchSemitones] ?: 0.0f).coerceIn(-4.0f, 4.0f),
            fxEchoMode = prefs[Keys.fxEchoMode] ?: "off",
            fxEchoInGain = (prefs[Keys.fxEchoInGain] ?: 0.85f).coerceIn(0.50f, 1.00f),
            fxEchoOutGain = (prefs[Keys.fxEchoOutGain] ?: 0.88f).coerceIn(0.50f, 1.00f),
            fxEchoDelayMs = (prefs[Keys.fxEchoDelayMs] ?: 85).coerceIn(20, 400),
            fxEchoDecay = (prefs[Keys.fxEchoDecay] ?: 0.35f).coerceIn(0.05f, 0.80f),
            fxEchoTap2Ratio = (prefs[Keys.fxEchoTap2Ratio] ?: 0.50f).coerceIn(0.00f, 1.00f),
            fxSpeed = (prefs[Keys.fxSpeed] ?: 1.0f).coerceIn(0.75f, 1.35f)
        )
    }

    suspend fun current(): AppConfig = configFlow.first()

    suspend fun update(transform: (AppConfig) -> AppConfig) {
        val next = transform(current())
        context.dataStore.edit { prefs ->
            prefs[Keys.serverUrl] = HostNormalizer.normalize(next.serverUrl)
            prefs[Keys.username] = next.username
            prefs[Keys.authToken] = next.authToken
            prefs[Keys.serverCookie] = next.serverCookie
            prefs[Keys.themeKey] = next.themeKey
            prefs[Keys.uiLanguage] = next.uiLanguage
            prefs[Keys.subtitleTranslateTarget] = next.subtitleTranslateTarget
            prefs[Keys.translateTitlesDefault] = next.translateTitlesDefault
            prefs[Keys.translateTreeDefault] = next.translateTreeDefault
            prefs[Keys.blurCovers] = next.blurCovers
            prefs[Keys.downloadsTreeUri] = next.downloadsTreeUri
            prefs[Keys.parallelDownloads] = next.parallelDownloads.coerceIn(1, 6)
            prefs[Keys.pinHash] = next.pinHash
            prefs[Keys.autoLockOnBackground] = next.autoLockOnBackground
            prefs[Keys.pauseOnLock] = next.pauseOnLock
            prefs[Keys.lyricsMode] = next.lyricsMode
            prefs[Keys.lyricsFontSizeSp] = next.lyricsFontSizeSp.coerceIn(10, 28)
            prefs[Keys.subtitleOffsetMs] = next.subtitleOffsetMs.coerceIn(-5000, 5000)
            prefs[Keys.floatingLyricsEnabled] = next.floatingLyricsEnabled
            prefs[Keys.seekStepSeconds] = next.seekStepSeconds.coerceIn(5, 60)
            prefs[Keys.useCompatibilityAudioEngine] = next.useCompatibilityAudioEngine
            prefs[Keys.autoCheckUpdate] = next.autoCheckUpdate
            prefs[Keys.lastUpdateCheckAt] = next.lastUpdateCheckAt
            prefs[Keys.searchHistory] = json.encodeToString(next.searchHistory.take(25))

            prefs[Keys.fxPresetKey] = next.fxPresetKey
            prefs[Keys.fxLayeredEnabled] = next.fxLayeredEnabled
            prefs[Keys.fxLayeredDelayMs] = next.fxLayeredDelayMs.coerceIn(5, 350)
            prefs[Keys.fxLayeredDry] = next.fxLayeredDry.coerceIn(0.50f, 1.00f)
            prefs[Keys.fxLayeredGain] = next.fxLayeredGain.coerceIn(0.10f, 1.00f)
            prefs[Keys.fxEqBassDb] = next.fxEqBassDb.coerceIn(-6.0f, 8.0f)
            prefs[Keys.fxEqMidDb] = next.fxEqMidDb.coerceIn(-6.0f, 8.0f)
            prefs[Keys.fxEqTrebleDb] = next.fxEqTrebleDb.coerceIn(-8.0f, 6.0f)
            prefs[Keys.fxCompAmount] = next.fxCompAmount.coerceIn(0.0f, 1.0f)
            prefs[Keys.fxBoostDb] = next.fxBoostDb.coerceIn(0.0f, 25.0f)
            prefs[Keys.fxLimiterEnabled] = next.fxLimiterEnabled
            prefs[Keys.fxSpatialWidth] = next.fxSpatialWidth.coerceIn(0.50f, 2.00f)
            prefs[Keys.fxPitchSemitones] = next.fxPitchSemitones.coerceIn(-4.0f, 4.0f)
            prefs[Keys.fxEchoMode] = next.fxEchoMode
            prefs[Keys.fxEchoInGain] = next.fxEchoInGain.coerceIn(0.50f, 1.00f)
            prefs[Keys.fxEchoOutGain] = next.fxEchoOutGain.coerceIn(0.50f, 1.00f)
            prefs[Keys.fxEchoDelayMs] = next.fxEchoDelayMs.coerceIn(20, 400)
            prefs[Keys.fxEchoDecay] = next.fxEchoDecay.coerceIn(0.05f, 0.80f)
            prefs[Keys.fxEchoTap2Ratio] = next.fxEchoTap2Ratio.coerceIn(0.00f, 1.00f)
            prefs[Keys.fxSpeed] = next.fxSpeed.coerceIn(0.75f, 1.35f)
        }
    }

    suspend fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        update { cfg ->
            val updated = listOf(clean) + cfg.searchHistory.filterNot { it.equals(clean, ignoreCase = true) }
            cfg.copy(searchHistory = updated.take(20))
        }
    }

    suspend fun exportBackupJson(
        customPresets: List<CustomFxPresetBackup>,
        playbackHistory: List<PlaybackHistoryItem> = emptyList()
    ): String {
        val payload = OmakoConfigBackup(
            version = 1,
            exportedAt = System.currentTimeMillis(),
            config = current(),
            customPresets = customPresets,
            playbackHistory = playbackHistory
        )
        return json.encodeToString(payload)
    }

    fun parseBackupJson(rawJson: String): OmakoConfigBackup {
        return json.decodeFromString<OmakoConfigBackup>(rawJson)
    }

    suspend fun restoreConfig(restored: AppConfig) {
        update { restored }
    }
}
