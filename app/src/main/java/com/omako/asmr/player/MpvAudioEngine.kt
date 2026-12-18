package com.omako.asmr.player

import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.omako.asmr.domain.model.AudioFxState
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.jdtech.mpv.MPVLib
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.lang.reflect.Proxy
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MpvAudioEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : AudioEngine {

    private val _snapshot = MutableStateFlow(AudioEngineSnapshot())
    override val snapshot: StateFlow<AudioEngineSnapshot> = _snapshot.asStateFlow()

    private val initialized = AtomicBoolean(false)
    private val useFallbackExo = AtomicBoolean(false)
    private val suppressEndUntilStartFile = AtomicBoolean(false)
    private val hasActiveFile = AtomicBoolean(false)
    private var observerProxy: MPVLib.EventObserver? = null
    @Volatile
    private var currentFxState = AudioFxState()
    @Volatile
    private var pendingStartPositionMs: Long = 0L
    private var exoPlayer: ExoPlayer? = null
    private var exoEqualizer: Equalizer? = null
    private var exoLoudness: LoudnessEnhancer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var exoPollRunnable: Runnable? = null

    // Dedicated single-thread executor for all JNI MPVLib calls so we never block the main thread
    // and never re-enter MPVLib synchronously from inside the native mpv event callback thread.
    private val mpvExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "omako-mpv-thread").apply { isDaemon = true }
    }

    companion object {
        private const val MPV_EVENT_START_FILE = 6
        private const val MPV_EVENT_END_FILE = 7
        private const val MPV_EVENT_FILE_LOADED = 8
    }

    fun setForceCompatibilityEngine(forceExo: Boolean) {
        val prev = useFallbackExo.getAndSet(forceExo)
        if (prev == forceExo) return
        if (forceExo) {
            mpvExecutor.execute { runCatching { MPVLib.command(arrayOf("stop")) } }
            initFallbackExoPlayer()
        } else {
            mainHandler.post { exoPlayer?.pause() }
            if (!initialized.getAndSet(true)) {
                mpvExecutor.execute { initMpvInternal() }
            }
        }
    }

    override fun initialize() {
        if (initialized.getAndSet(true)) return
        mpvExecutor.execute {
            initMpvInternal()
        }
    }

    private fun initMpvInternal() {
        if (useFallbackExo.get()) return
        try {
            MPVLib.create(context.applicationContext)
            MPVLib.setOptionString("config", "no")
            MPVLib.setOptionString("vo", "null")
            MPVLib.setOptionString("vid", "no")
            MPVLib.setOptionString("ao", "audiotrack")
            MPVLib.setOptionString("sub-font-provider", "none")
            MPVLib.setOptionString("audio-pitch-correction", "yes")
            MPVLib.setOptionString("pause", "yes")
            MPVLib.setOptionString("cache", "yes")
            MPVLib.setOptionString("demuxer-max-bytes", "67108864")
            MPVLib.setOptionString("demuxer-max-back-bytes", "16777216")
            MPVLib.setOptionString("keep-open", "no")
            MPVLib.init()

            MPVLib.observeProperty("time-pos", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("duration", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("pause", MPVLib.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("paused-for-cache", MPVLib.MPV_FORMAT_FLAG)
            MPVLib.observeProperty("demuxer-cache-duration", MPVLib.MPV_FORMAT_DOUBLE)
            MPVLib.observeProperty("audio-params/samplerate", MPVLib.MPV_FORMAT_INT64)
            MPVLib.observeProperty("eof-reached", MPVLib.MPV_FORMAT_FLAG)

            val proxy = Proxy.newProxyInstance(
                MPVLib.EventObserver::class.java.classLoader,
                arrayOf(MPVLib.EventObserver::class.java)
            ) { proxyInstance, method, args ->
                if (method.declaringClass == Any::class.java) {
                    return@newProxyInstance when (method.name) {
                        "hashCode" -> System.identityHashCode(proxyInstance)
                        "equals" -> proxyInstance === args?.getOrNull(0)
                        "toString" -> "MpvEventObserverProxy"
                        else -> null
                    }
                }
                handleObserverInvocation(method.name, args)
                Unit
            } as MPVLib.EventObserver

            observerProxy = proxy
            MPVLib.addObserver(proxy)
            applyFx(currentFxState)
        } catch (t: Throwable) {
            useFallbackExo.set(true)
            initFallbackExoPlayer()
            _snapshot.update { it.copy(errorMessage = "libmpv fallback: ${t.message}") }
        }
    }

    private fun handleObserverInvocation(methodName: String, args: Array<Any?>?) {
        if (args == null) return
        when (methodName) {
            "eventProperty" -> {
                val prop = args.getOrNull(0) as? String ?: return
                val value = args.getOrNull(1)
                when (prop) {
                    "time-pos" -> {
                        val sec = (value as? Number)?.toDouble() ?: return
                        val posMs = (sec * 1000.0).toLong().coerceAtLeast(0L)
                        _snapshot.update { it.copy(positionMs = posMs) }
                    }
                    "duration" -> {
                        val sec = (value as? Number)?.toDouble() ?: return
                        val durMs = (sec * 1000.0).toLong().coerceAtLeast(0L)
                        _snapshot.update { it.copy(durationMs = durMs) }
                    }
                    "pause" -> {
                        val paused = value as? Boolean ?: return
                        _snapshot.update { it.copy(isPlaying = !paused) }
                    }
                    "paused-for-cache" -> {
                        val buffering = value as? Boolean ?: return
                        _snapshot.update { it.copy(isBuffering = buffering) }
                    }
                    "demuxer-cache-duration" -> {
                        val cacheSec = (value as? Number)?.toDouble() ?: return
                        _snapshot.update { snap ->
                            val buf = snap.positionMs + (cacheSec * 1000.0).toLong().coerceAtLeast(0L)
                            snap.copy(bufferedMs = buf)
                        }
                    }
                    "audio-params/samplerate" -> {
                        val sr = (value as? Number)?.toInt() ?: return
                        if (sr > 0 && sr != _snapshot.value.sampleRateHz) {
                            _snapshot.update { it.copy(sampleRateHz = sr) }
                            applyFx(currentFxState)
                        }
                    }
                    "eof-reached" -> {
                        val eof = value as? Boolean ?: return
                        if (eof) {
                            _snapshot.update { it.copy(isEnded = true, isPlaying = false) }
                        }
                    }
                }
            }
            "event" -> {
                val eventId = (args.getOrNull(0) as? Number)?.toInt() ?: return
                when (eventId) {
                    MPV_EVENT_START_FILE -> {
                        suppressEndUntilStartFile.set(false)
                        hasActiveFile.set(true)
                        _snapshot.update { it.copy(isBuffering = true, isEnded = false, errorMessage = null) }
                    }
                    MPV_EVENT_FILE_LOADED -> {
                        suppressEndUntilStartFile.set(false)
                        hasActiveFile.set(true)
                        _snapshot.update { it.copy(isBuffering = false, isEnded = false) }
                        val seekTarget = pendingStartPositionMs
                        pendingStartPositionMs = 0L
                        if (seekTarget > 0L && _snapshot.value.positionMs < seekTarget - 1200L) {
                            mpvExecutor.execute {
                                runCatching {
                                    MPVLib.command(arrayOf("seek", (seekTarget / 1000.0).toString(), "absolute"))
                                }
                            }
                        }
                        applyFx(currentFxState)
                    }
                    MPV_EVENT_END_FILE -> {
                        if (suppressEndUntilStartFile.getAndSet(false)) {
                            return
                        }
                        hasActiveFile.set(false)
                        val currentPos = _snapshot.value.positionMs
                        val totalDur = _snapshot.value.durationMs
                        val naturalEnd = totalDur > 0L && currentPos >= (totalDur - 1500L)
                        _snapshot.update {
                            it.copy(
                                isBuffering = false,
                                isPlaying = false,
                                isEnded = naturalEnd
                            )
                        }
                    }
                }
            }
            "endFile" -> {
                if (suppressEndUntilStartFile.getAndSet(false)) {
                    return
                }
                hasActiveFile.set(false)
                val reason = (args.getOrNull(0) as? Number)?.toInt() ?: 0
                _snapshot.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = false,
                        isEnded = (reason == 0)
                    )
                }
            }
        }
    }

    override fun load(
        uriOrUrl: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        playWhenReady: Boolean
    ) {
        if (!initialized.getAndSet(true)) {
            mpvExecutor.execute { initMpvInternal() }
        }

        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        _snapshot.update {
            it.copy(
                isPlaying = playWhenReady,
                isBuffering = true,
                isEnded = false,
                positionMs = pendingStartPositionMs,
                durationMs = 0L,
                bufferedMs = 0L,
                errorMessage = null
            )
        }

        mpvExecutor.execute {
            if (useFallbackExo.get()) {
                loadFallbackExo(uriOrUrl, headers, startPositionMs, playWhenReady)
                return@execute
            }

            runCatching {
                val ua = headers["User-Agent"] ?: AuthAndHostInterceptorFallback.DEFAULT_UA
                MPVLib.setPropertyString("user-agent", ua)
                MPVLib.setPropertyString("referrer", headers["Referer"].orEmpty())

                val extraHeaders = headers
                    .filterKeys { !it.equals("User-Agent", ignoreCase = true) && !it.equals("Referer", ignoreCase = true) }
                    .entries
                    .joinToString(",") { "${it.key}: ${it.value}" }
                MPVLib.setPropertyString("http-header-fields", extraHeaders)
                MPVLib.setPropertyString(
                    "start",
                    if (startPositionMs > 0L) "+${startPositionMs / 1000.0}" else "none"
                )
                MPVLib.setPropertyBoolean("pause", !playWhenReady)

                if (hasActiveFile.get()) {
                    suppressEndUntilStartFile.set(true)
                }
                val resolvedSource = resolvePlayableSource(uriOrUrl)
                MPVLib.command(arrayOf("loadfile", resolvedSource, "replace"))
            }.onFailure { t ->
                suppressEndUntilStartFile.set(false)
                _snapshot.update { it.copy(isBuffering = false, errorMessage = t.message) }
            }
        }
    }

    private fun resolvePlayableSource(uriOrUrl: String): String {
        return when {
            uriOrUrl.startsWith("file://") -> Uri.parse(uriOrUrl).path ?: uriOrUrl
            uriOrUrl.startsWith("content://") -> {
                val pfd = context.contentResolver.openFileDescriptor(Uri.parse(uriOrUrl), "r")
                if (pfd != null) {
                    "fdclose://${pfd.detachFd()}"
                } else {
                    uriOrUrl
                }
            }
            else -> uriOrUrl
        }
    }

    override fun play() {
        _snapshot.update { it.copy(isPlaying = true, isEnded = false) }
        mpvExecutor.execute {
            if (useFallbackExo.get()) {
                mainHandler.post { exoPlayer?.play() }
                return@execute
            }
            runCatching { MPVLib.setPropertyBoolean("pause", false) }
        }
    }

    override fun pause() {
        _snapshot.update { it.copy(isPlaying = false) }
        mpvExecutor.execute {
            if (useFallbackExo.get()) {
                mainHandler.post { exoPlayer?.pause() }
                return@execute
            }
            runCatching { MPVLib.setPropertyBoolean("pause", true) }
        }
    }

    override fun stop() {
        _snapshot.update { AudioEngineSnapshot() }
        mpvExecutor.execute {
            if (useFallbackExo.get()) {
                mainHandler.post { exoPlayer?.stop() }
                return@execute
            }
            runCatching { MPVLib.command(arrayOf("stop")) }
        }
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(positionMs = clamped, isEnded = false) }
        mpvExecutor.execute {
            if (useFallbackExo.get()) {
                mainHandler.post { exoPlayer?.seekTo(clamped) }
                return@execute
            }
            val sec = clamped / 1000.0
            runCatching { MPVLib.command(arrayOf("seek", sec.toString(), "absolute")) }
        }
    }

    override fun applyFx(state: AudioFxState) {
        currentFxState = state
        if (useFallbackExo.get()) {
            mainHandler.post {
                exoPlayer?.let { p ->
                    p.playbackParameters = PlaybackParameters(state.speed.coerceIn(0.75f, 1.35f))
                    applyNativeAndroidFx(p.audioSessionId, state)
                }
            }
            return
        }
        if (!initialized.get()) return
        mpvExecutor.execute {
            val sr = _snapshot.value.sampleRateHz
            val afString = AudioFxChainBuilder.buildLavfiFilterString(state, sr)
            val applied = runCatching {
                if (afString.isBlank()) {
                    MPVLib.command(arrayOf("af", "clr"))
                    MPVLib.setPropertyString("af", "")
                } else {
                    MPVLib.command(arrayOf("af", "set", afString))
                }
            }.isSuccess
            if (!applied && afString.isNotBlank()) {
                // Fallback to property API if `af set` command is unsupported, then core volume/EQ if needed
                runCatching { MPVLib.setPropertyString("af", afString) }.onFailure {
                    val safeCore = buildSafeCoreLavfi(state)
                    runCatching { MPVLib.setPropertyString("af", safeCore) }
                }
            }
            runCatching {
                MPVLib.setPropertyDouble("speed", state.speed.coerceIn(0.75f, 1.35f).toDouble())
            }
        }
    }

    private fun buildSafeCoreLavfi(state: AudioFxState): String {
        val stages = mutableListOf<String>()
        if (kotlin.math.abs(state.eqBassDb) >= 0.05f) {
            stages.add("lowshelf=f=140:g=${"%.2f".format(java.util.Locale.US, state.eqBassDb)}:t=q:w=0.7")
        }
        if (kotlin.math.abs(state.eqMidDb) >= 0.05f) {
            stages.add("equalizer=f=2400:t=q:w=1.2:g=${"%.2f".format(java.util.Locale.US, state.eqMidDb)}")
        }
        if (kotlin.math.abs(state.eqTrebleDb) >= 0.05f) {
            stages.add("treble=f=7500:g=${"%.2f".format(java.util.Locale.US, state.eqTrebleDb)}:t=q:w=0.7")
        }
        val boost = state.boostDb.coerceIn(0f, 25f)
        if (boost >= 0.5f) {
            stages.add("volume=${"%.2f".format(java.util.Locale.US, boost)}dB")
        }
        if (state.echoMode != com.omako.asmr.domain.model.EchoMode.OFF) {
            stages.add("aecho=0.85:0.88:55:0.25")
        }
        return if (stages.isEmpty()) "" else "lavfi=[${stages.joinToString(",")}]"
    }

    private fun applyNativeAndroidFx(audioSessionId: Int, state: AudioFxState) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        runCatching {
            val eq = exoEqualizer ?: Equalizer(0, audioSessionId).also { exoEqualizer = it }
            val anyEq = kotlin.math.abs(state.eqBassDb) >= 0.05f ||
                kotlin.math.abs(state.eqMidDb) >= 0.05f ||
                kotlin.math.abs(state.eqTrebleDb) >= 0.05f
            eq.enabled = anyEq
            if (anyEq) {
                val bands = eq.numberOfBands.toInt()
                for (b in 0 until bands) {
                    val freqHz = eq.getCenterFreq(b.toShort()) / 1000
                    val targetDb = when {
                        freqHz < 300 -> state.eqBassDb
                        freqHz < 4000 -> state.eqMidDb
                        else -> state.eqTrebleDb
                    }
                    val levelMb = (targetDb * 100f).toInt()
                        .coerceIn(eq.bandLevelRange[0].toInt(), eq.bandLevelRange[1].toInt())
                    eq.setBandLevel(b.toShort(), levelMb.toShort())
                }
            }
        }
        runCatching {
            val loud = exoLoudness ?: LoudnessEnhancer(audioSessionId).also { exoLoudness = it }
            val boostMb = (state.boostDb.coerceIn(0f, 25f) * 100f).toInt()
            loud.enabled = boostMb >= 50
            if (boostMb >= 50) {
                loud.setTargetGain(boostMb)
            }
        }
    }

    override fun release() {
        if (!initialized.getAndSet(false)) return
        exoPollRunnable?.let { mainHandler.removeCallbacks(it) }
        runCatching { exoEqualizer?.release() }
        runCatching { exoLoudness?.release() }
        exoEqualizer = null
        exoLoudness = null
        exoPlayer?.let { p -> mainHandler.post { p.release() } }
        exoPlayer = null
        mpvExecutor.execute {
            if (!useFallbackExo.get()) {
                runCatching {
                    observerProxy?.let { MPVLib.removeObserver(it) }
                    MPVLib.destroy()
                }
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun initFallbackExoPlayer() {
        mainHandler.post {
            val player = ExoPlayer.Builder(context.applicationContext)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                        .build(),
                    true
                )
                .build()
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    _snapshot.update {
                        it.copy(
                            isBuffering = playbackState == Player.STATE_BUFFERING,
                            isEnded = playbackState == Player.STATE_ENDED,
                            durationMs = player.duration.coerceAtLeast(0L)
                        )
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _snapshot.update { it.copy(isPlaying = isPlaying) }
                }

                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    applyNativeAndroidFx(audioSessionId, currentFxState)
                }
            })
            exoPlayer = player
            val runnable = object : Runnable {
                override fun run() {
                    val p = exoPlayer ?: return
                    _snapshot.update {
                        it.copy(
                            positionMs = p.currentPosition.coerceAtLeast(0L),
                            bufferedMs = p.bufferedPosition.coerceAtLeast(0L),
                            durationMs = p.duration.coerceAtLeast(0L)
                        )
                    }
                    mainHandler.postDelayed(this, 400L)
                }
            }
            exoPollRunnable = runnable
            mainHandler.post(runnable)
        }
    }

    private fun loadFallbackExo(
        uriOrUrl: String,
        headers: Map<String, String>,
        startPosMs: Long,
        playWhenReady: Boolean
    ) {
        mainHandler.post {
            val p = exoPlayer ?: return@post
            val ua = headers["User-Agent"] ?: AuthAndHostInterceptorFallback.DEFAULT_UA
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setAllowCrossProtocolRedirects(true)
            val requestHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            if (requestHeaders.isNotEmpty()) {
                httpFactory.setDefaultRequestProperties(requestHeaders)
            }
            val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
            val mediaSource = DefaultMediaSourceFactory(dataSourceFactory)
                .createMediaSource(MediaItem.fromUri(uriOrUrl))
            p.setMediaSource(mediaSource, startPosMs.coerceAtLeast(0L))
            p.prepare()
            p.playWhenReady = playWhenReady
        }
    }

    private object AuthAndHostInterceptorFallback {
        const val DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
