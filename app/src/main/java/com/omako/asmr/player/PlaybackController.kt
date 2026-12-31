package com.omako.asmr.player

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.omako.asmr.core.config.AppConfig
import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.HostNormalizer
import com.omako.asmr.core.security.AppLockManager
import com.omako.asmr.data.remote.AuthAndHostInterceptor
import com.omako.asmr.data.remote.GoogleTranslatorClient
import com.omako.asmr.data.repository.HistoryRepository
import com.omako.asmr.data.repository.LocalTrackResolution
import com.omako.asmr.data.repository.OfflineScannerRepository
import com.omako.asmr.data.repository.WorkDetailRepository
import com.omako.asmr.domain.model.AudioFxPreset
import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.BuiltInAudioFxPresets
import com.omako.asmr.domain.model.EchoMode
import com.omako.asmr.domain.model.PlaybackHistoryItem
import com.omako.asmr.domain.model.WorkItem
import com.omako.asmr.domain.model.WorkTrackNode
import com.omako.asmr.domain.parser.LrcDocument
import com.omako.asmr.domain.parser.LrcLine
import com.omako.asmr.domain.parser.LrcVttSrtParser
import com.omako.asmr.domain.parser.SubtitlePairing
import androidx.documentfile.provider.DocumentFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class LoopMode { OFF, ALL, ONE }

enum class SleepTimerAction { PAUSE, STOP }

data class SleepTimerState(
    val active: Boolean = false,
    val remainingSeconds: Int = 0,
    val action: SleepTimerAction = SleepTimerAction.PAUSE
)

data class PlayerUiState(
    val currentWork: WorkItem? = null,
    val queue: List<WorkTrackNode> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val loopMode: LoopMode = LoopMode.OFF,
    val shuffleEnabled: Boolean = false,
    val fxState: AudioFxState = AudioFxState(),
    val lrcDocument: LrcDocument? = null,
    val activeLyricIndex: Int = -1,
    val isTranslatingLyrics: Boolean = false,
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val errorMessage: String? = null
) {
    val currentTrack: WorkTrackNode?
        get() = queue.getOrNull(currentIndex)

    val activeLyricText: String?
        get() = lrcDocument?.lines?.getOrNull(activeLyricIndex)?.let { line ->
            val trans = line.translatedText
            if (!trans.isNullOrBlank() && trans != line.text) "${line.text}\n$trans" else line.text
        }
}

@Singleton
class PlaybackController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val engine: ExoAudioEngine,
    private val configRepository: ConfigRepository,
    private val historyRepository: HistoryRepository,
    private val offlineScannerRepository: OfflineScannerRepository,
    private val workDetailRepository: WorkDetailRepository,
    private val translatorClient: GoogleTranslatorClient,
    private val appLockManager: AppLockManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var lastHistorySaveTimeMs = 0L
    private var sleepJob: Job? = null
    private var trackLoadJob: Job? = null
    private var lyricLoadJob: Job? = null
    private var fxSaveJob: Job? = null
    private var hasLoadedInitialFx = false
    @Volatile
    private var latestFxState: AudioFxState = AudioFxState()
    private var lastConfig: AppConfig = AppConfig()
    private val shuffleHistory = ArrayDeque<Int>()
    private var handlingAutoAdvance = false
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null

    init {
        appLockManager.onLockTriggered = { pause() }

        scope.launch {
            configRepository.configFlow.collectLatest { cfg ->
                val prevTarget = lastConfig.subtitleTranslateTarget
                val prevOffset = lastConfig.subtitleOffsetMs
                val prevFloating = lastConfig.floatingLyricsEnabled
                lastConfig = cfg
                val fx = cfg.toAudioFxState()
                if (!hasLoadedInitialFx || (fxSaveJob?.isActive != true && fx != latestFxState)) {
                    hasLoadedInitialFx = true
                    latestFxState = fx
                    _state.update { it.copy(fxState = fx) }
                    engine.applyFx(fx)
                }

                if (prevOffset != cfg.subtitleOffsetMs) {
                    refreshActiveLyricIndex(_state.value.positionMs)
                }
                if (prevTarget != cfg.subtitleTranslateTarget && _state.value.currentTrack != null) {
                    loadLyricsForCurrentTrack()
                }
                if (prevFloating != cfg.floatingLyricsEnabled) {
                    syncFloatingLyricsOverlay(cfg.floatingLyricsEnabled)
                }
            }
        }

        scope.launch {
            engine.snapshot.collectLatest { snap ->
                val dur = snap.durationMs.takeIf { it > 0L }
                    ?: ((_state.value.currentTrack?.durationSec ?: 0.0) * 1000.0).toLong().coerceAtLeast(0L)

                _state.update {
                    it.copy(
                        isPlaying = snap.isPlaying,
                        isBuffering = snap.isBuffering,
                        positionMs = snap.positionMs,
                        durationMs = dur,
                        bufferedMs = snap.bufferedMs,
                        errorMessage = snap.errorMessage
                    )
                }
                refreshActiveLyricIndex(snap.positionMs)
                maybeSaveHistory(force = false)

                if (snap.isEnded && !handlingAutoAdvance) {
                    handlingAutoAdvance = true
                    onTrackEnded()
                    handlingAutoAdvance = false
                }
            }
        }
    }

    fun playWork(
        work: WorkItem,
        tracks: List<WorkTrackNode>,
        startIndex: Int = 0,
        startPositionMs: Long = 0L
    ) {
        if (tracks.isEmpty()) return
        val idx = startIndex.coerceIn(0, tracks.lastIndex)
        ensureServiceStarted()
        _state.update {
            it.copy(
                currentWork = work,
                queue = tracks,
                currentIndex = idx,
                lrcDocument = null,
                activeLyricIndex = -1
            )
        }
        loadAndPlayIndex(idx, startPositionMs)
    }

    fun playNextInQueue(work: WorkItem, track: WorkTrackNode) {
        val currentQueue = _state.value.queue.toMutableList()
        if (currentQueue.isEmpty() || _state.value.currentWork?.id != work.id) {
            playWork(work, listOf(track), 0)
            return
        }
        val insertIdx = (_state.value.currentIndex + 1).coerceIn(0, currentQueue.size)
        currentQueue.add(insertIdx, track)
        _state.update { it.copy(queue = currentQueue) }
    }

    fun addToQueue(work: WorkItem, track: WorkTrackNode) {
        val currentQueue = _state.value.queue.toMutableList()
        if (currentQueue.isEmpty()) {
            playWork(work, listOf(track), 0)
            return
        }
        currentQueue.add(track)
        _state.update { it.copy(queue = currentQueue) }
    }

    /** Removes the track at [index] from the active queue while keeping `currentIndex` and shuffle history aligned. */
    fun removeFromQueue(index: Int) {
        val st = _state.value
        val currentQueue = st.queue.toMutableList()
        if (index !in currentQueue.indices) return

        currentQueue.removeAt(index)
        val updatedShuffle = shuffleHistory.mapNotNull { prevIdx ->
            when {
                prevIdx == index -> null
                prevIdx > index -> prevIdx - 1
                else -> prevIdx
            }
        }
        shuffleHistory.clear()
        updatedShuffle.forEach { shuffleHistory.addLast(it) }

        if (currentQueue.isEmpty()) {
            dismissPlayer()
            return
        }

        val curIdx = st.currentIndex
        when {
            index < curIdx -> {
                _state.update { it.copy(queue = currentQueue, currentIndex = curIdx - 1) }
            }
            index == curIdx -> {
                saveHistoryImmediate()
                val nextIdx = curIdx.coerceAtMost(currentQueue.lastIndex)
                _state.update {
                    it.copy(
                        queue = currentQueue,
                        currentIndex = nextIdx,
                        lrcDocument = null,
                        activeLyricIndex = -1,
                        errorMessage = null
                    )
                }
                loadAndPlayIndex(nextIdx, 0L)
            }
            else -> {
                _state.update { it.copy(queue = currentQueue) }
            }
        }
    }

    fun playIndex(index: Int, startPositionMs: Long = 0L) {
        val queue = _state.value.queue
        if (index !in queue.indices) return
        saveHistoryImmediate()
        _state.update {
            it.copy(
                currentIndex = index,
                lrcDocument = null,
                activeLyricIndex = -1,
                errorMessage = null
            )
        }
        loadAndPlayIndex(index, startPositionMs)
    }

    fun togglePlayPause() {
        if (_state.value.isPlaying) {
            pause()
        } else {
            play()
        }
    }

    fun play() {
        val st = _state.value
        val snap = engine.snapshot.value
        if (snap.isEnded && st.currentIndex in st.queue.indices) {
            playIndex(st.currentIndex, 0L)
            return
        }
        ensureServiceStarted()
        engine.play()
    }

    fun pause() {
        engine.pause()
        saveHistoryImmediate()
    }

    fun stop(stopService: Boolean = false) {
        saveHistoryImmediate()
        engine.stop()
        _state.update { it.copy(isPlaying = false, positionMs = 0L) }
        if (stopService) {
            context.stopService(Intent(context, PlaybackService::class.java))
            context.stopService(Intent(context, FloatingLyricOverlayService::class.java))
        }
    }

    fun dismissPlayer() {
        stop(stopService = true)
        _state.update {
            it.copy(
                currentWork = null,
                queue = emptyList(),
                currentIndex = -1,
                lrcDocument = null,
                activeLyricIndex = -1,
                isTranslatingLyrics = false,
                errorMessage = null
            )
        }
    }

    suspend fun setFloatingLyricsEnabled(enabled: Boolean) {
        configRepository.update { it.copy(floatingLyricsEnabled = enabled) }
        syncFloatingLyricsOverlay(enabled)
    }

    fun syncFloatingLyricsOverlay(enabled: Boolean = lastConfig.floatingLyricsEnabled) {
        val svcIntent = Intent(context, FloatingLyricOverlayService::class.java)
        if (enabled && Settings.canDrawOverlays(context)) {
            runCatching { context.startService(svcIntent) }
        } else if (!enabled) {
            runCatching { context.stopService(svcIntent) }
        }
    }

    fun seekTo(positionMs: Long) {
        val st = _state.value
        val maxDur = st.durationMs
        val clamped = if (maxDur > 0L) positionMs.coerceIn(0L, maxDur) else positionMs.coerceAtLeast(0L)
        if (engine.snapshot.value.isEnded && st.currentIndex in st.queue.indices) {
            playIndex(st.currentIndex, clamped)
            return
        }
        engine.seekTo(clamped)
        refreshActiveLyricIndex(clamped)
    }

    fun seekBySeconds(deltaSeconds: Int) {
        val target = (_state.value.positionMs + deltaSeconds * 1000L).coerceAtLeast(0L)
        seekTo(target)
    }

    fun next() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        val nextIdx = if (st.shuffleEnabled && st.queue.size > 1) {
            shuffleHistory.addLast(st.currentIndex)
            val candidates = st.queue.indices.filter { it != st.currentIndex }
            candidates.random()
        } else {
            val candidate = st.currentIndex + 1
            if (candidate < st.queue.size) candidate
            else if (st.loopMode == LoopMode.ALL) 0
            else return
        }
        playIndex(nextIdx)
    }

    fun previous() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        if (st.positionMs > 4000L) {
            seekTo(0L)
            return
        }
        val prevIdx = if (st.shuffleEnabled && shuffleHistory.isNotEmpty()) {
            shuffleHistory.removeLast()
        } else {
            val candidate = st.currentIndex - 1
            if (candidate >= 0) candidate
            else if (st.loopMode == LoopMode.ALL) st.queue.lastIndex
            else 0
        }
        playIndex(prevIdx)
    }

    fun cycleLoopMode() {
        val next = when (_state.value.loopMode) {
            LoopMode.OFF -> LoopMode.ALL
            LoopMode.ALL -> LoopMode.ONE
            LoopMode.ONE -> LoopMode.OFF
        }
        _state.update { it.copy(loopMode = next) }
    }

    fun setLoopMode(mode: LoopMode) {
        _state.update { it.copy(loopMode = mode) }
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffleEnabled = !it.shuffleEnabled) }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        _state.update { it.copy(shuffleEnabled = enabled) }
    }

    fun updateFxState(newState: AudioFxState) {
        hasLoadedInitialFx = true
        latestFxState = newState
        _state.update { it.copy(fxState = newState) }
        engine.applyFx(newState)
        fxSaveJob?.cancel()
        fxSaveJob = scope.launch {
            delay(150L)
            configRepository.update { cfg -> cfg.withAudioFxState(latestFxState) }
        }
    }

    fun applyFxPreset(preset: AudioFxPreset) {
        updateFxState(preset.state.copy(presetKey = preset.key))
    }

    fun resetFx() {
        applyFxPreset(BuiltInAudioFxPresets.off)
    }

    fun startSleepTimer(minutes: Int, action: SleepTimerAction) {
        sleepJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(sleepTimer = SleepTimerState()) }
            return
        }
        val totalSec = minutes * 60
        _state.update {
            it.copy(sleepTimer = SleepTimerState(active = true, remainingSeconds = totalSec, action = action))
        }
        sleepJob = scope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000L)
                remaining--
                _state.update {
                    it.copy(sleepTimer = SleepTimerState(active = true, remainingSeconds = remaining, action = action))
                }
            }
            _state.update { it.copy(sleepTimer = SleepTimerState()) }
            when (action) {
                SleepTimerAction.PAUSE -> pause()
                SleepTimerAction.STOP -> stop(stopService = true)
            }
        }
    }

    fun cancelSleepTimer() {
        sleepJob?.cancel()
        _state.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    fun saveHistoryImmediate() {
        maybeSaveHistory(force = true)
    }

    private fun loadAndPlayIndex(index: Int, startPositionMs: Long) {
        val work = _state.value.currentWork ?: return
        val track = _state.value.queue.getOrNull(index) ?: return

        trackLoadJob?.cancel()
        lyricLoadJob?.cancel()
        _state.update { it.copy(isPlaying = true, isBuffering = true, errorMessage = null) }

        trackLoadJob = scope.launch {
            // Rescan this work's folder if present on disk so externally edited/added .lrc files apply immediately
            offlineScannerRepository.rescanWork(work.id)

            if (_state.value.currentWork?.id != work.id || _state.value.currentIndex != index) {
                return@launch
            }

            // Offline-first resolution
            val offlineMatch = offlineScannerRepository.findLocalAudioResolution(work.id, track.relPath)
            val sourceUri = offlineMatch?.audioUri?.toString()
                ?: track.localUri
                ?: track.streamUrl
                ?: return@launch

            val headers = buildHeadersForSource(sourceUri)
            engine.load(
                uriOrUrl = sourceUri,
                headers = headers,
                startPositionMs = startPositionMs,
                playWhenReady = true
            )
            engine.applyFx(_state.value.fxState)
            loadLyricsForCurrentTrack(offlineMatch)
            saveHistoryImmediate()
        }
    }

    fun reloadLyricsForWork(workId: Long) {
        if (_state.value.currentWork?.id == workId && _state.value.currentTrack != null) {
            loadLyricsForCurrentTrack()
        }
    }

    private fun loadLyricsForCurrentTrack(offlineResolutionOverride: LocalTrackResolution? = null) {
        lyricLoadJob?.cancel()
        val work = _state.value.currentWork ?: return
        val track = _state.value.currentTrack ?: return
        val targetLang = lastConfig.subtitleTranslateTarget

        lyricLoadJob = scope.launch(Dispatchers.IO) {
            if (offlineResolutionOverride == null) {
                offlineScannerRepository.rescanWork(work.id)
            }
            val resolution = offlineResolutionOverride
                ?: offlineScannerRepository.findLocalAudioResolution(work.id, track.relPath)

            val localSubUri = resolution?.subtitleUri
                ?: track.pairedLocalSubtitleUri?.let { Uri.parse(it) }
                ?: track.pairedSubtitleNode?.localUri?.let { Uri.parse(it) }
            val localTranslatedMap = resolution?.translatedSubtitlesByLang
                ?: track.pairedLocalSubtitlesByLang.mapValues { Uri.parse(it.value) }

            val rawAndExt: Pair<String, String>? = when {
                localSubUri != null -> {
                    val content = readUriText(localSubUri)
                    val ext = resolveUriDisplayName(localSubUri).substringAfterLast('.', "lrc")
                    content?.let { it to ext }
                }
                track.pairedSubtitleNode?.streamUrl != null -> {
                    val url = track.pairedSubtitleNode.streamUrl
                    val content = runCatching { workDetailRepository.fetchRawText(url) }.getOrNull()
                    content?.let { it to track.pairedSubtitleNode.extension }
                }
                else -> null
            }

            if (rawAndExt == null) {
                if (_state.value.currentTrack?.id == track.id) {
                    _state.update { it.copy(lrcDocument = null, activeLyricIndex = -1, isTranslatingLyrics = false) }
                }
                return@launch
            }

            val parsed = LrcVttSrtParser.parse(rawAndExt.first, rawAndExt.second)
            if (_state.value.currentTrack?.id != track.id) return@launch
            _state.update { it.copy(lrcDocument = parsed) }
            refreshActiveLyricIndex(_state.value.positionMs)

            if (targetLang != "off" && parsed.lines.isNotEmpty()) {
                val primaryLang = localSubUri?.let { SubtitlePairing.extractLanguageSuffix(resolveUriDisplayName(it)) }
                if (primaryLang == targetLang) {
                    // Paired file itself is already in the target language (e.g. only track.id.lrc exists)
                    val alreadyTranslated = parsed.copy(
                        lines = parsed.lines.map { it.copy(translatedText = it.text) }
                    )
                    if (_state.value.currentTrack?.id != track.id) return@launch
                    _state.update { it.copy(lrcDocument = alreadyTranslated, isTranslatingLyrics = false) }
                    refreshActiveLyricIndex(_state.value.positionMs)
                    return@launch
                }

                val localTargetUri = localTranslatedMap[targetLang]
                if (localTargetUri != null && localTargetUri != localSubUri) {
                    val origMod = localSubUri?.let { getUriLastModified(it) } ?: 0L
                    val transMod = getUriLastModified(localTargetUri)
                    val origIsNewer = origMod > 0L && transMod > 0L && origMod > transMod + 2000L
                    if (!origIsNewer) {
                        val transText = readUriText(localTargetUri)
                        if (!transText.isNullOrBlank()) {
                            val transExt = resolveUriDisplayName(localTargetUri).substringAfterLast('.', "lrc")
                            val parsedTrans = LrcVttSrtParser.parse(transText, transExt)
                            if (parsedTrans.lines.isNotEmpty()) {
                                val preferTransTiming = transMod > 0L && origMod > 0L && transMod > origMod + 2000L
                                val merged = mergeLocalTranslatedLyrics(parsed, parsedTrans, preferTransTiming)
                                if (_state.value.currentTrack?.id != track.id) return@launch
                                _state.update { it.copy(lrcDocument = merged, isTranslatingLyrics = false) }
                                refreshActiveLyricIndex(_state.value.positionMs)
                                return@launch
                            }
                        }
                    }
                }

                _state.update { it.copy(isTranslatingLyrics = true) }
                val translatedDoc = runCatching {
                    translatorClient.translateDocument(
                        doc = parsed,
                        targetLang = targetLang,
                        sourceKey = "${work.id}:${track.relPath}",
                        fromDownloadQueue = false
                    )
                }.getOrDefault(parsed)
                if (_state.value.currentTrack?.id != track.id) return@launch
                _state.update { it.copy(lrcDocument = translatedDoc, isTranslatingLyrics = false) }
                refreshActiveLyricIndex(_state.value.positionMs)
            }
        }
    }

    private fun resolveUriDisplayName(uri: Uri): String {
        if (uri.scheme == "file" && uri.path != null) {
            return java.io.File(uri.path!!).name
        }
        return runCatching {
            DocumentFile.fromSingleUri(context, uri)?.name
        }.getOrNull() ?: uri.lastPathSegment ?: uri.toString()
    }

    private fun getUriLastModified(uri: Uri): Long {
        return runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                java.io.File(uri.path!!).lastModified()
            } else {
                DocumentFile.fromSingleUri(context, uri)?.lastModified() ?: 0L
            }
        }.getOrDefault(0L)
    }

    private fun readUriText(uri: Uri): String? {
        return runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                java.io.File(uri.path!!).readText()
            } else {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }
        }.getOrNull()
    }

    private fun refreshActiveLyricIndex(positionMs: Long) {
        val doc = _state.value.lrcDocument ?: return
        val idx = doc.findActiveIndex(positionMs, lastConfig.subtitleOffsetMs)
        if (idx != _state.value.activeLyricIndex) {
            _state.update { it.copy(activeLyricIndex = idx) }
        }
    }

    private fun onTrackEnded() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        when {
            st.loopMode == LoopMode.ONE -> playIndex(st.currentIndex, 0L)
            st.shuffleEnabled && st.queue.size > 1 -> next()
            st.currentIndex + 1 < st.queue.size -> playIndex(st.currentIndex + 1, 0L)
            st.loopMode == LoopMode.ALL -> playIndex(0, 0L)
            else -> {
                _state.update { it.copy(isPlaying = false) }
                saveHistoryImmediate()
            }
        }
    }

    private fun maybeSaveHistory(force: Boolean) {
        val st = _state.value
        val work = st.currentWork ?: return
        val track = st.currentTrack ?: return
        val now = System.currentTimeMillis()
        if (!force && (now - lastHistorySaveTimeMs) < 5000L) return
        lastHistorySaveTimeMs = now

        val item = PlaybackHistoryItem(
            workId = work.id,
            rjCode = work.rjCode,
            title = work.title,
            circleName = work.circleName,
            vas = work.vas.map { it.name },
            mainCoverUrl = work.mainCoverUrl,
            samCoverUrl = work.samCoverUrl,
            hasSubtitle = work.hasSubtitle,
            rating = work.rating,
            lastTrackTitle = track.title,
            lastTrackRelPath = track.relPath,
            positionMs = st.positionMs,
            durationMs = st.durationMs,
            playedAt = now
        )
        scope.launch(Dispatchers.IO) {
            historyRepository.saveProgress(item)
        }
    }

    private fun buildHeadersForSource(source: String): Map<String, String> {
        if (!source.startsWith("http", ignoreCase = true)) return emptyMap()
        val host = HostNormalizer.normalize(lastConfig.serverUrl)
        val headers = mutableMapOf("User-Agent" to AuthAndHostInterceptor.DESKTOP_USER_AGENT)
        if (lastConfig.authToken.isNotBlank()) {
            headers["Authorization"] = "Bearer ${lastConfig.authToken}"
        }
        if (lastConfig.serverCookie.isNotBlank()) {
            headers["Cookie"] = lastConfig.serverCookie
        }
        if (HostNormalizer.isOfficial(host)) {
            headers["Referer"] = "https://www.asmr.one/"
            headers["Origin"] = "https://www.asmr.one"
        }
        return headers
    }

    private fun ensureServiceStarted() {
        if (mediaControllerFuture == null) {
            runCatching {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                mediaControllerFuture = MediaController.Builder(context, token).buildAsync()
            }
        }
        runCatching {
            context.startService(Intent(context, PlaybackService::class.java))
        }
        syncFloatingLyricsOverlay(lastConfig.floatingLyricsEnabled)
    }
}

fun AppConfig.toAudioFxState(): AudioFxState = AudioFxState(
    presetKey = fxPresetKey,
    layeredEnabled = fxLayeredEnabled,
    layeredDelayMs = fxLayeredDelayMs,
    layeredDry = fxLayeredDry,
    layeredGain = fxLayeredGain,
    eqBassDb = fxEqBassDb,
    eqMidDb = fxEqMidDb,
    eqTrebleDb = fxEqTrebleDb,
    compAmount = fxCompAmount,
    boostDb = fxBoostDb,
    limiterEnabled = fxLimiterEnabled,
    spatialWidth = fxSpatialWidth,
    pitchSemitones = fxPitchSemitones,
    echoMode = EchoMode.fromKey(fxEchoMode),
    echoInGain = fxEchoInGain,
    echoOutGain = fxEchoOutGain,
    echoDelayMs = fxEchoDelayMs,
    echoDecay = fxEchoDecay,
    echoTap2Ratio = fxEchoTap2Ratio,
    speed = fxSpeed
)

fun AppConfig.withAudioFxState(fx: AudioFxState): AppConfig = copy(
    fxPresetKey = fx.presetKey,
    fxLayeredEnabled = fx.layeredEnabled,
    fxLayeredDelayMs = fx.layeredDelayMs,
    fxLayeredDry = fx.layeredDry,
    fxLayeredGain = fx.layeredGain,
    fxEqBassDb = fx.eqBassDb,
    fxEqMidDb = fx.eqMidDb,
    fxEqTrebleDb = fx.eqTrebleDb,
    fxCompAmount = fx.compAmount,
    fxBoostDb = fx.fxBoostDbSafe(),
    fxLimiterEnabled = fx.limiterEnabled,
    fxSpatialWidth = fx.spatialWidth,
    fxPitchSemitones = fx.pitchSemitones,
    fxEchoMode = fx.echoMode.key,
    fxEchoInGain = fx.echoInGain,
    fxEchoOutGain = fx.echoOutGain,
    fxEchoDelayMs = fx.echoDelayMs,
    fxEchoDecay = fx.echoDecay,
    fxEchoTap2Ratio = fx.echoTap2Ratio,
    fxSpeed = fx.speed
)

private fun AudioFxState.fxBoostDbSafe(): Float = boostDb.coerceIn(0f, 25f)

internal fun mergeLocalTranslatedLyrics(
    original: LrcDocument,
    translated: LrcDocument,
    preferTranslatedTiming: Boolean
): LrcDocument {
    if (original.lines.isEmpty()) return translated
    if (translated.lines.isEmpty()) return original

    if (original.lines.size == translated.lines.size) {
        val merged = original.lines.mapIndexed { idx, orig ->
            val trans = translated.lines[idx]
            LrcLine(
                timeMs = if (preferTranslatedTiming) trans.timeMs else orig.timeMs,
                text = orig.text,
                translatedText = trans.text
            )
        }
        return LrcDocument(
            lines = merged,
            offsetMs = if (preferTranslatedTiming) translated.offsetMs else original.offsetMs
        )
    }

    if (preferTranslatedTiming) {
        val merged = translated.lines.map { trans ->
            val matchedOrig = original.lines.firstOrNull { it.timeMs == trans.timeMs }
                ?: original.lines.minByOrNull { kotlin.math.abs(it.timeMs - trans.timeMs) }
                    ?.takeIf { kotlin.math.abs(it.timeMs - trans.timeMs) <= 350L }
            LrcLine(
                timeMs = trans.timeMs,
                text = matchedOrig?.text ?: trans.text,
                translatedText = trans.text
            )
        }
        return LrcDocument(lines = merged, offsetMs = translated.offsetMs)
    }

    val merged = original.lines.map { orig ->
        val matchedTrans = translated.lines.firstOrNull { it.timeMs == orig.timeMs }
            ?: translated.lines.minByOrNull { kotlin.math.abs(it.timeMs - orig.timeMs) }
                ?.takeIf { kotlin.math.abs(it.timeMs - orig.timeMs) <= 350L }
        orig.copy(translatedText = matchedTrans?.text)
    }
    return original.copy(lines = merged)
}
