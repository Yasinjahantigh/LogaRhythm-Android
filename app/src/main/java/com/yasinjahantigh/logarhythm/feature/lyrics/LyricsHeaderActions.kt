package com.yasinjahantigh.logarhythm.feature.lyrics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FormatLineSpacing
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.R

/**
 * Lyrics header actions bar extracted from LyricsView.kt.
 * Shows source badge, translate menu, floating mode, share, candidates search,
 * delete, and more options dropdown.
 */
@Composable
fun LyricsHeaderActions(
    lyrics: com.yasinjahantigh.logarhythm.domain.model.Lyrics?,
    isFloatingModeActive: Boolean,
    onToggleFloatingMode: (() -> Unit)?,
    translateLang: String,
    isTranslating: Boolean,
    showTranslateMenu: Boolean,
    setShowTranslateMenu: (Boolean) -> Unit,
    showLyricCardDialog: Boolean,
    setShowLyricCardDialog: (Boolean) -> Unit,
    showDeleteConfirmDialog: Boolean,
    setShowDeleteConfirmDialog: (Boolean) -> Unit,
    trackForLyricsDeletion: com.yasinjahantigh.logarhythm.domain.model.Track?,
    setTrackForLyricsDeletion: (com.yasinjahantigh.logarhythm.domain.model.Track?) -> Unit,
    showLyricsMenu: Boolean,
    setShowLyricsMenu: (Boolean) -> Unit,
    onTranslateOff: () -> Unit,
    onTranslateLanguage: (String) -> Unit,
    onFloatingModeClick: () -> Unit,
    onShareCard: () -> Unit,
    onSearchCandidates: () -> Unit,
    onDeleteLyrics: () -> Unit,
    onImportLyrics: () -> Unit,
    onExportLyrics: (String) -> Unit,
    onSearchGoogle: () -> Unit,
    onLineSpacing: () -> Unit,
    onOffset: () -> Unit,
    onTapToSync: () -> Unit,
    onOpenLrcEditor: () -> Unit,
    isLyricsSyncRunning: Boolean = false,
    isLyricsSyncAvailable: Boolean = true,
    onSyncLyrics: () -> Unit = {},
    onGenerateLyrics: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var localShowTranslateMenu by remember { mutableStateOf(showTranslateMenu) }
    var localShowLyricsMenu by remember { mutableStateOf(showLyricsMenu) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (lyrics != null) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = if (lyrics.isSynced) androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer else androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = stringResource(if (lyrics.isSynced) R.string.lyrics_synced_badge else R.string.lyrics_plain_badge),
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (lyrics.isSynced) androidx.compose.material3.MaterialTheme.colorScheme.onPrimaryContainer else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                val lyricsSource = lyrics.source.orEmpty()
                val sourceLabel = when {
                    lyricsSource == "embedded" -> stringResource(R.string.lyrics_source_embedded)
                    lyricsSource == "companion" -> stringResource(R.string.lyrics_source_companion)
                    lyricsSource == "user_manual" -> stringResource(R.string.lyrics_source_manual)
                    lyricsSource == "imported_file" -> stringResource(R.string.lyrics_source_imported)
                    lyricsSource == "user_clipboard" -> stringResource(R.string.lyrics_source_clipboard)
                    lyricsSource == "community" -> stringResource(R.string.lyrics_source_community)
                    lyricsSource.startsWith("manual") -> stringResource(R.string.lyrics_source_manual)
                    lyricsSource == "lrclib" -> stringResource(R.string.lyrics_source_online, stringResource(R.string.lyrics_provider_lrclib))
                    lyricsSource == "netease" -> stringResource(R.string.lyrics_source_online, stringResource(R.string.lyrics_provider_netease))
                    lyricsSource == "kugou" -> stringResource(R.string.lyrics_source_online, stringResource(R.string.lyrics_provider_kugou))
                    lyricsSource == "lyrics_ovh" -> stringResource(R.string.lyrics_source_online, stringResource(R.string.lyrics_provider_lyrics_ovh))
                    lyricsSource == "genius" -> stringResource(R.string.lyrics_source_online, stringResource(R.string.lyrics_provider_genius))
                    lyricsSource == "custom" -> stringResource(R.string.lyrics_source_online, stringResource(R.string.lyrics_provider_custom))
                    else -> stringResource(R.string.lyrics_source_cached)
                }

                Text(
                    text = sourceLabel,
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("lyrics_source_badge")
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                IconButton(
                    onClick = { localShowTranslateMenu = true },
                    modifier = Modifier.size(36.dp).testTag("lyrics_translate_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Translate,
                        contentDescription = stringResource(R.string.lyrics_translate_action),
                        modifier = Modifier.size(20.dp),
                        tint = if (translateLang.isNotBlank()) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = localShowTranslateMenu,
                    onDismissRequest = { localShowTranslateMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_translate_off)) },
                        trailingIcon = if (translateLang.isBlank()) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else null,
                        onClick = {
                            localShowTranslateMenu = false
                            onTranslateOff()
                        },
                        modifier = Modifier.testTag("lyrics_translate_option_off")
                    )
                    val translateOptions = listOf(
                        "fa" to R.string.lyrics_translate_lang_fa,
                        "en" to R.string.lyrics_translate_lang_en,
                        "ar" to R.string.lyrics_translate_lang_ar,
                        "tr" to R.string.lyrics_translate_lang_tr,
                        "es" to R.string.lyrics_translate_lang_es,
                        "fr" to R.string.lyrics_translate_lang_fr,
                        "de" to R.string.lyrics_translate_lang_de,
                        "ru" to R.string.lyrics_translate_lang_ru
                    )
                    translateOptions.forEach { (code, labelRes) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(labelRes)) },
                            trailingIcon = if (translateLang == code) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null,
                            onClick = {
                                localShowTranslateMenu = false
                                onTranslateLanguage(code)
                            },
                            modifier = Modifier.testTag("lyrics_translate_option_$code")
                        )
                    }
                }
            }

            if (onToggleFloatingMode != null) {
                IconButton(
                    onClick = onFloatingModeClick,
                    modifier = Modifier.size(36.dp).testTag("lyrics_floating_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureInPictureAlt,
                        contentDescription = stringResource(R.string.floating_lyrics_action),
                        modifier = Modifier.size(20.dp),
                        tint = if (isFloatingModeActive) androidx.compose.material3.MaterialTheme.colorScheme.primary else androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onShareCard,
                modifier = Modifier.size(36.dp).testTag("lyrics_top_share_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.lyrics_share_card_title),
                    modifier = Modifier.size(20.dp),
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onSearchCandidates,
                modifier = Modifier.size(36.dp).testTag("lyrics_candidates_search_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ManageSearch,
                    contentDescription = stringResource(R.string.lyrics_search_candidates_btn),
                    modifier = Modifier.size(20.dp),
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = onDeleteLyrics,
                modifier = Modifier.size(36.dp).testTag("lyrics_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.action_delete_lyrics),
                    modifier = Modifier.size(20.dp),
                    tint = androidx.compose.material3.MaterialTheme.colorScheme.error
                )
            }

            Box {
                IconButton(
                    onClick = { localShowLyricsMenu = true },
                    modifier = Modifier.size(36.dp).testTag("lyrics_more_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.player_more_options),
                        modifier = Modifier.size(20.dp),
                        tint = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = localShowLyricsMenu,
                    onDismissRequest = { localShowLyricsMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_edit_action)) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            // setManualEditOpen is handled by caller
                        },
                        modifier = Modifier.testTag("lyrics_manual_edit_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.cd_import_lrc)) },
                        leadingIcon = { Icon(Icons.Default.FileUpload, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onImportLyrics()
                        },
                        modifier = Modifier.testTag("lyrics_import_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_export_lrc)) },
                        leadingIcon = { Icon(Icons.Default.SaveAlt, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onExportLyrics("track.lrc")
                        },
                        modifier = Modifier.testTag("lyrics_export_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_search_lyrics_google)) },
                        leadingIcon = { Icon(Icons.Default.OpenInBrowser, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onSearchGoogle()
                        },
                        modifier = Modifier.testTag("lyrics_google_search_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_line_spacing_action)) },
                        leadingIcon = { Icon(Icons.Default.FormatLineSpacing, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onLineSpacing()
                        },
                        modifier = Modifier.testTag("lyrics_line_spacing_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_offset_action)) },
                        leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onOffset()
                        },
                        modifier = Modifier.testTag("lyrics_offset_button")
                    )
                    if (lyrics?.isSynced == true) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.lyrics_tap_to_sync)) },
                            leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null) },
                            onClick = {
                                localShowLyricsMenu = false
                                onTapToSync()
                            },
                            modifier = Modifier.testTag("lyrics_tap_to_sync_button")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_lrc_editor_title)) },
                        leadingIcon = { Icon(Icons.Default.Timer, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onOpenLrcEditor()
                        },
                        modifier = Modifier.testTag("lyrics_lrc_editor_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_sync_action)) },
                        leadingIcon = {
                            if (isLyricsSyncRunning) {
                                CircularProgressIndicator(
                                    progress = { 0f },
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                            }
                        },
                        enabled = !isLyricsSyncRunning && isLyricsSyncAvailable,
                        onClick = {
                            localShowLyricsMenu = false
                            onSyncLyrics()
                        },
                        modifier = Modifier.testTag("lyrics_sync_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_generate_action)) },
                        leadingIcon = { Icon(Icons.Default.GraphicEq, contentDescription = null) },
                        enabled = !isLyricsSyncRunning && isLyricsSyncAvailable,
                        onClick = {
                            localShowLyricsMenu = false
                            onGenerateLyrics()
                        },
                        modifier = Modifier.testTag("lyrics_generate_button")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.lyrics_share_card_title)) },
                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                        onClick = {
                            localShowLyricsMenu = false
                            onShareCard()
                        },
                        modifier = Modifier.testTag("lyrics_share_card_button")
                    )
                }
            }
        }
    }

    // Translate status chip
    if (isTranslating || translateLang.isNotBlank()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = androidx.compose.foundation.shape.CircleShape,
                color = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                onClick = onTranslateOff,
                modifier = Modifier.testTag("lyrics_translate_status_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isTranslating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(12.dp),
                            strokeWidth = 1.8.dp,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = stringResource(R.string.lyrics_translating),
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    } else {
                        Text(
                            text = stringResource(
                                R.string.lyrics_translate_badge,
                                translateLang.uppercase(java.util.Locale.US)
                            ),
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.lyrics_translate_off),
                            modifier = Modifier.size(14.dp),
                            tint = androidx.compose.material3.MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }
    }
}
