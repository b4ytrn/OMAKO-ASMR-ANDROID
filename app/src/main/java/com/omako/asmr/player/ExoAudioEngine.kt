package com.omako.asmr.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import com.omako.asmr.domain.model.AudioFxState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

/**
 * Pure Media3 ExoPlayer audio engine optimized for long-form ASMR streaming & offline playback.
 *
 * Uses [OmakoPcmAudioProcessor] in-pipeline for sample-accurate real-time Audio FX
 * (Layered ASMR, 3-band EQ, Whisper Compressor, Boost, Limiter, 3D Spatial, Echo)
 * alongside ExoPlayer's native pitch & speed time-stretching, large back-buffered
 * streaming cache, CBR seeking optimization, and battery-aware position polling.
 */
@Singleton
@OptIn(UnstableApi::class)
class ExoAudioEngine @Inject constructor(
    @ApplicationContext private val context: Context
) : AudioEngine {

    private val _snapshot = MutableStateFlow(AudioEngineSnapshot())
    override val snapshot: StateFlow<AudioEngineSnapshot> = _snapshot.asStateFlow()

    private val initialized = AtomicBoolean(false)
    private val pcmAudioProcessor = OmakoPcmAudioProcessor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)

    @Volatile
    private var currentFxState = AudioFxState()
    private var exoPlayer: ExoPlayer? = null
    private var pollRunnable: Runnable? = null

    override fun initialize() {
        if (initialized.getAndSet(true)) return
        runOnMain { ensurePlayerLocked() }
    }

    override fun load(
        uriOrUrl: String,
        headers: Map<String, String>,
        startPositionMs: Long,
        playWhenReady: Boolean
    ) {
        initialize()
        val startMs = startPositionMs.coerceAtLeast(0L)
        _snapshot.update {
            it.copy(
                isPlaying = playWhenReady,
                isBuffering = true,
                isEnded = false,
                positionMs = startMs,
                durationMs = 0L,
                bufferedMs = 0L,
                errorMessage = null
            )
        }

        runOnMain {
            val player = ensurePlayerLocked()
            val ua = headers["User-Agent"] ?: DEFAULT_USER_AGENT
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(ua)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(20_000)
                .setAllowCrossProtocolRedirects(true)

            val requestHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            if (requestHeaders.isNotEmpty()) {
                httpFactory.setDefaultRequestProperties(requestHeaders)
            }

            val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
            val mediaSource = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
                .createMediaSource(MediaItem.fromUri(uriOrUrl))

            pcmAudioProcessor.updateFxState(currentFxState)
            player.playbackParameters = buildPlaybackParameters(currentFxState)
            player.setMediaSource(mediaSource, startMs)
            player.prepare()
            player.playWhenReady = playWhenReady
            schedulePollingLocked()
        }
    }

    override fun play() {
        _snapshot.update { it.copy(isPlaying = true, isEnded = false) }
        runOnMain {
            val player = ensurePlayerLocked()
            if (player.playbackState == Player.STATE_ENDED) {
                player.seekTo(0L)
            }
            player.play()
            schedulePollingLocked()
        }
    }

    override fun pause() {
        _snapshot.update { it.copy(isPlaying = false) }
        runOnMain {
            exoPlayer?.let { p ->
                p.pause()
                syncSnapshotFromPlayerLocked(p)
            }
            stopPollingLocked()
        }
    }

    override fun stop() {
        _snapshot.update { AudioEngineSnapshot() }
        runOnMain {
            stopPollingLocked()
            exoPlayer?.stop()
        }
    }

    override fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(positionMs = clamped, isEnded = false) }
        runOnMain {
            exoPlayer?.let { p ->
                p.seekTo(clamped)
                syncSnapshotFromPlayerLocked(p)
            }
        }
    }

    override fun applyFx(state: AudioFxState) {
        currentFxState = state
        pcmAudioProcessor.updateFxState(state)
        runOnMain {
            exoPlayer?.let { p ->
                p.playbackParameters = buildPlaybackParameters(state)
            }
        }
    }

    override fun release() {
        if (!initialized.getAndSet(false)) return
        pcmAudioProcessor.reset()
        runOnMain {
            stopPollingLocked()
            exoPlayer?.release()
            exoPlayer = null
        }
    }

    private fun ensurePlayerLocked(): ExoPlayer {
        exoPlayer?.let { return it }

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 120_000,
                /* bufferForPlaybackMs = */ 1_500,
                /* bufferForPlaybackAfterRebufferMs = */ 3_000
            )
            .setBackBuffer(
                /* backBufferDurationMs = */ 30_000,
                /* retainBackBufferFromKeyframe = */ false
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context.applicationContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(false)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf<AudioProcessor>(pcmAudioProcessor))
                    .build()
            }
        }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)

        val player = ExoPlayer.Builder(context.applicationContext, renderersFactory)
            .setLoadControl(loadControl)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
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
                syncSnapshotFromPlayerLocked(player)
                if (playbackState == Player.STATE_BUFFERING || player.isPlaying) {
                    schedulePollingLocked()
                } else {
                    stopPollingLocked()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncSnapshotFromPlayerLocked(player)
                if (isPlaying || player.playbackState == Player.STATE_BUFFERING) {
                    schedulePollingLocked()
                } else {
                    stopPollingLocked()
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                val sr = player.audioFormat?.sampleRate?.takeIf { it > 0 } ?: return
                _snapshot.update { it.copy(sampleRateHz = sr) }
            }

            override fun onPlayerError(error: PlaybackException) {
                stopPollingLocked()
                _snapshot.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = error.localizedMessage ?: error.message ?: "Playback error"
                    )
                }
            }
        })

        player.playbackParameters = buildPlaybackParameters(currentFxState)
        exoPlayer = player
        return player
    }

    private fun syncSnapshotFromPlayerLocked(player: ExoPlayer) {
        val state = player.playbackState
        val sampleRate = player.audioFormat?.sampleRate?.takeIf { it > 0 } ?: _snapshot.value.sampleRateHz
        _snapshot.update {
            it.copy(
                isPlaying = player.isPlaying,
                isBuffering = state == Player.STATE_BUFFERING,
                isEnded = state == Player.STATE_ENDED,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.coerceAtLeast(0L),
                bufferedMs = player.bufferedPosition.coerceAtLeast(0L),
                sampleRateHz = sampleRate
            )
        }
    }

    private fun schedulePollingLocked() {
        if (pollRunnable != null) return
        val runnable = object : Runnable {
            override fun run() {
                val player = exoPlayer ?: run {
                    pollRunnable = null
                    return
                }
                syncSnapshotFromPlayerLocked(player)
                if (player.isPlaying || player.playbackState == Player.STATE_BUFFERING) {
                    mainHandler.postDelayed(this, POLL_INTERVAL_MS)
                } else {
                    pollRunnable = null
                }
            }
        }
        pollRunnable = runnable
        mainHandler.postDelayed(runnable, POLL_INTERVAL_MS)
    }

    private fun stopPollingLocked() {
        pollRunnable?.let { mainHandler.removeCallbacks(it) }
        pollRunnable = null
    }

    private fun buildPlaybackParameters(state: AudioFxState): PlaybackParameters {
        val speed = state.speed.coerceIn(0.75f, 1.35f)
        val pitch = 2.0.pow(state.pitchSemitones.coerceIn(-4f, 4f) / 12.0).toFloat().coerceIn(0.5f, 2.0f)
        return PlaybackParameters(speed, pitch)
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }

    private companion object {
        private const val POLL_INTERVAL_MS = 250L
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
