package com.yasinjahantigh.logarhythm.feature.floating

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.MainActivity
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.core.utils.ArtworkColorExtractor
import com.yasinjahantigh.logarhythm.data.analytics.AppLog
import com.yasinjahantigh.logarhythm.data.datastore.FloatingLyricsPreferences
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.data.datastore.ThemePreferences
import com.yasinjahantigh.logarhythm.domain.lyrics.LyricsInstrumentalDetector
import com.yasinjahantigh.logarhythm.domain.model.LyricLine
import com.yasinjahantigh.logarhythm.domain.model.Lyrics
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.repository.LyricsRepository
import com.yasinjahantigh.logarhythm.playback.PlaybackService
import com.yasinjahantigh.logarhythm.playback.PlayerController
import com.yasinjahantigh.logarhythm.ui.components.cleanMetaOrNull
import com.yasinjahantigh.logarhythm.ui.theme.LogaRhythmTheme
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * Coordinates the two independent transparent system overlays:
 * 1. A touch-passthrough frameless center lyric overlay (zero box/frame, animated lines).
 * 2. A tiny edge-docked circular orb that blooms into circular radial playback satellites on tap.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class FloatingLyricsManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val playerController: PlayerController,
    private val lyricsRepository: LyricsRepository,
    private val preferencesManager: PreferencesManager
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val overlayContext: Context by lazy { ContextThemeWrapper(context, R.style.Theme_LogaRhythm) }
    private val density = context.resources.displayMetrics.density

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _orbState = MutableStateFlow(FloatingOrbUiState())
    private val _lyricDisplay = MutableStateFlow<FloatingLyricDisplay?>(null)
    private val _lyricsAnchor = MutableStateFlow(FloatingLyricsAnchor())
    private val _floatingPrefs = MutableStateFlow(FloatingLyricsPreferences())
    private val _themePrefs = MutableStateFlow(ThemePreferences())
    private val _livePositionMs = MutableStateFlow(0L)
    private val _trackWhisper = MutableStateFlow<FloatingLyricDisplay?>(null)

    private var overlayScope: CoroutineScope? = null
    private var lyricsLifecycle: OverlayLifecycleOwner? = null
    private var orbLifecycle: OverlayLifecycleOwner? = null
    private var lyricsView: ComposeView? = null
    private var orbHostView: OverlayOrbHostView? = null
    private var lyricsParams: WindowManager.LayoutParams? = null
    private var orbParams: WindowManager.LayoutParams? = null

    private var snapAnimator: ValueAnimator? = null
    private var collapseJob: Job? = null
    private var autoCollapseJob: Job? = null
    private var whisperJob: Job? = null

    // Anchored collapsed-orb coordinates in screen pixels (kept in sync across drags & expands).
    private var collapsedOrbX = 0
    private var collapsedOrbY = 0
    private var measuredLyricsHeightPx = 0
    private var lastObservedSliderBias: Float? = null
    private var dragStartRawX = 0f
    private var dragStartRawY = 0f
    private var dragStartWinX = 0
    private var dragStartWinY = 0

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun start(): Boolean {
        if (!canDrawOverlays()) return false
        if (_isActive.value) return true

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        overlayScope = scope

        val (screenW, screenH) = screenDimensions()
        val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
        val marginPx = dpToPx(FloatingOrbDimensions.EDGE_MARGIN_DP)
        collapsedOrbX = (screenW - collapsedPx - marginPx).coerceAtLeast(marginPx)
        collapsedOrbY = computeOrbYForBias(screenH, _floatingPrefs.value.verticalBias)

        _orbState.value = FloatingOrbUiState(
            track = playerController.currentTrack.value,
            isPlaying = playerController.isPlaying.value,
            progress = computeProgress(playerController.position.value, playerController.duration.value),
            accentColor = DEFAULT_ORB_ACCENT,
            isExpanded = false,
            dockedRight = true,
            lyricsVisible = _floatingPrefs.value.lyricsVisible
        )
        _lyricsAnchor.value = computeLyricsAnchor(screenW, screenH, isExpanded = false).first

        val attached = runCatching {
            attachLyricsOverlay(screenW, screenH)
            attachOrbOverlay()
            syncLyricsToOrb()
            true
        }.getOrElse { error ->
            AppLog.e("FloatingLyrics", "Failed to attach floating overlay", error)
            detachAllViews()
            scope.cancel()
            overlayScope = null
            false
        }

        if (!attached) return false

        _isActive.value = true
        startObservers(scope)
        return true
    }

    fun stop() {
        if (!_isActive.value && lyricsView == null && orbHostView == null) return
        _isActive.value = false
        snapAnimator?.cancel()
        snapAnimator = null
        collapseJob?.cancel()
        collapseJob = null
        autoCollapseJob?.cancel()
        autoCollapseJob = null
        whisperJob?.cancel()
        whisperJob = null
        overlayScope?.cancel()
        overlayScope = null
        detachAllViews()
        _lyricDisplay.value = null
        _trackWhisper.value = null
    }

    fun toggle(): Boolean {
        return if (_isActive.value) {
            stop()
            false
        } else {
            start()
        }
    }

    private fun attachLyricsOverlay(screenW: Int, screenH: Int) {
        val lifecycle = OverlayLifecycleOwner()
        val composeView = ComposeView(overlayContext).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            lifecycle.attachTo(this)
            setContent {
                val theme by _themePrefs.collectAsStateWithLifecycle()
                val prefs by _floatingPrefs.collectAsStateWithLifecycle()
                val orb by _orbState.collectAsStateWithLifecycle()
                val display by _lyricDisplay.collectAsStateWithLifecycle()
                val whisper by _trackWhisper.collectAsStateWithLifecycle()
                val anchor by _lyricsAnchor.collectAsStateWithLifecycle()

                val effectiveDisplay = display ?: whisper
                val showLyrics = prefs.lyricsVisible && (!prefs.hideWhenPaused || orb.isPlaying || whisper != null)

                LogaRhythmTheme(
                    themeMode = theme.themeMode,
                    themeStyle = theme.themeStyle,
                    themePresetId = theme.themePresetId,
                    customAccentColor = Color(theme.customAccentColor),
                    customBase = theme.customBase,
                    cornerRoundness = theme.cornerRoundness,
                    appFont = theme.appFont,
                    customFontPath = theme.customFontPath
                ) {
                    FloatingCenterLyricsContent(
                        display = effectiveDisplay,
                        visible = showLyrics,
                        fontScale = prefs.fontScale,
                        accentColor = orb.accentColor,
                        anchor = anchor,
                        onMeasuredHeightPx = { heightPx ->
                            if (kotlin.math.abs(measuredLyricsHeightPx - heightPx) > 4) {
                                measuredLyricsHeightPx = heightPx
                                syncLyricsToOrb()
                            }
                        }
                    )
                }
            }
        }

        val (initialAnchor, initialY) = computeLyricsAnchor(screenW, screenH, isExpanded = false)
        _lyricsAnchor.value = initialAnchor

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = initialY
        }

        lyricsLifecycle = lifecycle
        lyricsParams = params
        windowManager.addView(composeView, params)
        lyricsView = composeView
        lifecycle.moveToResumed()
    }

    private fun attachOrbOverlay() {
        val lifecycle = OverlayLifecycleOwner()
        val composeView = ComposeView(overlayContext).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val theme by _themePrefs.collectAsStateWithLifecycle()
                val state by _orbState.collectAsStateWithLifecycle()

                LogaRhythmTheme(
                    themeMode = theme.themeMode,
                    themeStyle = theme.themeStyle,
                    themePresetId = theme.themePresetId,
                    customAccentColor = Color(theme.customAccentColor),
                    customBase = theme.customBase,
                    cornerRoundness = theme.cornerRoundness,
                    appFont = theme.appFont,
                    customFontPath = theme.customFontPath
                ) {
                    FloatingOrbContent(
                        state = state,
                        onToggleExpand = ::toggleOrbExpanded,
                        onTogglePlayPause = {
                            bumpInteraction()
                            if (playerController.isPlaying.value) {
                                playerController.pause()
                            } else {
                                playerController.resume()
                            }
                        },
                        onNext = {
                            bumpInteraction()
                            playerController.next()
                        },
                        onPrevious = {
                            bumpInteraction()
                            playerController.previous()
                        },
                        onToggleLyrics = {
                            bumpInteraction()
                            val nextVisible = !_orbState.value.lyricsVisible
                            _orbState.update { it.copy(lyricsVisible = nextVisible) }
                            overlayScope?.launch(Dispatchers.IO) {
                                preferencesManager.setFloatingLyricsVisible(nextVisible)
                            }
                        },
                        onOpenApp = {
                            collapseOrb(immediate = true)
                            openLogaRhythm()
                        },
                        onClose = { stop() }
                    )
                }
            }
        }

        val host = OverlayOrbHostView(
            context = overlayContext,
            isExpandedProvider = { _orbState.value.isExpanded },
            onDragStart = { rawX, rawY ->
                snapAnimator?.cancel()
                dragStartRawX = rawX
                dragStartRawY = rawY
                dragStartWinX = collapsedOrbX
                dragStartWinY = collapsedOrbY
            },
            onDragMove = { rawX, rawY ->
                val (screenW, screenH) = screenDimensions()
                val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
                val maxX = (screenW - collapsedPx).coerceAtLeast(0)
                val minY = dpToPx(36f)
                val maxY = (screenH - collapsedPx - dpToPx(48f)).coerceAtLeast(minY)
                collapsedOrbX = (dragStartWinX + (rawX - dragStartRawX)).roundToInt().coerceIn(0, maxX)
                collapsedOrbY = (dragStartWinY + (rawY - dragStartRawY)).roundToInt().coerceIn(minY, maxY)
                updateOrbWindowPosition(collapsedOrbX, collapsedOrbY)
            },
            onDragEnd = { snapOrbToNearestEdge() },
            onOutsideTouch = { collapseOrb(immediate = false) }
        ).apply {
            // Attach lifecycle/saved-state/viewmodel owners to the WindowManager root view so
            // WindowRecomposer finds them when traversing up from ComposeView.
            lifecycle.attachTo(this)
            lifecycle.attachTo(composeView)
            addView(composeView)
        }

        val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
        val params = WindowManager.LayoutParams(
            collapsedPx,
            collapsedPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = collapsedOrbX
            y = collapsedOrbY
        }

        orbLifecycle = lifecycle
        orbParams = params
        windowManager.addView(host, params)
        orbHostView = host
        lifecycle.moveToResumed()
    }

    private fun startObservers(scope: CoroutineScope) {
        // Observe theme preferences for matching app font & colors.
        scope.launch {
            preferencesManager.themePreferences.collect { prefs ->
                _themePrefs.value = prefs
            }
        }

        // Observe floating lyrics settings; only reposition orb+lyrics if user adjusts vertical bias slider.
        scope.launch {
            preferencesManager.floatingLyricsPreferences.collect { prefs ->
                _floatingPrefs.value = prefs
                _orbState.update { it.copy(lyricsVisible = prefs.lyricsVisible) }
                val prevBias = lastObservedSliderBias
                lastObservedSliderBias = prefs.verticalBias
                if (prevBias != null && kotlin.math.abs(prevBias - prefs.verticalBias) > 0.002f) {
                    applyVerticalBiasToOrb(prefs.verticalBias)
                }
            }
        }

        // Track changes -> auto-load lyrics, extract vibrant orb accent, and flash brief whisper if needed.
        scope.launch {
            var trackLoadJob: Job? = null
            var trackColorJob: Job? = null
            playerController.currentTrack.collect { track ->
                trackLoadJob?.cancel()
                trackColorJob?.cancel()
                _orbState.update { it.copy(track = track) }
                if (track != null) {
                    val expectedId = track.id
                    trackLoadJob = launch(Dispatchers.IO) {
                        runCatching { lyricsRepository.loadLyrics(track) }
                    }
                    trackColorJob = launch {
                        val rawColor = ArtworkColorExtractor.extractDominantColor(
                            context = context,
                            artworkUri = track.artworkUri,
                            fallbackColor = DEFAULT_ORB_ACCENT
                        )
                        if (playerController.currentTrack.value?.id == expectedId) {
                            _orbState.update { it.copy(accentColor = ensureLuminousAccent(rawColor)) }
                        }
                    }
                    triggerTrackWhisper(track)
                } else {
                    _lyricDisplay.value = null
                    _trackWhisper.value = null
                }
            }
        }

        // Playback state & progress ring sync.
        scope.launch {
            combine(
                playerController.isPlaying,
                _livePositionMs,
                playerController.duration
            ) { playing, pos, dur ->
                Triple(playing, pos, dur)
            }.collect { (playing, pos, dur) ->
                _orbState.update {
                    it.copy(
                        isPlaying = playing,
                        progress = computeProgress(pos, dur)
                    )
                }
            }
        }

        // High-precision position ticker (~120ms) while overlay is active & playing; suspends when paused.
        scope.launch {
            while (isActive) {
                if (!playerController.isPlaying.value) {
                    _livePositionMs.value = readLivePositionMs()
                    playerController.isPlaying.first { it }
                }
                _livePositionMs.value = readLivePositionMs()
                delay(120L)
            }
        }

        // Observe current track's lyrics and timing offset reactively.
        val currentLyricsFlow = playerController.currentTrack.flatMapLatest { track ->
            if (track == null) flowOf(null) else lyricsRepository.getLyrics(track)
        }
        val currentOffsetFlow = playerController.currentTrack.flatMapLatest { track ->
            if (track == null) flowOf(0L) else lyricsRepository.getOffset(track.id)
        }

        scope.launch {
            combine(
                playerController.currentTrack,
                currentLyricsFlow,
                currentOffsetFlow,
                _livePositionMs,
                playerController.isPlaying
            ) { track, lyrics, offsetMs, posMs, playing ->
                computeLyricDisplay(track, lyrics, offsetMs, posMs, playing)
            }.distinctUntilChanged().collect { display ->
                _lyricDisplay.value = display
                if (display != null && !display.isInstrumental) {
                    // Real lyric line is active; dismiss any temporary track-name whisper immediately.
                    _trackWhisper.value = null
                }
            }
        }
    }

    private fun triggerTrackWhisper(track: Track) {
        whisperJob?.cancel()
        val title = track.title.cleanMetaOrNull() ?: return
        val artist = track.artist.cleanMetaOrNull()
        val label = if (!artist.isNullOrBlank()) "$title · $artist" else title
        whisperJob = overlayScope?.launch {
            _trackWhisper.value = FloatingLyricDisplay(
                key = "whisper:${track.id}:${System.currentTimeMillis()}",
                text = label,
                isTrackWhisper = true
            )
            delay(2_800L)
            _trackWhisper.value = null
        }
    }

    private fun computeLyricDisplay(
        track: Track?,
        lyrics: Lyrics?,
        offsetMs: Long,
        positionMs: Long,
        isPlaying: Boolean
    ): FloatingLyricDisplay? {
        if (track == null || lyrics == null || !lyrics.isSynced || lyrics.lines.isEmpty()) {
            return null
        }
        val effectivePos = positionMs + offsetMs
        val activeIndex = findActiveLineIndex(lyrics.lines, effectivePos)

        val instrumentalGap = if (isPlaying) {
            LyricsInstrumentalDetector.findActiveGap(
                lines = lyrics.lines,
                activeIndex = activeIndex,
                effectivePosMs = effectivePos,
                trackDurationMs = track.durationMs
            )
        } else {
            null
        }
        if (instrumentalGap != null) {
            return FloatingLyricDisplay(
                key = "instrumental:${track.id}:${instrumentalGap.slotIndex}",
                text = "",
                isInstrumental = true
            )
        }

        if (activeIndex < 0) return null
        val activeLine = lyrics.lines[activeIndex]
        val cleaned = activeLine.text.trim()
        if (cleaned.isEmpty()) return null

        return FloatingLyricDisplay(
            key = "line:${track.id}:$activeIndex:${activeLine.timestampMs}",
            text = cleaned,
            isInstrumental = false
        )
    }

    private fun findActiveLineIndex(lines: List<LyricLine>, currentPosMs: Long): Int {
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timestampMs <= currentPosMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    private fun readLivePositionMs(): Long {
        val servicePos = runCatching { PlaybackService.livePlayer?.currentPosition }.getOrNull()
        return (servicePos ?: playerController.position.value).coerceAtLeast(0L)
    }

    private fun toggleOrbExpanded() {
        if (_orbState.value.isExpanded) {
            collapseOrb(immediate = false)
        } else {
            expandOrb()
        }
    }

    private fun expandOrb() {
        collapseJob?.cancel()
        snapAnimator?.cancel()
        val host = orbHostView ?: return
        val params = orbParams ?: return
        val (screenW, screenH) = screenDimensions()

        val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
        val expandedW = dpToPx(FloatingOrbDimensions.EXPANDED_WIDTH_DP)
        val expandedH = dpToPx(FloatingOrbDimensions.EXPANDED_HEIGHT_DP)
        val dockedRight = (collapsedOrbX + collapsedPx / 2) >= screenW / 2

        // Anchor the expanded window so the 42dp orb stays at the exact same screen pixel.
        val orbCenterScreenY = collapsedOrbY + collapsedPx / 2f
        val idealWinY = (orbCenterScreenY - expandedH / 2f).roundToInt()
        val maxWinY = (screenH - expandedH - dpToPx(12f)).coerceAtLeast(dpToPx(24f))
        val clampedWinY = idealWinY.coerceIn(dpToPx(24f), maxWinY)
        val minCenterY = dpToPx(44f).toFloat()
        val maxCenterY = (expandedH - dpToPx(44f)).toFloat()
        val orbCenterYInExpandedPx = (orbCenterScreenY - clampedWinY)
            .coerceIn(minCenterY, maxCenterY)

        val expandedX = if (dockedRight) {
            (collapsedOrbX - (expandedW - collapsedPx)).coerceAtLeast(0)
        } else {
            collapsedOrbX.coerceAtMost((screenW - expandedW).coerceAtLeast(0))
        }

        params.width = expandedW
        params.height = expandedH
        params.x = expandedX
        params.y = clampedWinY
        safeUpdateViewLayout(host, params)

        _orbState.update {
            it.copy(
                isExpanded = true,
                dockedRight = dockedRight,
                orbCenterYInExpandedDp = orbCenterYInExpandedPx / density,
                interactionNonce = it.interactionNonce + 1
            )
        }
        syncLyricsToOrb()
        scheduleAutoCollapse()
    }

    private fun collapseOrb(immediate: Boolean) {
        autoCollapseJob?.cancel()
        if (!_orbState.value.isExpanded) return
        _orbState.update { it.copy(isExpanded = false) }
        collapseJob?.cancel()

        val shrinkWindow = {
            val host = orbHostView
            val params = orbParams
            if (host != null && params != null && !_orbState.value.isExpanded) {
                val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
                params.width = collapsedPx
                params.height = collapsedPx
                params.x = collapsedOrbX
                params.y = collapsedOrbY
                safeUpdateViewLayout(host, params)
                syncLyricsToOrb()
            }
        }

        if (immediate) {
            shrinkWindow()
        } else {
            collapseJob = overlayScope?.launch {
                delay(240L)
                shrinkWindow()
            }
        }
    }

    private fun bumpInteraction() {
        _orbState.update { it.copy(interactionNonce = it.interactionNonce + 1) }
        scheduleAutoCollapse()
    }

    private fun scheduleAutoCollapse() {
        autoCollapseJob?.cancel()
        autoCollapseJob = overlayScope?.launch {
            delay(5_000L)
            collapseOrb(immediate = false)
        }
    }

    private fun snapOrbToNearestEdge() {
        val (screenW, _) = screenDimensions()
        val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
        val marginPx = dpToPx(FloatingOrbDimensions.EDGE_MARGIN_DP)
        val center = collapsedOrbX + collapsedPx / 2
        val snapRight = center >= screenW / 2
        val targetX = if (snapRight) {
            (screenW - collapsedPx - marginPx).coerceAtLeast(marginPx)
        } else {
            marginPx
        }
        _orbState.update { it.copy(dockedRight = snapRight) }

        val startX = collapsedOrbX
        if (startX == targetX) {
            syncLyricsToOrb()
            return
        }
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 260L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { anim ->
                collapsedOrbX = anim.animatedValue as Int
                if (!_orbState.value.isExpanded) {
                    updateOrbWindowPosition(collapsedOrbX, collapsedOrbY)
                }
            }
            start()
        }
    }

    private fun updateOrbWindowPosition(x: Int, y: Int) {
        val host = orbHostView ?: return
        val params = orbParams ?: return
        params.x = x
        params.y = y
        safeUpdateViewLayout(host, params)
        syncLyricsToOrb()
    }

    private fun applyVerticalBiasToOrb(bias: Float) {
        val (_, screenH) = screenDimensions()
        collapsedOrbY = computeOrbYForBias(screenH, bias)
        if (!_orbState.value.isExpanded) {
            updateOrbWindowPosition(collapsedOrbX, collapsedOrbY)
        } else {
            syncLyricsToOrb()
        }
    }

    private fun computeOrbYForBias(screenH: Int, bias: Float): Int {
        val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
        val minY = dpToPx(40f)
        val maxY = (screenH - collapsedPx - dpToPx(56f)).coerceAtLeast(minY)
        val usable = (maxY - minY).coerceAtLeast(0)
        return (minY + usable * bias.coerceIn(0.15f, 0.85f)).roundToInt().coerceIn(minY, maxY)
    }

    internal fun syncLyricsToOrb() {
        val (screenW, screenH) = screenDimensions()
        val (anchor, targetY) = computeLyricsAnchor(
            screenW = screenW,
            screenH = screenH,
            isExpanded = _orbState.value.isExpanded
        )
        _lyricsAnchor.value = anchor
        val view = lyricsView ?: return
        val params = lyricsParams ?: return
        if (params.y != targetY) {
            params.y = targetY
            safeUpdateViewLayout(view, params)
        }
    }

    internal fun currentLyricsAnchorForTest(): FloatingLyricsAnchor = _lyricsAnchor.value
    internal fun currentLyricsYForTest(): Int = lyricsParams?.y ?: 0
    internal fun simulateOrbPositionForTest(x: Int, y: Int, isExpanded: Boolean = false) {
        collapsedOrbX = x
        collapsedOrbY = y
        _orbState.update { it.copy(isExpanded = isExpanded) }
        updateOrbWindowPosition(x, y)
    }

    private fun computeLyricsAnchor(
        screenW: Int,
        screenH: Int,
        isExpanded: Boolean
    ): Pair<FloatingLyricsAnchor, Int> {
        val collapsedPx = dpToPx(FloatingOrbDimensions.COLLAPSED_WINDOW_DP)
        val lyricH = if (measuredLyricsHeightPx > 0) measuredLyricsHeightPx else dpToPx(64f)
        val orbCenterX = collapsedOrbX + collapsedPx / 2f
        val orbCenterY = collapsedOrbY + collapsedPx / 2f
        val minY = dpToPx(24f)
        val maxY = (screenH - lyricH - dpToPx(24f)).coerceAtLeast(minY)

        if (isExpanded) {
            val expandedH = dpToPx(FloatingOrbDimensions.EXPANDED_HEIGHT_DP)
            val expandedTop = orbParams?.y ?: (orbCenterY - expandedH / 2f).roundToInt()
            val aboveY = expandedTop - lyricH - dpToPx(6f)
            val targetY = if (aboveY >= minY) aboveY else expandedTop + expandedH + dpToPx(6f)
            return FloatingLyricsAnchor(
                placement = FloatingLyricsPlacement.ABOVE_OR_BELOW_ORB,
                startPaddingDp = 20f,
                endPaddingDp = 20f
            ) to targetY.coerceIn(minY, maxY)
        }

        val outerMarginDp = 16f
        val orbGapDp = 10f
        val orbOnRight = orbCenterX >= screenW / 2f
        val screenWidthDp = screenW / density
        val rightClearanceDp = ((screenW - collapsedOrbX) / density) + orbGapDp
        val leftClearanceDp = ((collapsedOrbX + collapsedPx) / density) + orbGapDp
        val availableWidthDp = if (orbOnRight) {
            screenWidthDp - rightClearanceDp - outerMarginDp
        } else {
            screenWidthDp - leftClearanceDp - outerMarginDp
        }

        return if (availableWidthDp >= 175f) {
            val anchor = FloatingLyricsAnchor(
                placement = if (orbOnRight) {
                    FloatingLyricsPlacement.LEFT_OF_ORB
                } else {
                    FloatingLyricsPlacement.RIGHT_OF_ORB
                },
                startPaddingDp = if (orbOnRight) outerMarginDp else leftClearanceDp,
                endPaddingDp = if (orbOnRight) rightClearanceDp else outerMarginDp
            )
            val alignedY = (orbCenterY - lyricH / 2f).roundToInt().coerceIn(minY, maxY)
            anchor to alignedY
        } else {
            val aboveY = collapsedOrbY - lyricH - dpToPx(8f)
            val targetY = if (aboveY >= minY) aboveY else collapsedOrbY + collapsedPx + dpToPx(8f)
            FloatingLyricsAnchor(
                placement = FloatingLyricsPlacement.ABOVE_OR_BELOW_ORB,
                startPaddingDp = 20f,
                endPaddingDp = 20f
            ) to targetY.coerceIn(minY, maxY)
        }
    }

    private fun openLogaRhythm() {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun detachAllViews() {
        orbHostView?.let { host ->
            runCatching { windowManager.removeViewImmediate(host) }
                .onFailure { runCatching { windowManager.removeView(host) } }
        }
        lyricsView?.let { view ->
            runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { runCatching { windowManager.removeView(view) } }
        }
        orbLifecycle?.destroy()
        lyricsLifecycle?.destroy()
        orbLifecycle = null
        lyricsLifecycle = null
        orbHostView = null
        lyricsView = null
        orbParams = null
        lyricsParams = null
    }

    private fun safeUpdateViewLayout(view: View, params: WindowManager.LayoutParams) {
        if (!view.isAttachedToWindow) return
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun screenDimensions(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun dpToPx(dp: Float): Int = (dp * density).roundToInt()

    private fun computeProgress(posMs: Long, durMs: Long): Float =
        if (durMs > 0L) (posMs.toFloat() / durMs.toFloat()).coerceIn(0f, 1f) else 0f

    private fun ensureLuminousAccent(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        // Lift dark or muddy artwork colors so the floating orb progress arc & play button pop crisply.
        hsl[1] = hsl[1].coerceIn(0.45f, 0.92f)
        hsl[2] = hsl[2].coerceIn(0.58f, 0.78f)
        return Color(ColorUtils.HSLToColor(hsl))
    }

    private companion object {
        val DEFAULT_ORB_ACCENT = Color(0xFFF4B266)
    }
}
