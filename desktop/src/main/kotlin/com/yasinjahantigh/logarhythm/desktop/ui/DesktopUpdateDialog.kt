package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.yasinjahantigh.logarhythm.desktop.i18n.LocalDesktopStrings
import com.yasinjahantigh.logarhythm.desktop.update.DesktopAppRelease
import com.yasinjahantigh.logarhythm.desktop.update.DesktopUpdateState
import java.text.NumberFormat
import java.util.Locale

@Composable
fun DesktopUpdateDialogHost(
    state: DesktopUpdateState,
    installedVersion: String,
    isPersian: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        DesktopUpdateState.Hidden, DesktopUpdateState.Checking -> Unit
        is DesktopUpdateState.Available -> AvailableDialog(state.release, installedVersion, isPersian, onDownload, onDismiss)
        is DesktopUpdateState.Downloading -> DownloadingDialog(state, onDismiss)
        is DesktopUpdateState.Failed -> FailedDialog(onDownload, onDismiss)
    }
}

@Composable
private fun AvailableDialog(
    release: DesktopAppRelease,
    installedVersion: String,
    isPersian: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalDesktopStrings.current
    val cs = MaterialTheme.colorScheme
    val size = formatSizeBytes(release.fileSizeBytes)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow,
            border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
            shadowElevation = 16.dp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = strings.updateAvailableTitle(release.versionName),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Version transition banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "v$installedVersion",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = cs.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "v${release.versionName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary
                            )
                        }
                        Text(
                            text = if (release.downloads > 0) {
                                strings.updateMeta(size, formatCount(release.downloads.toInt(), isPersian))
                            } else size,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Changelog / release notes section
                val cleanedNotes = formatReleaseNotes(release.notes, preferPersian = isPersian)
                if (cleanedNotes.isNotBlank()) {
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.updateWhatsNewTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface
                            )
                        }

                        Spacer(Modifier.height(8.dp))

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow)
                        ) {
                            Text(
                                text = cleanedNotes,
                                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                                color = cs.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.updateDownloadInstall)
                    }
                    TextButton(onClick = onDismiss) {
                        Text(strings.updateLater)
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadingDialog(state: DesktopUpdateState.Downloading, onDismiss: () -> Unit) {
    val strings = LocalDesktopStrings.current
    val cs = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow,
            border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
            shadowElevation = 16.dp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = strings.updateDownloadingTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(16.dp))

                if (state.fraction >= 0f) {
                    LinearProgressIndicator(
                        progress = { state.fraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = strings.updateDownloadingPercent((state.fraction * 100).toInt()),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = strings.updateDownloadingWait,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(8.dp))

                Text(
                    text = strings.updateDownloadingHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )

                Spacer(Modifier.height(14.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.updateHide)
                }
            }
        }
    }
}

@Composable
private fun FailedDialog(onRetry: () -> Unit, onDismiss: () -> Unit) {
    val strings = LocalDesktopStrings.current
    val cs = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfaceContainerLow,
            border = androidx.compose.foundation.BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
            shadowElevation = 16.dp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = strings.updateFailedTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = strings.updateFailedBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )

                Spacer(Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(strings.updateRetry)
                    }
                    TextButton(onClick = onDismiss) {
                        Text(strings.updateClose)
                    }
                }
            }
        }
    }
}

private val HEADING_REGEX = Regex("""^#{1,3}\s+(.+)$""")

private fun classifySection(heading: String): String? {
    val normalized = heading.trim().lowercase()
    return when {
        "فارسی" in normalized || "تغییرات" in normalized || "persian" in normalized -> "fa"
        "what's new" in normalized || "whats new" in normalized || "english" in normalized ||
            "changelog" in normalized || "changes" in normalized -> "en"
        else -> null
    }
}

private fun isPromoOrMetaLine(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed == "---" ||
        trimmed.startsWith("**Full Changelog**") ||
        trimmed.startsWith("Full Changelog:") ||
        trimmed.startsWith("📥") ||
        trimmed.startsWith("☕") ||
        trimmed.startsWith("💬") ||
        trimmed.startsWith("📢") ||
        trimmed.startsWith("https://t.me/") ||
        trimmed.startsWith("https://daramet.com/") ||
        trimmed.startsWith("https://github.com/Yasinjahantigh/LogaRhythm-Android/releases")
}

/**
 * Formats GitHub release markdown text into clean bullet points for the in-app dialog.
 * When bilingual sections (e.g. `## What's New` and `## فارسی`) are present, picks the
 * section matching [preferPersian] while falling back gracefully for older single-language notes.
 */
internal fun formatReleaseNotes(raw: String, preferPersian: Boolean = false): String {
    val lines = raw.lines()
    val enLines = mutableListOf<String>()
    val faLines = mutableListOf<String>()
    val otherLines = mutableListOf<String>()
    var activeLang: String? = null

    for (rawLine in lines) {
        val trimmed = rawLine.trim()
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            activeLang = classifySection(headingMatch.groupValues[1])
            continue
        }
        when (activeLang) {
            "en" -> enLines += trimmed
            "fa" -> faLines += trimmed
            else -> otherLines += trimmed
        }
    }

    val chosen = when {
        enLines.isNotEmpty() && faLines.isNotEmpty() -> if (preferPersian) faLines else enLines
        faLines.isNotEmpty() -> faLines
        enLines.isNotEmpty() -> enLines
        else -> otherLines
    }

    return chosen
        .filter { it.isNotBlank() && !isPromoOrMetaLine(it) }
        .map { line ->
            val isBullet = line.startsWith("* ") || line.startsWith("- ") || line.startsWith("•")
            val text = when {
                line.startsWith("* ") || line.startsWith("- ") -> line.substring(2).trim()
                line.startsWith("•") -> line.removePrefix("•").trim()
                else -> line
            }
            val plain = text.replace("**", "")
            if (isBullet) "•  $plain" else plain
        }
        .joinToString("\n")
}

internal fun formatSizeBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.ROOT, "%.1f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.ROOT, "%.1f MB", bytes / mb)
        bytes >= kb -> String.format(Locale.ROOT, "%.0f KB", bytes / kb)
        else -> "$bytes B"
    }
}

internal fun formatCount(count: Int, isPersian: Boolean): String {
    val locale = if (isPersian) Locale("fa") else Locale.getDefault()
    return NumberFormat.getInstance(locale).format(count)
}
