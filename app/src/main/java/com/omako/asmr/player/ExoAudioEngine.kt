package com.omako.asmr.player

import android.content.Context
import android.net.Uri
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
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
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
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Named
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
    @ApplicationContext private val context: Context,
    @Named("plainOkHttp") private val plainOkHttpClient: OkHttpClient
) : AudioEngine {

    private val _snapshot = MutableStateFlow(AudioEngineSnapshot())
    override val snapshot: StateFlow<AudioEngineSnapshot> = _snapshot.asStateFlow()

    private val initialized = AtomicBoolean(false)
    private val pcmAudioProcessor = OmakoPcmAudioProcessor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
    private val streamHttpClient: OkHttpClient by lazy {
        plainOkHttpClient.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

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
            val httpFactory = OkHttpStreamDataSource.Factory(
                client = streamHttpClient,
                userAgent = ua,
                defaultHeaders = headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
            )

            val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
            val mediaUri = if (uriOrUrl.startsWith("/")) Uri.fromFile(File(uriOrUrl)) else Uri.parse(uriOrUrl)
            val mediaSource = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
                .createMediaSource(MediaItem.fromUri(mediaUri))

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
                    .setEnableAudioTrackPlaybackParams(enableAudioOutputPlaybackParams)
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
                val detail = error.cause?.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: error.localizedMessage
                    ?: error.message
                    ?: "Playback error"
                _snapshot.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "${error.errorCodeName}: $detail"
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

/**
 * Lightweight OkHttp-backed Media3 DataSource preserving HTTP/2, connection pooling,
 * byte-range seeking, and safe cross-host redirect handling without extra Media3 artifacts.
 */
@OptIn(UnstableApi::class)
private class OkHttpStreamDataSource(
    private val client: OkHttpClient,
    private val userAgent: String,
    private val defaultHeaders: Map<String, String>
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(
        private val client: OkHttpClient,
        private val userAgent: String,
        private val defaultHeaders: Map<String, String>
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = OkHttpStreamDataSource(client, userAgent, defaultHeaders)
    }

    private var dataSpec: DataSpec? = null
    private var currentCall: Call? = null
    private var response: Response? = null
    private var responseByteStream: InputStream? = null
    private var opened = false
    private var bytesToRead = 0L
    private var bytesRead = 0L

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.bytesRead = 0L
        transferInitializing(dataSpec)

        val reqBuilder = Request.Builder().url(dataSpec.uri.toString())
        reqBuilder.header("User-Agent", userAgent)
        for ((k, v) in defaultHeaders) {
            reqBuilder.header(k, v)
        }
        for ((k, v) in dataSpec.httpRequestHeaders) {
            reqBuilder.header(k, v)
        }
        if (dataSpec.position > 0L || dataSpec.length != C.LENGTH_UNSET.toLong()) {
            val start = dataSpec.position
            val rangeHeader = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                "bytes=$start-${start + dataSpec.length - 1}"
            } else {
                "bytes=$start-"
            }
            reqBuilder.header("Range", rangeHeader)
        }

        val call = client.newCall(reqBuilder.build())
        currentCall = call
        val resp = call.execute()
        response = resp
        val code = resp.code
        if (code == 416) {
            closeConnectionQuietly()
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        if (!resp.isSuccessful) {
            val msg = resp.message
            closeConnectionQuietly()
            throw IOException("HTTP $code${if (msg.isNotBlank()) " $msg" else ""}")
        }

        val body = resp.body ?: run {
            closeConnectionQuietly()
            throw IOException("Empty HTTP response body")
        }
        responseByteStream = body.byteStream()
        opened = true
        transferStarted(dataSpec)

        val bytesToSkip = if (code == 200 && dataSpec.position > 0L) dataSpec.position else 0L
        val contentLength = body.contentLength()
        bytesToRead = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            contentLength != C.LENGTH_UNSET.toLong() && contentLength >= bytesToSkip -> contentLength - bytesToSkip
            else -> C.LENGTH_UNSET.toLong()
        }

        if (bytesToSkip > 0L) {
            skipFully(bytesToSkip, dataSpec)
        }
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining == 0L) return C.RESULT_END_OF_INPUT
            val maxRead = minOf(length.toLong(), remaining).toInt()
            return readInternal(buffer, offset, maxRead)
        }
        return readInternal(buffer, offset, length)
    }

    private fun readInternal(buffer: ByteArray, offset: Int, maxRead: Int): Int {
        val stream = responseByteStream ?: return C.RESULT_END_OF_INPUT
        val read = stream.read(buffer, offset, maxRead)
        if (read == -1) return C.RESULT_END_OF_INPUT
        bytesRead += read
        bytesTransferred(read)
        return read
    }

    private fun skipFully(bytesToSkip: Long, dataSpec: DataSpec) {
        val stream = responseByteStream ?: return
        var remaining = bytesToSkip
        val skipBuf = ByteArray(4096)
        while (remaining > 0L) {
            if (Thread.currentThread().isInterrupted) {
                throw InterruptedIOException()
            }
            val read = stream.read(skipBuf, 0, minOf(remaining, skipBuf.size.toLong()).toInt())
            if (read == -1) {
                throw EOFException("Stream ended before seek offset (${dataSpec.position})")
            }
            remaining -= read
        }
    }

    override fun getUri(): Uri? {
        return response?.request?.url?.toString()?.let { Uri.parse(it) } ?: dataSpec?.uri
    }

    override fun getResponseHeaders(): Map<String, List<String>> {
        return response?.headers?.toMultimap() ?: emptyMap()
    }

    override fun close() {
        dataSpec = null
        closeConnectionQuietly()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeConnectionQuietly() {
        runCatching { responseByteStream?.close() }
        responseByteStream = null
        runCatching { response?.close() }
        response = null
        runCatching { currentCall?.cancel() }
        currentCall = null
    }
}
