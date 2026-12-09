package com.yasinjahantigh.logarhythm.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.R

private data class FeatureGuideItem(
    val icon: ImageVector,
    val titleRes: Int,
    val descRes: Int,
    val whereRes: Int
)

private val GUIDE_ITEMS = listOf(
    FeatureGuideItem(
        icon = Icons.Filled.Devices,
        titleRes = R.string.fg_sync_title,
        descRes = R.string.fg_sync_desc,
        whereRes = R.string.fg_sync_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Radio,
        titleRes = R.string.fg_jam_title,
        descRes = R.string.fg_jam_desc,
        whereRes = R.string.fg_jam_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Cloud,
        titleRes = R.string.fg_account_title,
        descRes = R.string.fg_account_desc,
        whereRes = R.string.fg_account_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.QueueMusic,
        titleRes = R.string.fg_endless_title,
        descRes = R.string.fg_endless_desc,
        whereRes = R.string.fg_endless_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.PlaylistPlay,
        titleRes = R.string.fg_mixes_title,
        descRes = R.string.fg_mixes_desc,
        whereRes = R.string.fg_mixes_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.NotificationsActive,
        titleRes = R.string.fg_radar_title,
        descRes = R.string.fg_radar_desc,
        whereRes = R.string.fg_radar_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.CloudDownload,
        titleRes = R.string.fg_downloader_title,
        descRes = R.string.fg_downloader_desc,
        whereRes = R.string.fg_downloader_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Public,
        titleRes = R.string.fg_import_title,
        descRes = R.string.fg_import_desc,
        whereRes = R.string.fg_import_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Lyrics,
        titleRes = R.string.fg_lyrics_title,
        descRes = R.string.fg_lyrics_desc,
        whereRes = R.string.fg_lyrics_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.People,
        titleRes = R.string.fg_community_title,
        descRes = R.string.fg_community_desc,
        whereRes = R.string.fg_community_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Bookmark,
        titleRes = R.string.fg_moments_title,
        descRes = R.string.fg_moments_desc,
        whereRes = R.string.fg_moments_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.BarChart,
        titleRes = R.string.fg_reports_title,
        descRes = R.string.fg_reports_desc,
        whereRes = R.string.fg_reports_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Equalizer,
        titleRes = R.string.fg_dsp_title,
        descRes = R.string.fg_dsp_desc,
        whereRes = R.string.fg_dsp_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.DirectionsCar,
        titleRes = R.string.fg_carmode_title,
        descRes = R.string.fg_carmode_desc,
        whereRes = R.string.fg_carmode_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Bedtime,
        titleRes = R.string.fg_timer_title,
        descRes = R.string.fg_timer_desc,
        whereRes = R.string.fg_timer_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Tune,
        titleRes = R.string.fg_custom_title,
        descRes = R.string.fg_custom_desc,
        whereRes = R.string.fg_custom_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.AutoFixHigh,
        titleRes = R.string.fg_fixer_title,
        descRes = R.string.fg_fixer_desc,
        whereRes = R.string.fg_fixer_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.ContentCut,
        titleRes = R.string.fg_trimmer_title,
        descRes = R.string.fg_trimmer_desc,
        whereRes = R.string.fg_trimmer_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Folder,
        titleRes = R.string.fg_privacy_title,
        descRes = R.string.fg_privacy_desc,
        whereRes = R.string.fg_privacy_where
    ),
    FeatureGuideItem(
        icon = Icons.Filled.Laptop,
        titleRes = R.string.fg_desktop_title,
        descRes = R.string.fg_desktop_desc,
        whereRes = R.string.fg_desktop_where
    )
)

/**
 * One-time "discover the features" banner for the top of Home.
 * Hides itself for good after the user opens the guide or taps ×, and follows the
 * "Badges & Hints" toggle in Settings → Interface & Sections.
 */
@Composable
fun FeatureSpotlightBanner(
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
    hintId: String = FeatureHintIds.HOME_FEATURE_GUIDE,
    viewModel: FeatureHintsViewModel = hiltViewModel()
) {
    val seenHints by viewModel.seenHints.collectAsStateWithLifecycle()
    val showMicroTips by viewModel.showMicroTips.collectAsStateWithLifecycle()
    val visible = showMicroTips && hintId !in seenHints

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + expandVertically(tween(220)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(180)),
        modifier = modifier
    ) {
        Surface(
            onClick = {
                viewModel.dismiss(hintId)
                onOpenGuide()
            },
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("feature_guide_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.feature_guide_banner_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.feature_guide_banner_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = {
                        viewModel.dismiss(hintId)
                        onOpenGuide()
                    }
                ) {
                    Text(text = stringResource(R.string.feature_guide_banner_cta))
                }
                IconButton(
                    onClick = { viewModel.dismiss(hintId) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureGuideSheet(
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.feature_guide_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.feature_guide_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GUIDE_ITEMS.forEach { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(item.titleRes),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = stringResource(item.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                ) {
                                    Text(
                                        text = stringResource(item.whereRes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.close))
            }
        }
    }
}
