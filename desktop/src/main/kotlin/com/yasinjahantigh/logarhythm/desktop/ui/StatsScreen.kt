package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.core.utils.TimeUtils
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.library.ArtistSplitter
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale

private enum class DesktopStatsRange(val daysBack: Long?) {
    WEEK(7L),
    MONTH(30L),
    YEAR(365L),
    ALL(null)
}

private enum class DesktopStatsTab { SONGS, ARTISTS, ALBUMS, HISTORY }

private data class CombinedPlayEvent(
    val title: String,
    val artist: String,
    val album: String,
    val timestamp: Long,
    val listenedMs: Long,
    val skipped: Boolean,
    val isRemote: Boolean,
    val matchedLocalTrack: Track?
)

private data class AggregatedRow(
    val title: String,
    val subtitle: String,
    val plays: Int,
    val listenedMs: Long,
    val artworkUri: String?,
    val localTrack: Track?
)

private data class ComputedStatsSnapshot(
    val combinedEvents: List<CombinedPlayEvent> = emptyList(),
    val totalListenMs: Long = 0L,
    val localListenMs: Long = 0L,
    val remoteListenMs: Long = 0L,
    val remoteCount: Int = 0,
    val completedCount: Int = 0,
    val completionPct: Int = 0,
    val peakHour: Int? = null,
    val streakDays: Int = 0,
    val topSongs: List<AggregatedRow> = emptyList(),
    val topArtists: List<AggregatedRow> = emptyList(),
    val topAlbums: List<AggregatedRow> = emptyList()
)

private val HISTORY_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH)

@Composable
fun DesktopStatsScreen(
    container: DesktopAppContainer,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val tracks by container.database.tracks.collectAsState()
    val localEvents by container.database.playEvents.collectAsState()
    val remoteEvents by container.database.syncedRemotePlayEvents.collectAsState()

    var selectedRange by remember { mutableStateOf(DesktopStatsRange.ALL) }
    var selectedTab by remember { mutableStateOf(DesktopStatsTab.SONGS) }

    val stats by produceState(
        initialValue = ComputedStatsSnapshot(),
        tracks,
        localEvents,
        remoteEvents,
        selectedRange
    ) {
        value = withContext(Dispatchers.Default) {
            val sinceMs = selectedRange.daysBack?.let { d ->
                System.currentTimeMillis() - d * 24L * 60L * 60L * 1000L
            } ?: 0L
            val localDtos = withContext(Dispatchers.IO) {
                container.database.buildLocalSyncPlayEvents(container.settingsStore.current.syncDeviceId, 5000)
            }
            val byId = tracks.associateBy { it.id }
            val byKey = tracks.associateBy { TrackKeyNormalizer.titleKey(it.artist, it.title) }
            val dtoByTs = localDtos.associateBy { it.timestamp }
            val combined = ArrayList<CombinedPlayEvent>(localEvents.size + remoteEvents.size)
            val localEventKeys = HashSet<Pair<Long, String>>(localEvents.size)

            for (ev in localEvents) {
                if (ev.timestamp < sinceMs) continue
                val t = byId[ev.trackId]
                val fallback = dtoByTs[ev.timestamp]
                val title = t?.title ?: fallback?.title ?: continue
                val artist = t?.artist ?: fallback?.artist.orEmpty()
                val album = t?.album ?: fallback?.album.orEmpty()
                localEventKeys += (ev.timestamp / 1000L) to TrackKeyNormalizer.titleKey(artist, title)
                combined += CombinedPlayEvent(
                    title = title,
                    artist = artist,
                    album = album,
                    timestamp = ev.timestamp,
                    listenedMs = ev.listenedMs,
                    skipped = ev.skipped,
                    isRemote = false,
                    matchedLocalTrack = t ?: byKey[TrackKeyNormalizer.titleKey(artist, title)]
                )
            }
            val dedupRemote = LinkedHashMap<Pair<Long, String>, CombinedPlayEvent>(remoteEvents.size)
            for (re in remoteEvents) {
                if (re.timestamp < sinceMs) continue
                val key = TrackKeyNormalizer.titleKey(re.artist, re.title)
                val eventKey = (re.timestamp / 1000L) to key
                if (eventKey in localEventKeys) continue
                val existing = dedupRemote[eventKey]
                if (existing == null) {
                    dedupRemote[eventKey] = CombinedPlayEvent(
                        title = re.title,
                        artist = re.artist,
                        album = re.album,
                        timestamp = re.timestamp,
                        listenedMs = re.listenedMs,
                        skipped = re.skipped,
                        isRemote = true,
                        matchedLocalTrack = byKey[key]
                    )
                } else {
                    dedupRemote[eventKey] = existing.copy(
                        listenedMs = maxOf(existing.listenedMs, re.listenedMs),
                        skipped = existing.skipped && re.skipped
                    )
                }
            }
            combined.addAll(dedupRemote.values)
            combined.sortByDescending { it.timestamp }

            var totalMs = 0L
            var localMs = 0L
            var remoteMs = 0L
            var remoteCnt = 0
            var completed = 0
            val hourCounts = IntArray(24)
            val cal = Calendar.getInstance()

            val songMap = LinkedHashMap<String, AggregatedRow>()
            val artistMap = LinkedHashMap<String, AggregatedRow>()
            val albumMap = LinkedHashMap<String, AggregatedRow>()

            for (ev in combined) {
                totalMs += ev.listenedMs
                if (ev.isRemote) {
                    remoteMs += ev.listenedMs
                    remoteCnt++
                } else {
                    localMs += ev.listenedMs
                }
                if (!ev.skipped) completed++
                cal.timeInMillis = ev.timestamp
                hourCounts[cal.get(Calendar.HOUR_OF_DAY)]++

                val addPlay = if (ev.skipped) 0 else 1
                val sKey = TrackKeyNormalizer.titleKey(ev.artist, ev.title)
                songMap[sKey] = songMap[sKey]?.let { prev ->
                    prev.copy(
                        plays = prev.plays + addPlay,
                        listenedMs = prev.listenedMs + ev.listenedMs,
                        artworkUri = prev.artworkUri ?: ev.matchedLocalTrack?.artworkUri,
                        localTrack = prev.localTrack ?: ev.matchedLocalTrack
                    )
                } ?: AggregatedRow(
                    title = ev.title,
                    subtitle = ev.artist,
                    plays = addPlay,
                    listenedMs = ev.listenedMs,
                    artworkUri = ev.matchedLocalTrack?.artworkUri,
                    localTrack = ev.matchedLocalTrack
                )

                val cleanArtist = ev.artist.trim()
                if (cleanArtist.isNotBlank()) {
                    val splitArtists = ArtistSplitter.split(cleanArtist, ArtistSplitter.DEFAULT_SEPARATORS)
                    val names = if (splitArtists.isEmpty()) listOf(cleanArtist) else splitArtists
                    for (artistName in names) {
                        val cleanPart = artistName.trim()
                        if (cleanPart.isBlank()) continue
                        val aKey = TrackKeyNormalizer.normalizeArtistKey(cleanPart)
                        if (aKey.isBlank()) continue
                        artistMap[aKey] = artistMap[aKey]?.let { prev ->
                            prev.copy(
                                plays = prev.plays + addPlay,
                                listenedMs = prev.listenedMs + ev.listenedMs,
                                artworkUri = prev.artworkUri ?: ev.matchedLocalTrack?.artworkUri
                            )
                        } ?: AggregatedRow(
                            title = cleanPart,
                            subtitle = "",
                            plays = addPlay,
                            listenedMs = ev.listenedMs,
                            artworkUri = ev.matchedLocalTrack?.artworkUri,
                            localTrack = ev.matchedLocalTrack
                        )
                    }
                }

                val cleanAlbum = ev.album.trim()
                if (cleanAlbum.isNotBlank()) {
                    val albKey = "${TrackKeyNormalizer.normalizeArtistKey(cleanAlbum)}|${TrackKeyNormalizer.normalizeArtistKey(cleanArtist)}"
                    albumMap[albKey] = albumMap[albKey]?.let { prev ->
                        prev.copy(
                            plays = prev.plays + addPlay,
                            listenedMs = prev.listenedMs + ev.listenedMs,
                            artworkUri = prev.artworkUri ?: ev.matchedLocalTrack?.artworkUri
                        )
                    } ?: AggregatedRow(
                        title = cleanAlbum,
                        subtitle = ev.artist,
                        plays = addPlay,
                        listenedMs = ev.listenedMs,
                        artworkUri = ev.matchedLocalTrack?.artworkUri,
                        localTrack = ev.matchedLocalTrack
                    )
                }
            }

            val peak = if (combined.isEmpty()) null else {
                var best = 0
                for (h in 1 until 24) if (hourCounts[h] > hourCounts[best]) best = h
                best
            }

            val zone = ZoneId.systemDefault()
            val activeDates = HashSet<LocalDate>()
            for (ev in localEvents) activeDates += Instant.ofEpochMilli(ev.timestamp).atZone(zone).toLocalDate()
            for (re in remoteEvents) activeDates += Instant.ofEpochMilli(re.timestamp).atZone(zone).toLocalDate()
            val streak = if (activeDates.isEmpty()) 0 else {
                var cnt = 0
                var day = LocalDate.now(zone)
                if (day !in activeDates) day = day.minusDays(1)
                while (day in activeDates) {
                    cnt++
                    day = day.minusDays(1)
                }
                cnt
            }

            val cmp = compareByDescending<AggregatedRow> { it.plays }.thenByDescending { it.listenedMs }
            ComputedStatsSnapshot(
                combinedEvents = combined,
                totalListenMs = totalMs,
                localListenMs = localMs,
                remoteListenMs = remoteMs,
                remoteCount = remoteCnt,
                completedCount = completed,
                completionPct = if (combined.isEmpty()) 0 else ((completed * 100f) / combined.size).toInt().coerceIn(0, 100),
                peakHour = peak,
                streakDays = streak,
                topSongs = songMap.values.sortedWith(cmp).take(60),
                topArtists = artistMap.values.sortedWith(cmp).take(50),
                topAlbums = albumMap.values.sortedWith(cmp).take(50)
            )
        }
    }

    val combinedEvents = stats.combinedEvents
    val totalListenMs = stats.totalListenMs
    val localListenMs = stats.localListenMs
    val remoteListenMs = stats.remoteListenMs
    val completedCount = stats.completedCount
    val completionPct = stats.completionPct
    val peakHour = stats.peakHour
    val streakDays = stats.streakDays
    val topSongs = stats.topSongs
    val topArtists = stats.topArtists
    val topAlbums = stats.topAlbums

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(strings.statsTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                Text(strings.statsSubtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    DesktopStatsRange.WEEK to strings.statsRangeWeek,
                    DesktopStatsRange.MONTH to strings.statsRangeMonth,
                    DesktopStatsRange.YEAR to strings.statsRangeYear,
                    DesktopStatsRange.ALL to strings.statsRangeAll
                ).forEach { (range, label) ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { selectedRange = range },
                        label = { Text(label) }
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        val wrappedCalendarKey = container.settingsStore.settings.collectAsState().value.wrappedCalendar
        val showSeasonalWrapped = remember(wrappedCalendarKey) {
            val cal = com.yasinjahantigh.logarhythm.domain.wrapped.WrappedCalendar.fromKey(wrappedCalendarKey)
            com.yasinjahantigh.logarhythm.domain.wrapped.JalaliDate.isSeasonalBannerWindow(cal)
        }
        var showWrappedDialog by remember { mutableStateOf(false) }
        if (showWrappedDialog) {
            com.yasinjahantigh.logarhythm.desktop.ui.wrapped.DesktopWrappedDialog(
                container = container,
                onDismiss = { showWrappedDialog = false }
            )
        }
        if (showSeasonalWrapped) {
            Surface(
                onClick = { showWrappedDialog = true },
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF17120C),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF4B266).copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(strings.wrappedEntryTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFFF6F1E9))
                        Text(strings.wrappedEntrySubtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xFFF4B266))
                    }
                    Surface(shape = RoundedCornerShape(999.dp), color = Color(0xFFF4B266)) {
                        Text(strings.wrappedPlayStory, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFF17120C), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // Summary KPI Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            StatMetricCard(
                icon = Icons.Filled.Schedule,
                label = strings.statsTotalTime,
                value = formatHoursMinutes(totalListenMs),
                sub = "${strings.statsLocalPlays}: ${formatHoursMinutes(localListenMs)}",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                icon = Icons.Filled.BarChart,
                label = strings.statsCompletedPlays,
                value = "$completedCount",
                sub = strings.statsCompletionRate(completionPct),
                accent = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                icon = Icons.Filled.LocalFireDepartment,
                label = strings.statsPeakHour,
                value = peakHour?.let { "%02d:00".format(it) } ?: "—",
                sub = strings.statsStreakDays(streakDays),
                accent = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                icon = Icons.Filled.Devices,
                label = strings.statsDeviceBreakdown,
                value = formatHoursMinutes(remoteListenMs),
                sub = "${strings.statsRemotePlays} (${stats.remoteCount})",
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(18.dp))

        DesktopSegmentedTabs(
            items = listOf(
                DesktopStatsTab.SONGS to strings.statsTopSongs,
                DesktopStatsTab.ARTISTS to strings.statsTopArtists,
                DesktopStatsTab.ALBUMS to strings.statsTopAlbums,
                DesktopStatsTab.HISTORY to strings.statsRecentHistory
            ),
            selected = selectedTab,
            onSelect = { selectedTab = it }
        )

        Spacer(Modifier.height(14.dp))

        if (combinedEvents.isEmpty()) {
            DesktopEmptyStateCard(
                icon = Icons.Filled.BarChart,
                title = strings.statsTitle,
                body = strings.statsEmptyHint
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (selectedTab) {
                DesktopStatsTab.SONGS -> itemsIndexed(topSongs) { idx, row ->
                    StatsRankRow(container, idx + 1, row, Icons.Filled.MusicNote)
                }
                DesktopStatsTab.ARTISTS -> itemsIndexed(topArtists) { idx, row ->
                    StatsRankRow(container, idx + 1, row, Icons.Filled.Person)
                }
                DesktopStatsTab.ALBUMS -> itemsIndexed(topAlbums) { idx, row ->
                    StatsRankRow(container, idx + 1, row, Icons.Filled.Album)
                }
                DesktopStatsTab.HISTORY -> itemsIndexed(combinedEvents.take(80)) { idx, ev ->
                    val timeStr = remember(ev.timestamp) {
                        runCatching {
                            Instant.ofEpochMilli(ev.timestamp)
                                .atZone(ZoneId.systemDefault())
                                .format(HISTORY_TIME_FORMATTER)
                        }.getOrDefault("")
                    }
                    val row = AggregatedRow(
                        title = ev.title,
                        subtitle = listOfNotNull(
                            ev.artist.takeIf { it.isNotBlank() },
                            if (ev.isRemote) strings.statsRemotePlays else strings.statsLocalPlays,
                            timeStr.takeIf { it.isNotBlank() }
                        ).joinToString(" • "),
                        plays = if (ev.skipped) 0 else 1,
                        listenedMs = ev.listenedMs,
                        artworkUri = ev.matchedLocalTrack?.artworkUri,
                        localTrack = ev.matchedLocalTrack
                    )
                    StatsRankRow(container, idx + 1, row, Icons.Filled.MusicNote)
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    icon: ImageVector,
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.10f), Color.Transparent)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatsRankRow(
    container: DesktopAppContainer,
    rank: Int,
    row: AggregatedRow,
    fallbackIcon: ImageVector
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (hovered && row.localTrack != null) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .hoverable(interaction)
            .clickable(enabled = row.localTrack != null) {
                row.localTrack?.let { container.playbackController.playTrack(it) }
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "#$rank",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(34.dp)
            )
            if (row.artworkUri != null) {
                DesktopArtwork(
                    container = container,
                    uriOrPath = row.artworkUri,
                    contentDescription = row.title,
                    modifier = Modifier.size(44.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                    iconSize = 20.dp,
                    maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(MaterialTheme.shapes.extraSmall)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(fallbackIcon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(row.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (row.subtitle.isNotBlank()) {
                    Text(row.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (row.plays > 0) {
                Text("${row.plays}x", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            Text(formatHoursMinutes(row.listenedMs), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (row.localTrack != null) {
                Icon(Icons.Filled.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun formatHoursMinutes(ms: Long): String = TimeUtils.formatListeningTimeSummary(ms)
