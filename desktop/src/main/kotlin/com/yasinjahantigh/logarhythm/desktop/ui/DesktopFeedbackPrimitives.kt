package com.yasinjahantigh.logarhythm.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopRadii
import com.yasinjahantigh.logarhythm.desktop.theme.DesktopSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopTooltip(
    text: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    if (text.isBlank()) {
        content()
        return
    }
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            PlainTooltip {
                Text(text, style = MaterialTheme.typography.labelSmall)
            }
        },
        state = rememberTooltipState(),
        modifier = modifier,
        content = content
    )
}

@Composable
fun DesktopTooltipIconButton(
    tooltip: String,
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconSize: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(contentColor = tint)
) {
    DesktopTooltip(text = tooltip) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            colors = colors,
            modifier = modifier
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription ?: tooltip,
                tint = if (enabled) tint else tint.copy(alpha = 0.38f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun DesktopEmptyStateCard(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    primaryActionLabel: String? = null,
    primaryActionIcon: ImageVector? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    secondaryActionIcon: ImageVector? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    Box(
        modifier = modifier.fillMaxSize().padding(DesktopSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = DesktopRadii.panel,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f)),
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(DesktopSpacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesktopSpacing.md)
            ) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (primaryActionLabel != null && onPrimaryAction != null) {
                    Spacer(Modifier.height(DesktopSpacing.xxs))
                    Row(horizontalArrangement = Arrangement.spacedBy(DesktopSpacing.md)) {
                        Button(onClick = onPrimaryAction) {
                            if (primaryActionIcon != null) {
                                Icon(primaryActionIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(DesktopSpacing.sm))
                            }
                            Text(primaryActionLabel)
                        }
                        if (secondaryActionLabel != null && onSecondaryAction != null) {
                            androidx.compose.material3.FilledTonalButton(onClick = onSecondaryAction) {
                                if (secondaryActionIcon != null) {
                                    Icon(secondaryActionIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(DesktopSpacing.sm))
                                }
                                Text(secondaryActionLabel)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DesktopConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    isDestructive: Boolean = true
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = { Text(message, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm()
                    onDismiss()
                },
                colors = if (isDestructive) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel)
            }
        }
    )
}
