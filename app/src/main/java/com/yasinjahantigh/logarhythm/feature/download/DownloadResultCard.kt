package com.yasinjahantigh.logarhythm.feature.download

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadSearchResult
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus
import com.yasinjahantigh.logarhythm.ui.components.ArtworkImage

@Composable
fun DownloadResultCard(
    result: DownloadSearchResult,
    activeItem: DownloadItem?,
    onClick: () -> Unit,
    onDownloadClick: (() -> Unit)? = null,
    onDownloadAlbum: (() -> Unit)? = null,
    isPreviewLoading: Boolean = false,
    isPreviewPlaying: Boolean = false,
    onTogglePreview: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("download_result_${result.source.raw}_${result.id}"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ArtworkImage(
                uri = result.thumbnailUrl,
                fallbackKey = result.title,
                modifier = Modifier.size(60.dp),
                shape = if (result.kind == DownloadResultKind.ARTIST) CircleShape else RoundedCornerShape(15.dp),
                icon = when (result.kind) {
                    DownloadResultKind.ARTIST -> Icons.Filled.Person
                    DownloadResultKind.ALBUM -> Icons.Filled.Album
                    else -> null
                },
                contentDescription = stringResource(R.string.cd_artwork, result.title)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = result.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val durationLabel = if (result.kind == DownloadResultKind.TRACK && result.durationMs > 0L) {
                    val totalSec = result.durationMs / 1000L
                    val min = totalSec / 60L
                    val sec = totalSec % 60L
                    "%d:%02d".format(min, sec)
                } else ""
                val artistLabel = result.artist.ifBlank { stringResource(R.string.unknown_artist) }
                val metaText = when {
                    result.kind == DownloadResultKind.ARTIST && result.matchedSources.size > 1 -> ""
                    durationLabel.isNotEmpty() -> "$artistLabel · $durationLabel"
                    else -> artistLabel
                }
                if (metaText.isNotEmpty()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(5.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SourceBadges(result)
                    if (result.kind == DownloadResultKind.TRACK && result.album.isNotBlank() &&
                        !result.album.equals(result.title, ignoreCase = true)
                    ) {
                        Text(
                            text = result.album,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
                if (activeItem != null && activeItem.isActive) {
                    Spacer(modifier = Modifier.padding(top = 8.dp))
                    if (activeItem.status == DownloadStatus.DOWNLOADING && activeItem.progress > 0) {
                        LinearProgressIndicator(
                            progress = { activeItem.progress / 100f },
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp))
                        )
                    }
                    Spacer(modifier = Modifier.padding(top = 4.dp))
                    Text(
                        text = downloadStatusLabel(activeItem),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else if (activeItem?.status == DownloadStatus.SAVED) {
                    Spacer(modifier = Modifier.padding(top = 4.dp))
                    Text(
                        text = stringResource(R.string.download_status_saved),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (activeItem?.status == DownloadStatus.FAILED) {
                    Spacer(modifier = Modifier.padding(top = 4.dp))
                    Text(
                        text = stringResource(R.string.download_status_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (result.kind != com.yasinjahantigh.logarhythm.domain.model.DownloadResultKind.TRACK) {
                FilledTonalIconButton(onClick = onClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = result.title
                    )
                }
            } else {
                if (onTogglePreview != null) {
                    FilledTonalIconButton(onClick = onTogglePreview) {
                        when {
                            isPreviewLoading -> CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            isPreviewPlaying -> Icon(
                                imageVector = Icons.Filled.Pause,
                                contentDescription = stringResource(R.string.cd_pause)
                            )
                            else -> Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(R.string.download_preview_action)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                if (onDownloadAlbum != null && activeItem?.isActive != true) {
                    FilledTonalIconButton(onClick = onDownloadAlbum) {
                        Icon(
                            imageVector = Icons.Filled.Album,
                            contentDescription = stringResource(R.string.download_album)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                when {
                    activeItem?.isActive == true -> CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                    activeItem?.status == DownloadStatus.SAVED -> Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    else -> FilledIconButton(
                        onClick = { (onDownloadClick ?: onClick).invoke() },
                        modifier = Modifier.testTag("download_action_${result.source.raw}_${result.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Download,
                            contentDescription = stringResource(R.string.cd_download_item, result.title)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceBadges(result: DownloadSearchResult) {
    if (result.kind == DownloadResultKind.ARTIST && result.matchedSources.size > 1) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            result.matchedSources.sortedBy { it.ordinal }.forEach { src ->
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        text = stringResource(downloadSourceLabelRes(src)),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    } else {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Text(
                text = stringResource(downloadSourceLabelRes(result.source)),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}
