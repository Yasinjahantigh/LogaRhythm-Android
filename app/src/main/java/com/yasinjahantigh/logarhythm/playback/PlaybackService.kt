package com.yasinjahantigh.logarhythm.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.MainActivity
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.room.MusicDao
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground MediaSessionService running ExoPlayer.
 * Manages audio focus, audio becoming noisy events, system notifications,
 * equalizer audio session attachment, and background sleep timer.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.yasinjahantigh.logarhythm.action.PLAY_PAUSE"
        const val ACTION_NEXT = "com.yasinjahantigh.logarhythm.action.NEXT"
        const val ACTION_PREVIOUS = "com.yasinjahantigh.logarhythm.action.PREVIOUS"
        private const val ACTION_TOGGLE_SHUFFLE = "com.yasinjahantigh.logarhythm.action.TOGGLE_SHUFFLE"
        private const val ACTION_CYCLE_REPEAT = "com.yasinjahantigh.logarhythm.action.CYCLE_REPEAT"
        const val ACTION_SET_PREFERRED_AUDIO_DEVICE =
            "com.yasinjahantigh.logarhythm.action.SET_PREFERRED_AUDIO_DEVICE"
        const val EXTRA_AUDIO_DEVICE_ID = "audio_device_id"

        /**
         * The player of the running service. The widget reads playback state from it because the
         * app side controller keeps a stale session when the service is restarted by the system.
         */
        @Volatile
        var livePlayer: Player? = null
            private set

        /** Set when a widget command had to start the service from the background. */
        const val EXTRA_FORCE_FOREGROUND_ON_START =
            "com.yasinjahantigh.logarhythm.extra.FORCE_FOREGROUND_ON_START"
    }

    @Inject
    lateinit var playerController: PlayerController

    @Inject
    lateinit var equalizerManager: EqualizerManager

    @Inject
    lateinit var sleepTimerManager: SleepTimerManager

    @Inject
    lateinit var preferencesManager: PreferencesManager

    @Inject
    lateinit var musicDao: MusicDao

    @Inject
    lateinit var queuePersistenceManager: QueuePersistenceManager

    @Inject
    lateinit var stereoBalanceAudioProcessor: StereoBalanceAudioProcessor

    @Inject
    lateinit var audioOutputManager: AudioOutputManager

    @Inject
    lateinit var floatingLyricsManager: com.yasinjahantigh.logarhythm.feature.floating.FloatingLyricsManager

    @Inject
    lateinit var syncManager: com.yasinjahantigh.logarhythm.data.sync.SyncManager

    private var mediaSession: MediaSession? = null
    private var enhancer: PlaybackEnhancer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var coldRestoreJob: kotlinx.coroutines.Job? = null
    @Volatile
    private var pendingColdStartAction: String? = null

    private val sessionCallback = object : MediaSession.Callback {
        @OptIn(UnstableApi::class)
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SET_PREFERRED_AUDIO_DEVICE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        @OptIn(UnstableApi::class)
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_TOGGLE_SHUFFLE -> playerController.toggleShuffle()
                ACTION_CYCLE_REPEAT -> playerController.cycleRepeat()
                ACTION_SET_PREFERRED_AUDIO_DEVICE -> {
                    val deviceId = args.getInt(EXTRA_AUDIO_DEVICE_ID, -1)
                    val deviceInfo = audioOutputManager.findOutputDeviceInfo(deviceId)
                    (mediaSession?.player as? ExoPlayer)?.setPreferredAudioDevice(deviceInfo)
                }
                else -> return Futures.immediateFuture(
                    SessionResult(SessionError.ERROR_NOT_SUPPORTED)
                )
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
            updateNotificationButtons()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        // Local files never stall on a network, so a short buffer is plenty and keeps RAM low.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(10_000, 20_000, 1_000, 2_000)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: android.content.Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(stereoBalanceAudioProcessor))
                    .build()
            }
        }

        // Tracker modules are the only tracks Media3 cannot decode. Their data source is swapped for
        // a cached WAV on the loading thread, so nothing blocks the main thread and the module in
        // the library stays untouched. Rendering the next item happens during normal pre-buffering.
        val dataSourceFactory = ResolvingDataSource.Factory(DefaultDataSource.Factory(this)) { spec ->
            if (TrackerPlayback.isModuleUri(spec.uri)) {
                val rendered = TrackerPlayback.renderBlocking(this, spec.uri)
                if (rendered != null) spec.withUri(Uri.parse(rendered)) else spec
            } else {
                spec
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setLoadControl(loadControl)
            // Keeps the CPU awake for local playback with the screen off (no stutter on idle devices).
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        livePlayer = player
        audioOutputManager.preferredDeviceId
            ?.let { audioOutputManager.findOutputDeviceInfo(it) }
            ?.let { player.setPreferredAudioDevice(it) }

        scope.launch {
            preferencesManager.stereoBalance.collect { stereoBalanceAudioProcessor.setStereoBalance(it) }
        }
        scope.launch {
            preferencesManager.monoAudio.collect { stereoBalanceAudioProcessor.setMonoAudio(it) }
        }

        enhancer = PlaybackEnhancer(this, player, preferencesManager, musicDao, sleepTimerManager)
            .also { it.start() }

        // Attach Sleep Timer to player
        sleepTimerManager.attachPlayer(player)

        // The widget follows the service player, so it has to be told about every state change.
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                com.yasinjahantigh.logarhythm.data.analytics.AppLog.e(
                    "PlaybackSvc",
                    "Player error code=${error.errorCodeName} (${error.errorCode})",
                    error
                )
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(this@PlaybackService)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(this@PlaybackService)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(this@PlaybackService)
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(this@PlaybackService)
            }
        })

        // Widgets now focus on crisp static metadata + controls without lagging seconds/bars,
        // so updates are driven cleanly by playback/queue/mode transitions instead of 10s timers.

        // Attach Equalizer to player audio session and observe changes
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioSessionIdChanged(eventTime: AnalyticsListener.EventTime, audioSessionId: Int) {
                equalizerManager.attachAudioSession(audioSessionId)
            }
        })
        val initialSessionId = player.audioSessionId
        if (initialSessionId != C.AUDIO_SESSION_ID_UNSET && initialSessionId != 0) {
            equalizerManager.attachAudioSession(initialSessionId)
        }

        val sessionActivityIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val bitmapLoader = AudioBitmapLoader(this)

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(bitmapLoader)
            .setCallback(sessionCallback)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_music_placeholder)
                }
        )

        updateNotificationButtons()
        com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(this)
        syncManager.onPlaybackServiceStarted()
        scope.launch {
            combine(playerController.shuffle, playerController.repeatMode) { _, _ -> }
                .collect { updateNotificationButtons() }
        }
    }

    @OptIn(UnstableApi::class)
    private fun updateNotificationButtons() {
        val session = mediaSession ?: return
        val shuffle = playerController.shuffle.value
        val repeatMode = playerController.repeatMode.value
        session.setMediaButtonPreferences(
            listOf(
                CommandButton.Builder(
                    if (shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
                )
                    .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .setDisplayName(getString(R.string.cd_shuffle))
                    .build(),
                CommandButton.Builder(
                    when (repeatMode) {
                        Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
                        Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
                        else -> CommandButton.ICON_REPEAT_OFF
                    }
                )
                    .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                    .setDisplayName(
                        getString(
                            if (repeatMode == Player.REPEAT_MODE_ONE) R.string.cd_repeat_one
                            else R.string.cd_repeat
                        )
                    )
                    .build()
            )
        )
    }

    @OptIn(UnstableApi::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = mediaSession?.player
        val action = intent?.action
        val widgetCommand = action == ACTION_PLAY_PAUSE || action == ACTION_NEXT ||
            action == ACTION_PREVIOUS ||
            intent?.getBooleanExtra(EXTRA_FORCE_FOREGROUND_ON_START, false) == true
        if (widgetCommand) {
            // The command may have started the service from the background, so the notification
            // has to be posted before the foreground service start deadline runs out.
            mediaSession?.let { session -> runCatching { onUpdateNotification(session, true) } }
        }
        if (player != null && player.mediaItemCount == 0 &&
            (action == ACTION_PLAY_PAUSE || action == ACTION_NEXT || action == ACTION_PREVIOUS)
        ) {
            if (coldRestoreJob?.isActive == true) {
                pendingColdStartAction = action
                return super.onStartCommand(intent, flags, startId)
            }
            pendingColdStartAction = null
            coldRestoreJob = scope.launch(Dispatchers.Main) {
                val restored = queuePersistenceManager.restoreQueue()
                if (restored != null && player.mediaItemCount == 0) {
                    player.setMediaItems(
                        restored.tracks.map(MediaItemMapper::toMediaItem),
                        restored.currentIndex,
                        restored.positionMs
                    )
                    player.prepare()
                }
                val actionToRun = pendingColdStartAction ?: action
                pendingColdStartAction = null
                executePlayerAction(player, actionToRun)
                mediaSession?.let { session -> runCatching { onUpdateNotification(session, true) } }
                com.yasinjahantigh.logarhythm.widget.MusicWidgetUpdater.requestUpdate(this@PlaybackService)
            }
            return super.onStartCommand(intent, flags, startId)
        }
        executePlayerAction(player, action)
        return super.onStartCommand(intent, flags, startId)
    }

    private fun executePlayerAction(player: Player?, action: String?) {
        when (action) {
            ACTION_PLAY_PAUSE -> {
                if (player != null) {
                    if (player.isPlaying) player.pause() else player.play()
                }
            }
            ACTION_NEXT -> {
                player?.seekToNextMediaItem()
            }
            ACTION_PREVIOUS -> {
                if (player != null) {
                    if (player.currentPosition > 3000L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    } else {
                        player.seekTo(0L)
                    }
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        syncManager.onPlaybackServiceDestroyed()
        floatingLyricsManager.stop()
        scope.cancel()
        livePlayer = null
        enhancer?.release()
        enhancer = null
        sleepTimerManager.detachPlayer()
        equalizerManager.release()
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }
}
