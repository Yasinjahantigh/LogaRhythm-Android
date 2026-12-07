package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.model.Track
import com.yasinjahantigh.logarhythm.domain.sync.TrackKeyNormalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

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

    val sinceMs = remember(selectedRange) {
        val d = selectedRange.daysBack ?: return@remember 0L
        System.currentTimeMillis() - d * 24L * 60L * 60L * 1000L
    }

    val combinedEvents = remember(tracks, localEvents, remoteEvents, sinceMs) {
        val byId = tracks.associateBy { it.id }
        val byKey = tracks.associateBy { TrackKeyNormalizer.titleKey(it.artist, it.title) }
        val list = ArrayList<CombinedPlayEvent>(localEvents.size + remoteEvents.size)
        val localDtos = container.database.buildLocalSyncPlayEvents(container.settingsStore.current.syncDeviceId, 5000)
        val dtoByTs = localDtos.associateBy { it.timestamp }
        for (ev in localEvents) {
            if (ev.timestamp < sinceMs) continue
            val t = byId[ev.trackId]
            val fallback = dtoByTs[ev.timestamp]
            val title = t?.title ?: fallback?.title ?: continue
            val artist = t?.artist ?: fallback?.artist.orEmpty()
            val album = t?.album ?: fallback?.album.orEmpty()
            list += CombinedPlayEvent(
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
        for (re in remoteEvents) {
            if (re.timestamp < sinceMs) continue
            val key = TrackKeyNormalizer.titleKey(re.artist, re.title)
            list += CombinedPlayEvent(
                title = re.title,
                artist = re.artist,
                album = re.album,
                timestamp = re.timestamp,
                listenedMs = re.listenedMs,
                skipped = re.skipped,
                isRemote = true,
                matchedLocalTrack = byKey[key]
            )
        }
        list.sortByDescending { it.timestamp }
        list
    }

    val totalListenMs = remember(combinedEvents) { combinedEvents.sumOf { it.listenedMs } }
    val localListenMs = remember(combinedEvents) { combinedEvents.filterNot { it.isRemote }.sumOf { it.listenedMs } }
    val remoteListenMs = remember(combinedEvents) { combinedEvents.filter { it.isRemote }.sumOf { it.listenedMs } }
    val completedCount = remember(combinedEvents) { combinedEvents.count { !it.skipped } }
    val completionPct = remember(combinedEvents, completedCount) {
        if (combinedEvents.isEmpty()) 0 else ((completedCount * 100f) / combinedEvents.size).toInt().coerceIn(0, 100)
    }

    val peakHour = remember(combinedEvents) {
        if (combinedEvents.isEmpty()) null
        else {
            val counts = IntArray(24)
            val cal = Calendar.getInstance()
            for (ev in combinedEvents) {
                cal.timeInMillis = ev.timestamp
                counts[cal.get(Calendar.HOUR_OF_DAY)]++
            }
            var best = 0
            for (h in 1 until 24) if (counts[h] > counts[best]) best = h
            best
        }
    }

    val streakDays = remember(localEvents, remoteEvents) {
        val zone = ZoneId.systemDefault()
        val activeDates = HashSet<LocalDate>()
        for (ev in localEvents) activeDates += Instant.ofEpochMilli(ev.timestamp).atZone(zone).toLocalDate()
        for (re in remoteEvents) activeDates += Instant.ofEpochMilli(re.timestamp).atZone(zone).toLocalDate()
        if (activeDates.isEmpty()) 0
        else {
            var streak = 0
            var day = LocalDate.now(zone)
            if (day !in activeDates) day = day.minusDays(1)
            while (day in activeDates) {
                streak++
                day = day.minusDays(1)
            }
            streak
        }
    }

    val topSongs = remember(combinedEvents) {
        val map = LinkedHashMap<String, AggregatedRow>()
        for (ev in combinedEvents) {
            val k = TrackKeyNormalizer.titleKey(ev.artist, ev.title)
            val prev = map[k]
            val addPlay = if (ev.skipped) 0 else 1
            map[k] = if (prev == null) {
                AggregatedRow(
                    title = ev.title,
                    subtitle = ev.artist,
                    plays = addPlay,
                    listenedMs = ev.listenedMs,
                    artworkUri = ev.matchedLocalTrack?.artworkUri,
                    localTrack = ev.matchedLocalTrack
                )
            } else {
                prev.copy(
                    plays = prev.plays + addPlay,
                    listenedMs = prev.listenedMs + ev.listenedMs,
                    artworkUri = prev.artworkUri ?: ev.matchedLocalTrack?.artworkUri,
                    localTrack = prev.localTrack ?: ev.matchedLocalTrack
                )
            }
        }
        map.values.sortedWith(compareByDescending<AggregatedRow> { it.plays }.thenByDescending { it.listenedMs }).take(60)
    }

    val topArtists = remember(combinedEvents) {
        val map = LinkedHashMap<String, AggregatedRow>()
        for (ev in combinedEvents) {
            val clean = ev.artist.trim()
            if (clean.isBlank()) continue
            val k = clean.lowercase()
            val prev = map[k]
            val addPlay = if (ev.skipped) 0 else 1
            map[k] = if (prev == null) {
                AggregatedRow(
                    title = clean,
                    subtitle = "",
                    plays = addPlay,
                    listenedMs = ev.listenedMs,
                    artworkUri = ev.matchedLocalTrack?.artworkUri,
                    localTrack = ev.matchedLocalTrack
                )
            } else {
                prev.copy(
                    plays = prev.plays + addPlay,
                    listenedMs = prev.listenedMs + ev.listenedMs,
                    artworkUri = prev.artworkUri ?: ev.matchedLocalTrack?.artworkUri
                )
            }
        }
        map.values.sortedWith(compareByDescending<AggregatedRow> { it.plays }.thenByDescending { it.listenedMs }).take(50)
    }

    val topAlbums = remember(combinedEvents) {
        val map = LinkedHashMap<String, AggregatedRow>()
        for (ev in combinedEvents) {
            val cleanAlb = ev.album.trim()
            if (cleanAlb.isBlank()) continue
            val k = "${cleanAlb.lowercase()}|${ev.artist.trim().lowercase()}"
            val prev = map[k]
            val addPlay = if (ev.skipped) 0 else 1
            map[k] = if (prev == null) {
                AggregatedRow(
                    title = cleanAlb,
                    subtitle = ev.artist,
                    plays = addPlay,
                    listenedMs = ev.listenedMs,
                    artworkUri = ev.matchedLocalTrack?.artworkUri,
                    localTrack = ev.matchedLocalTrack
                )
            } else {
                prev.copy(
                    plays = prev.plays + addPlay,
                    listenedMs = prev.listenedMs + ev.listenedMs,
                    artworkUri = prev.artworkUri ?: ev.matchedLocalTrack?.artworkUri
                )
            }
        }
        map.values.sortedWith(compareByDescending<AggregatedRow> { it.plays }.thenByDescending { it.listenedMs }).take(50)
    }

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
                sub = "${strings.statsRemotePlays} (${combinedEvents.count { it.isRemote }})",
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
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.statsEmptyHint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
                    val row = AggregatedRow(
                        title = ev.title,
                        subtitle = listOfNotNull(
                            ev.artist.takeIf { it.isNotBlank() },
                            if (ev.isRemote) strings.statsRemotePlays else strings.statsLocalPlays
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
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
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
                    iconSize = 20.dp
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
