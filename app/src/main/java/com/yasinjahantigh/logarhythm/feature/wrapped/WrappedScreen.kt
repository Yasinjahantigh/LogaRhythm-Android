package com.yasinjahantigh.logarhythm.feature.wrapped

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedStoryteller
import com.yasinjahantigh.logarhythm.domain.wrapped.WrappedTrackStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun WrappedScreen(
    onClose: () -> Unit,
    viewModel: WrappedViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val baseContext = LocalContext.current
    val activity = remember(baseContext) { baseContext.findActivity() }
    val reducedMotion = remember(baseContext) { isReducedMotion(baseContext) }

    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val effectiveLocale = remember(state.language, baseContext) {
        when (state.language) {
            "fa" -> Locale("fa", "IR")
            "en" -> Locale.US
            else -> baseContext.resources.configuration.locales[0] ?: Locale.getDefault()
        }
    }
    val isPersian = effectiveLocale.language.startsWith("fa", ignoreCase = true)
    val layoutDir = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr

    val localizedContext = remember(baseContext, effectiveLocale) {
        val cfg = Configuration(baseContext.resources.configuration)
        cfg.setLocale(effectiveLocale)
        cfg.setLayoutDirection(effectiveLocale)
        baseContext.createConfigurationContext(cfg)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Nowruz.Obsidian)
    ) {
        when {
            state.showSetup -> {
                WrappedSetupGate(
                    initialCalendar = state.calendar,
                    initialLanguage = state.language,
                    onClose = onClose,
                    onConfirm = { cal, lang -> viewModel.completeSetup(cal, lang) }
                )
            }
            state.isLoading || state.report == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Nowruz.Gold, strokeWidth = 2.dp)
                }
            }
            else -> {
                CompositionLocalProvider(
                    LocalContext provides localizedContext,
                    LocalConfiguration provides localizedContext.resources.configuration,
                    LocalLayoutDirection provides layoutDir
                ) {
                    val report = state.report!!
                    if (!report.hasEnoughData) {
                        WrappedNotEnoughDataView(
                            year = report.year,
                            isPersian = isPersian,
                            reducedMotion = reducedMotion,
                            onClose = onClose,
                            onOpenSetup = viewModel::openSetup
                        )
                    } else {
                        WrappedStoryPlayer(
                            state = state,
                            isPersian = isPersian,
                            reducedMotion = reducedMotion,
                            onSelectYear = viewModel::selectYear,
                            onToggleMute = viewModel::toggleMute,
                            onPlayContextTrack = viewModel::playContextTrack,
                            onPlayAlbumTrack = viewModel::playAlbumContextTrack,
                            onOpenSetup = viewModel::openSetup,
                            onClose = onClose
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WrappedSetupGate(
    initialCalendar: WrappedCalendar,
    initialLanguage: String,
    onClose: () -> Unit,
    onConfirm: (WrappedCalendar, String) -> Unit
) {
    var selectedCal by remember(initialCalendar) { mutableStateOf(initialCalendar) }
    var selectedLang by remember(initialLanguage) { mutableStateOf(initialLanguage) }
    var step by remember { mutableStateOf(0) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Nowruz.Obsidian)
    ) {
        PersepolisLotusLayer(color = Nowruz.Gold.copy(alpha = 0.25f), reducedMotion = false, radiusFraction = 0.42f, verticalBias = 0.28f)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, contentDescription = null, tint = Nowruz.Travertine)
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = stringResource(R.string.wrapped_setup_title),
                fontFamily = WrappedFaFontFamily,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
                color = Nowruz.Travertine,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(28.dp))
            AnimatedContent(targetState = step, label = "setup_step") { s ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (s == 0) {
                        Text(
                            text = stringResource(R.string.wrapped_setup_calendar),
                            fontSize = 13.sp,
                            color = Nowruz.Gold,
                            fontWeight = FontWeight.Medium
                        )
                        SetupChoiceCard(
                            title = stringResource(R.string.wrapped_setup_jalali),
                            subtitle = stringResource(R.string.wrapped_setup_jalali_desc),
                            selected = selectedCal == WrappedCalendar.JALALI,
                            onClick = { selectedCal = WrappedCalendar.JALALI }
                        )
                        SetupChoiceCard(
                            title = stringResource(R.string.wrapped_setup_gregorian),
                            subtitle = stringResource(R.string.wrapped_setup_gregorian_desc),
                            selected = selectedCal == WrappedCalendar.GREGORIAN,
                            onClick = { selectedCal = WrappedCalendar.GREGORIAN }
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.wrapped_setup_language),
                            fontSize = 13.sp,
                            color = Nowruz.Gold,
                            fontWeight = FontWeight.Medium
                        )
                        SetupChoiceCard(
                            title = stringResource(R.string.wrapped_setup_lang_app),
                            subtitle = null,
                            selected = selectedLang == "app",
                            onClick = { selectedLang = "app" }
                        )
                        SetupChoiceCard(
                            title = stringResource(R.string.wrapped_setup_lang_fa),
                            subtitle = "RTL",
                            selected = selectedLang == "fa",
                            onClick = { selectedLang = "fa" }
                        )
                        SetupChoiceCard(
                            title = stringResource(R.string.wrapped_setup_lang_en),
                            subtitle = "LTR",
                            selected = selectedLang == "en",
                            onClick = { selectedLang = "en" }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    if (step == 0) step = 1 else onConfirm(selectedCal, selectedLang)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Nowruz.Gold, contentColor = Nowruz.Ink),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (step == 0) "→" else stringResource(R.string.wrapped_setup_start),
                    fontFamily = WrappedFaFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SetupChoiceCard(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Nowruz.Gold.copy(alpha = 0.14f) else Nowruz.Travertine.copy(alpha = 0.04f),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Nowruz.Gold else Nowruz.Travertine.copy(alpha = 0.14f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            Text(
                title,
                fontFamily = WrappedFaFontFamily,
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (selected) Nowruz.Gold else Nowruz.Travertine
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    subtitle,
                    fontFamily = WrappedFaFontFamily,
                    fontSize = 12.sp,
                    color = Nowruz.Travertine.copy(alpha = 0.62f)
                )
            }
        }
    }
}

@Composable
private fun WrappedNotEnoughDataView(
    year: Int,
    isPersian: Boolean,
    reducedMotion: Boolean,
    onClose: () -> Unit,
    onOpenSetup: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Nowruz.Obsidian)
    ) {
        PersepolisLotusLayer(color = Nowruz.Gold.copy(alpha = 0.30f), reducedMotion = reducedMotion, radiusFraction = 0.36f, verticalBias = 0.50f)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onOpenSetup) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = Nowruz.Travertine)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = Nowruz.Travertine)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = stringResource(R.string.wrapped_not_enough_title),
                fontFamily = Nowruz.display(isPersian),
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
                color = Nowruz.Gold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.wrapped_not_enough_desc, formatWrappedNumber(year, isPersian)),
                fontFamily = Nowruz.body(isPersian),
                fontSize = 14.sp,
                color = Nowruz.Travertine.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun WrappedStoryPlayer(
    state: WrappedUiState,
    isPersian: Boolean,
    reducedMotion: Boolean,
    onSelectYear: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onPlayContextTrack: (trackKey: String?, title: String?, contextLabel: String?) -> Unit,
    onPlayAlbumTrack: (albumName: String?, fallbackTrackKey: String?, fallbackTitle: String?, contextLabel: String?) -> Unit,
    onOpenSetup: () -> Unit,
    onClose: () -> Unit
) {
    val report = state.report!!
    val community = state.community
    val narrative = remember(report, community, isPersian) {
        WrappedStoryteller.compose(report, community, isPersian)
    }
    val chapters = remember(report) {
        buildList {
            add(WrappedChapter.OPENING)
            if (report.firstTrackOfYear != null) add(WrappedChapter.FIRST_TRACK)
            add(WrappedChapter.TOTAL_MINUTES)
            add(WrappedChapter.SEASONS)
            add(WrappedChapter.CLOCK)
            if (report.topArtists.isNotEmpty()) add(WrappedChapter.TOP_ARTIST_GUESS)
            if (report.topArtists.isNotEmpty()) add(WrappedChapter.TOP_ARTISTS)
            if (report.topTracks.isNotEmpty()) add(WrappedChapter.TOP_SONG_VINYL)
            if (report.topTracks.isNotEmpty()) add(WrappedChapter.TOP_SONGS)
            if (report.topAlbum != null) add(WrappedChapter.TOP_ALBUM)
            add(WrappedChapter.HABITS)
            if (report.musicalActs.size >= 2) add(WrappedChapter.MUSICAL_ACTS)
            add(WrappedChapter.PERSONALITY)
            add(WrappedChapter.SUMMARY_POSTER)
        }
    }

    val pagerState = rememberPagerState(initialPage = 0) { chapters.size }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    var isPaused by remember { mutableStateOf(false) }
    var showYearMenu by remember { mutableStateOf(false) }
    var guessRevealed by remember(report.year) { mutableStateOf(false) }
    var guessedRight by remember(report.year) { mutableStateOf<Boolean?>(null) }
    val progressAnim = remember { Animatable(0f) }
    val posterLayer = rememberGraphicsLayer()

    LaunchedEffect(pagerState.currentPage) {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    val pageIdx = pagerState.currentPage.coerceIn(chapters.indices)
    val currentChapter = chapters[pageIdx]
    val isLastPage = pageIdx >= chapters.lastIndex
    val isWaitingOnGuess = currentChapter == WrappedChapter.TOP_ARTIST_GUESS && !guessRevealed && report.topArtists.size >= 3

    // Contextual soundtrack switching per chapter
    val themeDefaultLabel = stringResource(R.string.wrapped_soundtrack_default)
    val firstLabel = stringResource(R.string.wrapped_first_track_kicker)
    val albumLabel = stringResource(R.string.wrapped_album_kicker)
    val previewLabel = stringResource(R.string.wrapped_soundtrack_preview)

    LaunchedEffect(currentChapter, report) {
        val tops = report.topTracks
        val top1 = tops.getOrNull(0)
        val top2 = tops.getOrNull(1) ?: top1
        val top3 = tops.getOrNull(2) ?: top2
        val top4 = tops.getOrNull(3) ?: top3
        val top5 = tops.getOrNull(4) ?: top4
        val first = report.firstTrackOfYear ?: top1
        val topArtistName = report.topArtists.firstOrNull()?.artist?.lowercase().orEmpty()
        val spoilerSafeTrack = tops.firstOrNull { it.artist.lowercase() != topArtistName } ?: top3
        val topArtistTrack = tops.firstOrNull { it.artist.lowercase() == topArtistName } ?: top1
        when (currentChapter) {
            WrappedChapter.OPENING -> if (top1 != null) onPlayContextTrack(top1.trackKey, top1.title, themeDefaultLabel)
            WrappedChapter.FIRST_TRACK -> if (first != null) onPlayContextTrack(first.trackKey, first.title, firstLabel)
            WrappedChapter.TOTAL_MINUTES -> if (top2 != null) onPlayContextTrack(top2.trackKey, top2.title, top2.artist)
            WrappedChapter.SEASONS -> {
                val peakSeason = report.seasonTopTracks.getOrNull((report.peakMonth - 1) / 3) ?: top1
                if (peakSeason != null) onPlayContextTrack(peakSeason.trackKey, peakSeason.title, narrative.seasonStoryLine.take(26))
            }
            WrappedChapter.CLOCK -> if (top3 != null) onPlayContextTrack(top3.trackKey, top3.title, top3.artist)
            WrappedChapter.TOP_ARTIST_GUESS -> if (spoilerSafeTrack != null) onPlayContextTrack(spoilerSafeTrack.trackKey, spoilerSafeTrack.title, "···")
            WrappedChapter.TOP_ARTISTS -> if (topArtistTrack != null) onPlayContextTrack(topArtistTrack.trackKey, topArtistTrack.title, topArtistTrack.artist)
            WrappedChapter.TOP_SONG_VINYL -> if (top1 != null) onPlayContextTrack(top1.trackKey, top1.title, top1.artist)
            WrappedChapter.TOP_SONGS -> Unit // Leave user's previewed track active
            WrappedChapter.TOP_ALBUM -> {
                val topAlbName = report.topAlbum?.album
                val albTrack = tops.firstOrNull { !topAlbName.isNullOrBlank() && it.album.equals(topAlbName, ignoreCase = true) }
                onPlayAlbumTrack(topAlbName, albTrack?.trackKey ?: top1?.trackKey, albTrack?.title ?: top1?.title, albumLabel)
            }
            WrappedChapter.HABITS -> if (top4 != null) onPlayContextTrack(top4.trackKey, top4.title, top4.artist)
            WrappedChapter.MUSICAL_ACTS -> {
                val lastAct = report.musicalActs.lastOrNull()
                val actTrack = if (lastAct != null && lastAct.dominantTrack.isNotBlank()) {
                    tops.firstOrNull { it.title.equals(lastAct.dominantTrack, ignoreCase = true) } ?: top5
                } else top5
                if (actTrack != null) onPlayContextTrack(actTrack.trackKey, actTrack.title, actTrack.artist)
            }
            WrappedChapter.PERSONALITY -> if (top3 != null) onPlayContextTrack(top3.trackKey, top3.title, top3.artist)
            WrappedChapter.SUMMARY_POSTER -> if (top1 != null) onPlayContextTrack(top1.trackKey, top1.title, themeDefaultLabel)
        }
    }

    val chapterDurationMs = when (currentChapter) {
        WrappedChapter.OPENING, WrappedChapter.TOTAL_MINUTES, WrappedChapter.TOP_SONG_VINYL -> 8500
        WrappedChapter.SUMMARY_POSTER -> 60_000
        else -> 7500
    }

    LaunchedEffect(pageIdx, isPaused, isLastPage, isWaitingOnGuess) {
        if (isLastPage) {
            progressAnim.snapTo(1f)
            return@LaunchedEffect
        }
        if (isPaused || isWaitingOnGuess) {
            progressAnim.stop()
            return@LaunchedEffect
        }
        val remaining = (1f - progressAnim.value).coerceIn(0f, 1f)
        if (remaining <= 0.01f) progressAnim.snapTo(0f)
        val dur = ((1f - progressAnim.value) * chapterDurationMs).toInt().coerceAtLeast(250)
        progressAnim.animateTo(1f, tween(dur, easing = LinearEasing))
        if (pagerState.currentPage < chapters.lastIndex) {
            progressAnim.snapTo(0f)
            pagerState.animateScrollToPage(pagerState.currentPage + 1)
        }
    }
    LaunchedEffect(pageIdx) {
        progressAnim.snapTo(0f)
    }

    val offset = pagerState.currentPageOffsetFraction
    val targetIdx = (if (offset >= 0f) pageIdx + 1 else pageIdx - 1).coerceIn(chapters.indices)
    val frac = abs(offset).coerceIn(0f, 1f)
    val curSpec = Nowruz.specFor(chapters[pageIdx], report.archetype)
    val nextSpec = Nowruz.specFor(chapters[targetIdx], report.archetype)
    val chromeBg = lerp(curSpec.bg, nextSpec.bg, frac)
    val chromeFg = lerp(curSpec.fg, nextSpec.fg, frac)
    val chromeLine = lerp(curSpec.line, nextSpec.line, frac)
    val chromePill = lerp(curSpec.pill, nextSpec.pill, frac)
    val chromeAccent = lerp(curSpec.accent, nextSpec.accent, frac)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(chromeBg)
    ) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isPersian, chapters.size) {
                    detectTapGestures(
                        onPress = {
                            isPaused = true
                            tryAwaitRelease()
                            isPaused = false
                        },
                        onTap = { offsetPx ->
                            val isLeftEdge = offsetPx.x < size.width / 4f
                            val isRightEdge = offsetPx.x > size.width * 3f / 4f
                            val goNext = if (isPersian) isLeftEdge else isRightEdge
                            val goPrev = if (isPersian) isRightEdge else isLeftEdge
                            scope.launch {
                                if (goNext && pagerState.currentPage < chapters.lastIndex) {
                                    progressAnim.snapTo(0f)
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                } else if (goPrev && pagerState.currentPage > 0) {
                                    progressAnim.snapTo(0f)
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            }
                        }
                    )
                }
        ) { page ->
            val ch = chapters[page]
            val active = page == pagerState.currentPage
            val idxText = formatChapterIndex(page + 1, chapters.size, isPersian)
            when (ch) {
                WrappedChapter.OPENING -> WrappedOpeningChapter(report, narrative, isPersian, reducedMotion, active)
                WrappedChapter.FIRST_TRACK -> WrappedFirstTrackChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.TOTAL_MINUTES -> WrappedTotalMinutesChapter(report, narrative, community, idxText, isPersian, reducedMotion, active)
                WrappedChapter.SEASONS -> WrappedSeasonsChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.CLOCK -> WrappedClockChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.TOP_ARTISTS -> WrappedTopArtistsChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.TOP_ARTIST_GUESS -> WrappedTopArtistGuessChapter(
                    report = report,
                    narrative = narrative,
                    pageIndexText = idxText,
                    isPersian = isPersian,
                    reducedMotion = reducedMotion,
                    active = active,
                    revealed = guessRevealed,
                    guessedRight = guessedRight,
                    onReveal = { right ->
                        guessedRight = right
                        guessRevealed = true
                    }
                )
                WrappedChapter.TOP_SONG_VINYL -> WrappedTopSongVinylChapter(report, narrative, idxText, isPersian, reducedMotion, state.isMuted, active)
                WrappedChapter.TOP_SONGS -> WrappedTopSongsChapter(
                    report = report,
                    pageIndexText = idxText,
                    activeTrackTitle = state.activeTrackTitle,
                    isPersian = isPersian,
                    reducedMotion = reducedMotion,
                    active = active,
                    onPreviewTrack = { tr: WrappedTrackStat ->
                        onPlayContextTrack(tr.trackKey, tr.title, previewLabel)
                    }
                )
                WrappedChapter.TOP_ALBUM -> WrappedTopAlbumChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.HABITS -> WrappedHabitsChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.MUSICAL_ACTS -> WrappedMusicalActsChapter(narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.PERSONALITY -> WrappedPersonalityChapter(report, narrative, idxText, isPersian, reducedMotion, active)
                WrappedChapter.SUMMARY_POSTER -> WrappedSummaryPosterChapter(
                    report = report,
                    narrative = narrative,
                    isPersian = isPersian,
                    posterModifier = Modifier.drawWithContent {
                        posterLayer.record { this@drawWithContent.drawContent() }
                        drawLayer(posterLayer)
                    },
                    onShare = {
                        scope.launch {
                            val bmp = runCatching { posterLayer.toImageBitmap().asAndroidBitmap() }.getOrNull() ?: return@launch
                            shareWrappedBitmap(context, bmp)
                        }
                    },
                    onSave = {
                        scope.launch {
                            val bmp = runCatching { posterLayer.toImageBitmap().asAndroidBitmap() }.getOrNull() ?: return@launch
                            val ok = saveWrappedBitmap(context, bmp, report.year)
                            Toast.makeText(
                                context,
                                if (ok) context.getString(R.string.wrapped_saved) else "Failed",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        }

        // Top hairline chrome: thin 2.5dp progress segments + year pill + controls
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                chapters.indices.forEach { i ->
                    val segProgress = when {
                        i < pageIdx -> 1f
                        i == pageIdx -> progressAnim.value
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(chromeLine)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(segProgress.coerceIn(0f, 1f))
                                .height(2.5.dp)
                                .background(chromeFg)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, chromeLine),
                        modifier = Modifier.clickable { showYearMenu = true }
                    ) {
                        Text(
                            text = formatWrappedNumber(state.selectedYear, isPersian).replace("٬", "").replace(",", "") + " ▾",
                            color = chromeFg,
                            fontFamily = Nowruz.body(isPersian),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    DropdownMenu(expanded = showYearMenu, onDismissRequest = { showYearMenu = false }) {
                        state.availableYears.forEach { y ->
                            DropdownMenuItem(
                                text = { Text(formatWrappedNumber(y, isPersian).replace("٬", "").replace(",", "")) },
                                onClick = {
                                    showYearMenu = false
                                    onSelectYear(y)
                                }
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.wrapped_brand_persepolis),
                        fontFamily = Nowruz.body(isPersian),
                        fontSize = 12.sp,
                        color = chromeFg.copy(alpha = 0.72f),
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    IconButton(onClick = onOpenSetup) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = chromeFg, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = null, tint = chromeFg, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Bottom floating contextual soundtrack bar (spoiler-safe before Guess reveal!)
        val showMysteryPill = isWaitingOnGuess
        if (showMysteryPill || !state.activeTrackTitle.isNullOrBlank()) {
            SoundtrackPill(
                title = if (showMysteryPill) "···" else state.activeTrackTitle.orEmpty(),
                contextLabel = if (showMysteryPill) stringResource(R.string.wrapped_guess_kicker) else (state.activeTrackContext ?: themeDefaultLabel),
                isMuted = state.isMuted,
                fg = chromeFg,
                accent = chromeAccent,
                pillBg = chromePill,
                border = chromeLine,
                isPersian = isPersian,
                onToggleMute = onToggleMute,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            )
        }
    }
}

@Composable
private fun SoundtrackPill(
    title: String,
    contextLabel: String,
    isMuted: Boolean,
    fg: Color,
    accent: Color,
    pillBg: Color,
    border: Color,
    isPersian: Boolean,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val eqPhase = if (isMuted) 0f else {
        val inf = rememberInfiniteTransition(label = "eq")
        val v by inf.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
            label = "eq_v"
        )
        v
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = pillBg,
        border = BorderStroke(1.dp, border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.Bottom,
                modifier = Modifier.height(14.dp)
            ) {
                val h1 = if (isMuted) 0.25f else (0.3f + 0.7f * eqPhase)
                val h2 = if (isMuted) 0.25f else (0.3f + 0.7f * (1f - eqPhase))
                val h3 = if (isMuted) 0.25f else (0.4f + 0.6f * eqPhase)
                listOf(h1, h2, h3).forEach { frac ->
                    Box(
                        Modifier
                            .width(2.dp)
                            .height((14f * frac).dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(if (isMuted) fg.copy(alpha = 0.35f) else accent)
                    )
                }
            }
            AnimatedContent(
                targetState = title to contextLabel,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                modifier = Modifier.weight(1f),
                label = "track_pill"
            ) { (t, ctx) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t, fontFamily = Nowruz.body(isPersian), fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("·", color = fg.copy(alpha = 0.4f), fontSize = 12.sp)
                    Text(ctx, fontFamily = Nowruz.body(isPersian), fontSize = 11.sp, color = fg.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                text = stringResource(if (isMuted) R.string.wrapped_soundtrack_unmute else R.string.wrapped_soundtrack_mute),
                fontFamily = Nowruz.body(isPersian),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (isMuted) fg.copy(alpha = 0.65f) else accent,
                modifier = Modifier
                    .clickable(onClick = onToggleMute)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

private fun formatChapterIndex(pos: Int, total: Int, isPersian: Boolean): String {
    val a = formatWrappedNumber(pos, isPersian).let { if (pos < 10) (if (isPersian) "۰$it" else "0$it") else it }
    val b = formatWrappedNumber(total, isPersian).let { if (total < 10) (if (isPersian) "۰$it" else "0$it") else it }
    return "$a / $b"
}

private suspend fun shareWrappedBitmap(context: Context, bitmap: Bitmap) {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "share_cards").apply { mkdirs() }
        val file = File(dir, "logarhythm_wrapped_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 96, it) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.wrapped_share)))
}

private suspend fun saveWrappedBitmap(context: Context, bitmap: Bitmap, year: Int): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val name = "LogaRhythm_Wrapped_${year}_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/LogaRhythm")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext false
            context.contentResolver.openOutputStream(uri)?.use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 96, it)
            } ?: return@withContext false
            true
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LogaRhythm").apply { mkdirs() }
            val file = File(dir, name)
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 96, it) }
            true
        }
    }.getOrDefault(false)
}
