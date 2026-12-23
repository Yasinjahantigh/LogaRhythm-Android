package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.DesktopAppContainer
import com.yasinjahantigh.logarhythm.desktop.data.DesktopArtworkLoader
import com.yasinjahantigh.logarhythm.desktop.data.DesktopPlatformUtils
import com.yasinjahantigh.logarhythm.desktop.download.YtDlpStatus
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

private enum class DownloadTab { SEARCH, SPOTIFY, HISTORY }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadScreen(
    container: DesktopAppContainer,
    modifier: Modifier = Modifier
) {
    val strings = LocalDesktopStrings.current
    val scope = rememberCoroutineScope()

    val downloads by container.database.downloads.collectAsState()
    val settings by container.settingsStore.settings.collectAsState()
    val ytDlpStatus by container.downloadManager.ytDlpManager.status.collectAsState()
    val spotifyPlaylist by container.downloadManager.spotifyPlaylist.collectAsState()
    val spotifyBusy by container.downloadManager.spotifyBusy.collectAsState()
    val spotifyError by container.downloadManager.spotifyError.collectAsState()

    var tab by remember { mutableStateOf(DownloadTab.SEARCH) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedSource by remember { mutableStateOf<DownloadSource?>(null) }
    var showSourceFilters by remember { mutableStateOf(false) }
    var historyStatusFilter by remember { mutableStateOf<DownloadStatus?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var searchResults by remember { mutableStateOf<List<DownloadSearchResult>>(emptyList()) }
    var searchError by remember { mutableStateOf<String?>(null) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var spotifyUrl by remember { mutableStateOf("") }

    fun runSearch() {
        val raw = searchQuery.trim()
        if (raw.isBlank()) return
        if (raw.startsWith("http://") || raw.startsWith("https://")) {
            if (raw.contains("open.spotify.com", ignoreCase = true)) {
                spotifyUrl = raw
                tab = DownloadTab.SPOTIFY
                scope.launch { container.downloadManager.importSpotifyPlaylist(raw) }
            } else {
                container.downloadManager.enqueueDirectLink(raw)
                tab = DownloadTab.HISTORY
            }
            return
        }
        searchJob?.cancel()
        searchError = null
        isSearching = true
        searchJob = scope.launch {
            try {
                container.downloadManager.searchFlow(raw, selectedSource).collect { outcome ->
                    val tracksOnly = outcome.results.filter { it.kind == DownloadResultKind.TRACK }
                    searchResults = tracksOnly
                    if (outcome.isFinal) {
                        isSearching = false
                        searchError = if (tracksOnly.isEmpty() && outcome.failure != null) {
                            outcome.failure!!.name.replace('_', ' ')
                        } else null
                    }
                }
            } finally {
                isSearching = false
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.downloadTitle, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "${strings.downloadFolderLabel}: ${settings.downloadDirectory}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AssistChip(
                    onClick = {
                        if (ytDlpStatus == YtDlpStatus.NOT_INSTALLED) {
                            scope.launch {
                                runCatching { container.downloadManager.ytDlpManager.ensureBinary() }
                            }
                        }
                    },
                    label = {
                        Text(
                            when (ytDlpStatus) {
                                YtDlpStatus.READY -> strings.ytDlpReady
                                YtDlpStatus.DOWNLOADING_BINARY -> strings.ytDlpDownloadingTool
                                YtDlpStatus.NOT_INSTALLED -> strings.ytDlpNotInstalled
                            }
                        )
                    }
                )
                OutlinedButton(
                    onClick = {
                        val dir = File(settings.downloadDirectory)
                        DesktopPlatformUtils.openDirectoryInFileManager(dir)
                    }
                ) {
                    Icon(Icons.Filled.FolderOpen, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.openFolder)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        val activeCount = downloads.count { it.isActive }
        val historySuffix = if (activeCount > 0) " ($activeCount)" else " (${downloads.size})"
        DesktopSegmentedTabs(
            items = listOf(
                DownloadTab.SEARCH to strings.searchTab,
                DownloadTab.SPOTIFY to strings.spotifyTab,
                DownloadTab.HISTORY to (strings.historyTab + historySuffix)
            ),
            selected = tab,
            onSelect = { tab = it }
        )

        Spacer(Modifier.height(14.dp))

        when (tab) {
            DownloadTab.SEARCH -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.downloadSearchHint) },
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Clear, null)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                                    runSearch()
                                    true
                                } else false
                            }
                            .testTag("download_search_input")
                    )
                    FilterChip(
                        selected = showSourceFilters || selectedSource != null,
                        onClick = { showSourceFilters = !showSourceFilters },
                        leadingIcon = { Icon(Icons.Filled.Tune, null, modifier = Modifier.size(16.dp)) },
                        label = {
                            Text(
                                selectedSource?.raw?.replaceFirstChar { it.uppercase() } ?: strings.dlFiltersToggle
                            )
                        },
                        modifier = Modifier.height(50.dp)
                    )
                    Button(
                        onClick = { runSearch() },
                        enabled = searchQuery.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(50.dp).testTag("download_search_btn")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Filled.Search, null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(strings.searchOnline)
                    }
                }

                AnimatedVisibility(visible = showSourceFilters || selectedSource != null) {
                    FlowRow(
                        modifier = Modifier.padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedSource == null,
                            onClick = { selectedSource = null },
                            label = { Text(strings.sourceAll) }
                        )
                        listOf(
                            DownloadSource.ITUNES to "iTunes",
                            DownloadSource.DEEZER to "Deezer",
                            DownloadSource.RADIOJAVAN to "RadioJavan",
                            DownloadSource.PERSIAN_WEB to "Iranian / Web",
                            DownloadSource.YOUTUBE to "YouTube",
                            DownloadSource.SOUNDCLOUD to "SoundCloud",
                            DownloadSource.SAAVN to "JioSaavn"
                        ).forEach { (src, label) ->
                            FilterChip(
                                selected = selectedSource == src,
                                onClick = { selectedSource = if (selectedSource == src) null else src },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (searchResults.isEmpty() && !isSearching) {
                    if (searchError != null) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = searchError!!,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = strings.emptyDownloadSearch,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(onClick = { runSearch() }) {
                                    Text(strings.retry)
                                }
                            }
                        }
                    } else {
                        DesktopEmptyStateCard(
                            icon = Icons.Filled.CloudDownload,
                            title = strings.searchOnline,
                            body = strings.emptyDownloadSearch
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(searchResults, key = { "${it.source.raw}:${it.id}:${it.url}" }) { res ->
                            SearchResultCard(
                                container = container,
                                result = res,
                                onDownload = {
                                    container.downloadManager.enqueue(res)
                                    container.showSnack("${strings.downloading}: ${res.title}")
                                }
                            )
                        }
                    }
                }
            }

            DownloadTab.SPOTIFY -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = spotifyUrl,
                        onValueChange = { spotifyUrl = it },
                        placeholder = { Text(strings.spotifyUrlHint) },
                        leadingIcon = { Icon(Icons.Filled.Link, null) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && (ev.key == Key.Enter || ev.key == Key.NumPadEnter) && spotifyUrl.isNotBlank() && !spotifyBusy) {
                                    scope.launch { container.downloadManager.importSpotifyPlaylist(spotifyUrl) }
                                    true
                                } else false
                            }
                            .testTag("spotify_url_input")
                    )
                    Button(
                        onClick = {
                            scope.launch { container.downloadManager.importSpotifyPlaylist(spotifyUrl) }
                        },
                        enabled = spotifyUrl.isNotBlank() && !spotifyBusy,
                        modifier = Modifier.height(52.dp).testTag("spotify_import_btn")
                    ) {
                        if (spotifyBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.QueueMusic, null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(strings.importSpotify)
                    }
                }

                val spError = spotifyError
                if (spError != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(spError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(14.dp))

                val imported = spotifyPlaylist
                if (imported != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            DesktopArtwork(
                                container = container,
                                uriOrPath = imported.artworkUrl,
                                contentDescription = imported.title,
                                modifier = Modifier.size(72.dp),
                                shape = MaterialTheme.shapes.small
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(imported.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${imported.subtitle} • ${strings.tracksCount(imported.tracks.size)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    container.downloadManager.enqueueSpotifyAll(imported)
                                    tab = DownloadTab.HISTORY
                                }
                            ) {
                                Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.downloadAll)
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(imported.tracks, key = { it.id }) { spTrack ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    DesktopArtwork(
                                        container = container,
                                        uriOrPath = spTrack.artworkUrl,
                                        contentDescription = spTrack.title,
                                        modifier = Modifier.size(46.dp),
                                        shape = MaterialTheme.shapes.extraSmall
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(spTrack.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(spTrack.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(formatDurationMs(spTrack.durationMs), style = MaterialTheme.typography.labelSmall)
                                    OutlinedButton(
                                        onClick = {
                                            container.downloadManager.enqueue(
                                                DownloadSearchResult(
                                                    id = "sp_${spTrack.id}",
                                                    title = spTrack.title,
                                                    artist = spTrack.artist,
                                                    source = DownloadSource.ITUNES,
                                                    url = "https://music.apple.com/song/${spTrack.id}",
                                                    durationMs = spTrack.durationMs,
                                                    thumbnailUrl = spTrack.artworkUrl,
                                                    kind = DownloadResultKind.TRACK,
                                                    album = spTrack.album
                                                )
                                            )
                                        }
                                    ) {
                                        Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(strings.download)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DownloadTab.HISTORY -> {
                val activeDownloads = remember(downloads) {
                    downloads.filter { it.isActive }.sortedByDescending { it.updatedAt }
                }
                val failedDownloads = remember(downloads) {
                    downloads.filter { it.status == DownloadStatus.FAILED }.sortedByDescending { it.updatedAt }
                }
                val savedDownloads = remember(downloads) {
                    downloads.filter { it.status == DownloadStatus.SAVED }.sortedByDescending { it.updatedAt }
                }
                if (downloads.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = historyStatusFilter == null,
                                onClick = { historyStatusFilter = null },
                                label = { Text(strings.dlFilterAll(downloads.size)) }
                            )
                            if (activeDownloads.isNotEmpty()) {
                                FilterChip(
                                    selected = historyStatusFilter == DownloadStatus.DOWNLOADING,
                                    onClick = { historyStatusFilter = if (historyStatusFilter == DownloadStatus.DOWNLOADING) null else DownloadStatus.DOWNLOADING },
                                    label = { Text(strings.dlFilterActive(activeDownloads.size)) }
                                )
                            }
                            if (failedDownloads.isNotEmpty()) {
                                FilterChip(
                                    selected = historyStatusFilter == DownloadStatus.FAILED,
                                    onClick = { historyStatusFilter = if (historyStatusFilter == DownloadStatus.FAILED) null else DownloadStatus.FAILED },
                                    label = { Text(strings.dlFilterFailed(failedDownloads.size)) }
                                )
                            }
                            if (savedDownloads.isNotEmpty()) {
                                FilterChip(
                                    selected = historyStatusFilter == DownloadStatus.SAVED,
                                    onClick = { historyStatusFilter = if (historyStatusFilter == DownloadStatus.SAVED) null else DownloadStatus.SAVED },
                                    label = { Text(strings.dlFilterSaved(savedDownloads.size)) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (failedDownloads.isNotEmpty()) {
                                OutlinedButton(onClick = { container.downloadManager.retryAllFailed() }) {
                                    Text(strings.retryFailedAction)
                                }
                            }
                            OutlinedButton(onClick = { container.database.clearFinishedDownloads() }) {
                                Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.clearQueue)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                val showActive = historyStatusFilter == null || historyStatusFilter == DownloadStatus.DOWNLOADING
                val showFailed = historyStatusFilter == null || historyStatusFilter == DownloadStatus.FAILED
                val showSaved = historyStatusFilter == null || historyStatusFilter == DownloadStatus.SAVED
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (showActive && activeDownloads.isNotEmpty()) {
                        item(key = "dl_hdr_active") {
                            Text(
                                text = strings.dlGroupActive(activeDownloads.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        items(activeDownloads, key = { it.id }) { item ->
                            DownloadHistoryRow(
                                container = container,
                                item = item,
                                onCancel = { container.downloadManager.cancel(item.id) },
                                onRetry = { container.downloadManager.retry(item) }
                            )
                        }
                    }
                    if (showFailed && failedDownloads.isNotEmpty()) {
                        item(key = "dl_hdr_failed") {
                            Text(
                                text = strings.dlGroupFailed(failedDownloads.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        items(failedDownloads, key = { it.id }) { item ->
                            DownloadHistoryRow(
                                container = container,
                                item = item,
                                onCancel = { container.downloadManager.cancel(item.id) },
                                onRetry = { container.downloadManager.retry(item) }
                            )
                        }
                    }
                    if (showSaved && savedDownloads.isNotEmpty()) {
                        item(key = "dl_hdr_saved") {
                            Text(
                                text = strings.dlGroupSaved(savedDownloads.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        items(savedDownloads, key = { it.id }) { item ->
                            DownloadHistoryRow(
                                container = container,
                                item = item,
                                onCancel = { container.downloadManager.cancel(item.id) },
                                onRetry = { container.downloadManager.retry(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    container: DesktopAppContainer,
    result: DownloadSearchResult,
    onDownload: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            DesktopArtwork(
                container = container,
                uriOrPath = result.thumbnailUrl,
                contentDescription = result.title,
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp),
                maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    result.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    result.artist.takeIf { it.isNotBlank() },
                    result.album.takeIf { it.isNotBlank() && !it.equals(result.title, ignoreCase = true) },
                    formatDurationMs(result.durationMs).takeIf { result.durationMs > 0L }
                ).joinToString(" · ")
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            ) {
                Text(
                    text = result.source.raw.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Button(onClick = onDownload) {
                Icon(Icons.Filled.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.download)
            }
        }
    }
}

@Composable
private fun DownloadHistoryRow(
    container: DesktopAppContainer,
    item: DownloadItem,
    onCancel: () -> Unit,
    onRetry: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            color = when {
                item.isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
                item.status == DownloadStatus.FAILED -> MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
            }
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DesktopArtwork(
                    container = container,
                    uriOrPath = item.artworkUrl,
                    contentDescription = item.title,
                    modifier = Modifier.size(46.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                    maxDimPx = DesktopArtworkLoader.SizeBucket.THUMB.maxDimPx
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subtitle = when (item.status) {
                        DownloadStatus.FAILED -> item.errorMessage ?: strings.failed
                        DownloadStatus.SAVED -> strings.downloaded
                        DownloadStatus.CANCELLED -> strings.cancel
                        else -> item.statusDetail ?: strings.downloading
                    }
                    Text(
                        text = "${item.artist.ifBlank { item.source.raw }} • $subtitle",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (item.status) {
                    DownloadStatus.SAVED -> Icon(Icons.Filled.CheckCircle, contentDescription = strings.downloaded, tint = MaterialTheme.colorScheme.primary)
                    DownloadStatus.FAILED -> {
                        Icon(Icons.Filled.ErrorOutline, contentDescription = strings.failed, tint = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = onRetry) {
                            Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.retry)
                        }
                    }
                    DownloadStatus.CANCELLED -> {
                        OutlinedButton(onClick = onRetry) { Text(strings.retry) }
                    }
                    else -> {
                        Text("${item.progress}%", style = MaterialTheme.typography.labelMedium)
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Filled.Cancel, contentDescription = strings.cancel)
                        }
                    }
                }
            }
            if (item.isActive) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
