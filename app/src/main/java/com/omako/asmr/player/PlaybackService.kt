package com.omako.asmr.player

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.media.AudioAttributes as PlatformAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.omako.asmr.MainActivity
import com.omako.asmr.core.config.ConfigRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var playbackController: PlaybackController

    @Inject
    lateinit var configRepository: ConfigRepository

    private var mediaSession: MediaSession? = null
    private lateinit var bridgePlayer: OmakoMedia3Player
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var audioManager: AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var noisyReceiverRegistered = false
    private var isFloatingBound = false

    private val floatingConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) = Unit
        override fun onServiceDisconnected(name: ComponentName?) {
            isFloatingBound = false
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                playbackController.pause()
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> playbackController.pause()
        }
    }

    companion object {
        private const val ACTION_REWIND_10 = "com.omako.asmr.ACTION_REWIND_10"
        private const val ACTION_FORWARD_10 = "com.omako.asmr.ACTION_FORWARD_10"
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager

        bridgePlayer = OmakoMedia3Player(Looper.getMainLooper(), playbackController)

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rewindCmd = SessionCommand(ACTION_REWIND_10, Bundle.EMPTY)
        val forwardCmd = SessionCommand(ACTION_FORWARD_10, Bundle.EMPTY)
        val rewindBtn = CommandButton.Builder()
            .setDisplayName("-10s")
            .setIconResId(android.R.drawable.ic_media_rew)
            .setSessionCommand(rewindCmd)
            .build()
        val forwardBtn = CommandButton.Builder()
            .setDisplayName("+10s")
            .setIconResId(android.R.drawable.ic_media_ff)
            .setSessionCommand(forwardCmd)
            .build()

        mediaSession = MediaSession.Builder(this, bridgePlayer)
            .setSessionActivity(sessionActivity)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                        .add(rewindCmd)
                        .add(forwardCmd)
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        ACTION_REWIND_10 -> playbackController.seekBySeconds(-10)
                        ACTION_FORWARD_10 -> playbackController.seekBySeconds(10)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
            .also { session ->
                session.setCustomLayout(listOf(rewindBtn, forwardBtn))
            }

        ContextCompat.registerReceiver(
            this,
            becomingNoisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_EXPORTED
        )
        noisyReceiverRegistered = true

        serviceScope.launch {
            var lastSyncKey = ""
            var lastSyncedPosMs = -1L
            playbackController.state.collectLatest { st ->
                if (st.isPlaying) {
                    requestAudioFocus()
                }
                val syncKey = buildString {
                    append(st.currentWork?.id).append('|')
                    append(st.currentIndex).append('|')
                    append(st.queue.size).append('|')
                    append(st.isPlaying).append('|')
                    append(st.isBuffering).append('|')
                    append(st.durationMs).append('|')
                    append(st.loopMode).append('|')
                    append(st.shuffleEnabled).append('|')
                    append(st.fxState.speed).append('|')
                    append(st.activeLyricText)
                }
                val posDelta = kotlin.math.abs(st.positionMs - lastSyncedPosMs)
                if (syncKey != lastSyncKey || posDelta >= 1000L) {
                    lastSyncKey = syncKey
                    lastSyncedPosMs = st.positionMs
                    bridgePlayer.syncFromController(st)
                }
            }
        }

        serviceScope.launch {
            configRepository.configFlow
                .map { it.floatingLyricsEnabled }
                .distinctUntilChanged()
                .collectLatest { enabled ->
                    if (enabled && Settings.canDrawOverlays(this@PlaybackService)) {
                        bindFloatingOverlay()
                    } else {
                        unbindFloatingOverlay()
                        runCatching {
                            stopService(Intent(this@PlaybackService, FloatingLyricOverlayService::class.java))
                        }
                    }
                }
        }
    }

    private fun bindFloatingOverlay() {
        if (isFloatingBound) return
        val intent = Intent(this, FloatingLyricOverlayService::class.java)
        isFloatingBound = runCatching {
            bindService(intent, floatingConnection, Context.BIND_AUTO_CREATE)
        }.getOrDefault(false)
    }

    private fun unbindFloatingOverlay() {
        if (!isFloatingBound) return
        runCatching { unbindService(floatingConnection) }
        isFloatingBound = false
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!playbackController.state.value.isPlaying) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        unbindFloatingOverlay()
        playbackController.saveHistoryImmediate()
        abandonAudioFocus()
        if (noisyReceiverRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun requestAudioFocus() {
        if (focusRequest == null) {
            val attrs = PlatformAudioAttributes.Builder()
                .setUsage(PlatformAudioAttributes.USAGE_MEDIA)
                .setContentType(PlatformAudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(attrs)
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
        }
        focusRequest?.let { audioManager.requestAudioFocus(it) }
    }

    private fun abandonAudioFocus() {
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
    }
}

@OptIn(UnstableApi::class)
private class OmakoMedia3Player(
    looper: Looper,
    private val controller: PlaybackController
) : SimpleBasePlayer(looper) {

    private val mainHandler = Handler(looper)
    private var uiState = PlayerUiState()

    private val audioAttrs = AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
        .build()

    fun syncFromController(newState: PlayerUiState) {
        uiState = newState
        if (Looper.myLooper() == mainHandler.looper) {
            invalidateState()
        } else {
            mainHandler.post { invalidateState() }
        }
    }

    override fun getState(): State {
        val work = uiState.currentWork
        val artworkUri = work?.mainCoverUrl?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val subtitleLine = uiState.activeLyricText

        val playlistData = uiState.queue.mapIndexed { idx, track ->
            val metadata = MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(work?.circleName?.ifBlank { work.rjCode } ?: "")
                .setAlbumTitle(work?.title ?: "")
                .setSubtitle(subtitleLine)
                .setArtworkUri(artworkUri)
                .build()

            val mediaItem = MediaItem.Builder()
                .setMediaId("${work?.id ?: 0}:${track.relPath}:$idx")
                .setMediaMetadata(metadata)
                .build()

            val durUs = if (idx == uiState.currentIndex && uiState.durationMs > 0L) {
                uiState.durationMs * 1000L
            } else if (track.durationSec > 0.0) {
                (track.durationSec * 1_000_000.0).toLong()
            } else {
                C.TIME_UNSET
            }

            MediaItemData.Builder("${work?.id ?: 0}:${track.relPath}:$idx")
                .setMediaItem(mediaItem)
                .setMediaMetadata(metadata)
                .setDurationUs(durUs)
                .setIsSeekable(true)
                .build()
        }

        val playbackState = when {
            playlistData.isEmpty() -> Player.STATE_IDLE
            uiState.isBuffering -> Player.STATE_BUFFERING
            else -> Player.STATE_READY
        }

        val currentIdx = if (uiState.currentIndex in playlistData.indices) {
            uiState.currentIndex
        } else {
            C.INDEX_UNSET
        }

        val repeatMode = when (uiState.loopMode) {
            LoopMode.OFF -> Player.REPEAT_MODE_OFF
            LoopMode.ALL -> Player.REPEAT_MODE_ALL
            LoopMode.ONE -> Player.REPEAT_MODE_ONE
        }

        val commands = Player.Commands.Builder()
            .addAll(
                Player.COMMAND_PLAY_PAUSE,
                Player.COMMAND_PREPARE,
                Player.COMMAND_STOP,
                Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                Player.COMMAND_SEEK_BACK,
                Player.COMMAND_SEEK_FORWARD,
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                Player.COMMAND_SET_REPEAT_MODE,
                Player.COMMAND_SET_SHUFFLE_MODE,
                Player.COMMAND_SET_SPEED_AND_PITCH,
                Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                Player.COMMAND_GET_TIMELINE,
                Player.COMMAND_GET_METADATA,
                Player.COMMAND_GET_AUDIO_ATTRIBUTES,
                Player.COMMAND_RELEASE
            )
            .build()

        val safePos = uiState.positionMs.coerceAtLeast(0L)
        val safeBuf = maxOf(safePos, uiState.bufferedMs)

        return State.Builder()
            .setAvailableCommands(commands)
            .setAudioAttributes(audioAttrs)
            .setPlayWhenReady(uiState.isPlaying, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackState(playbackState)
            .setIsLoading(uiState.isBuffering && playlistData.isNotEmpty())
            .setRepeatMode(repeatMode)
            .setShuffleModeEnabled(uiState.shuffleEnabled)
            .setPlaybackParameters(PlaybackParameters(uiState.fxState.speed.coerceIn(0.75f, 1.35f)))
            .setPlaylist(playlistData)
            .setCurrentMediaItemIndex(currentIdx)
            .setContentPositionMs(PositionSupplier.getConstant(safePos))
            .setContentBufferedPositionMs(PositionSupplier.getConstant(safeBuf))
            .build()
    }

    override fun handlePrepare(): ListenableFuture<*> {
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> {
        val currentFx = uiState.fxState
        controller.updateFxState(currentFx.copy(speed = playbackParameters.speed.coerceIn(0.75f, 1.35f)))
        return Futures.immediateVoidFuture()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        if (playWhenReady) controller.play() else controller.pause()
        return Futures.immediateVoidFuture()
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (mediaItemIndex != C.INDEX_UNSET && mediaItemIndex != uiState.currentIndex) {
            controller.playIndex(mediaItemIndex, if (positionMs == C.TIME_UNSET) 0L else positionMs)
        } else if (positionMs != C.TIME_UNSET) {
            controller.seekTo(positionMs)
        } else {
            when (seekCommand) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> controller.next()
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> controller.previous()
            }
        }
        return Futures.immediateVoidFuture()
    }

    override fun handleSetRepeatMode(repeatMode: Int): ListenableFuture<*> {
        val mode = when (repeatMode) {
            Player.REPEAT_MODE_ALL -> LoopMode.ALL
            Player.REPEAT_MODE_ONE -> LoopMode.ONE
            else -> LoopMode.OFF
        }
        controller.setLoopMode(mode)
        return Futures.immediateVoidFuture()
    }

    override fun handleSetShuffleModeEnabled(shuffleModeEnabled: Boolean): ListenableFuture<*> {
        controller.setShuffleEnabled(shuffleModeEnabled)
        return Futures.immediateVoidFuture()
    }

    override fun handleStop(): ListenableFuture<*> {
        controller.stop(stopService = false)
        return Futures.immediateVoidFuture()
    }

    override fun handleRelease(): ListenableFuture<*> {
        controller.saveHistoryImmediate()
        return Futures.immediateVoidFuture()
    }
}
