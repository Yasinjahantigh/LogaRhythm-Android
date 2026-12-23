package com.yasinjahantigh.logarhythm.feature.inbox

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.analytics.InboxBroadcast
import com.yasinjahantigh.logarhythm.data.analytics.InboxMessage
import com.yasinjahantigh.logarhythm.data.analytics.InboxThread
import com.yasinjahantigh.logarhythm.ui.designsystem.LocalPlaybackBottomPadding
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    onNavigateBack: () -> Unit,
    viewModel: InboxViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val bottomPadding = LocalPlaybackBottomPadding.current
    val context = LocalContext.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.inbox_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (state.snapshot.anonHandle.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.inbox_anon_handle, state.snapshot.anonHandle),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::refresh, enabled = !state.loading) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null
                        )
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.loading && state.snapshot.broadcasts.isEmpty() && state.snapshot.threads.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = bottomPadding + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.error != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(R.string.inbox_offline_error),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedButton(onClick = viewModel::refresh) {
                                        Text(stringResource(R.string.inbox_retry))
                                    }
                                }
                            }
                        }
                    }

                    // Privacy / anonymous handle banner
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.inbox_privacy_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }

                    // Broadcasts & polls
                    if (state.snapshot.broadcasts.isNotEmpty()) {
                        item {
                            SectionHeader(text = stringResource(R.string.inbox_section_broadcasts))
                        }
                        items(state.snapshot.broadcasts, key = { "bc_${it.id}" }) { b ->
                            BroadcastCard(
                                item = b,
                                sending = state.sendingKey == "broadcast:${b.id}",
                                onVote = { idx -> viewModel.vote(b.id, idx) },
                                onReply = { text -> viewModel.sendReply("broadcast", b.id.toString(), text) },
                                onOpenUrl = { url ->
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            )
                        }
                    }

                    // Direct admin messages
                    if (state.snapshot.directMessages.isNotEmpty()) {
                        item {
                            SectionHeader(text = stringResource(R.string.inbox_section_direct))
                        }
                        item(key = "direct_thread") {
                            DirectMessagesCard(
                                messages = state.snapshot.directMessages,
                                sending = state.sendingKey == "direct:self",
                                onReply = { text -> viewModel.sendReply("direct", "self", text) }
                            )
                        }
                    }

                    // User's own bug report & suggestion threads
                    if (state.snapshot.threads.isNotEmpty()) {
                        item {
                            SectionHeader(text = stringResource(R.string.inbox_section_reports))
                        }
                        items(state.snapshot.threads, key = { "th_${it.kind}_${it.id}" }) { th ->
                            ReportThreadCard(
                                thread = th,
                                sending = state.sendingKey == "${th.kind}:${th.id}",
                                onReply = { text -> viewModel.sendReply(th.kind, th.id.toString(), text) }
                            )
                        }
                    }

                    if (state.snapshot.broadcasts.isEmpty() &&
                        state.snapshot.threads.isEmpty() &&
                        state.snapshot.directMessages.isEmpty() &&
                        state.error == null
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Forum,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = stringResource(R.string.inbox_empty),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp)
    )
}

@Composable
private fun BroadcastCard(
    item: InboxBroadcast,
    sending: Boolean,
    onVote: (Int) -> Unit,
    onReply: (String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var replyOpen by remember(item.id) { mutableStateOf(item.replies.isNotEmpty()) }
    var draft by remember(item.id) { mutableStateOf("") }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        border = if (item.pinned) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (item.pinned) Icons.Filled.PushPin else Icons.Filled.Campaign,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatShortDate(item.createdMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = item.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
            )

            // Quick Poll
            if (item.pollOptions.size >= 2) {
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.pollOptions.forEachIndexed { idx, opt ->
                        val count = item.pollCounts.getOrNull(idx) ?: 0
                        val ratio = if (item.totalVotes > 0) count.toFloat() / item.totalVotes else 0f
                        val animatedRatio by animateFloatAsState(targetValue = ratio, label = "poll")
                        val selected = item.myVote == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onVote(idx) }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Filled.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = opt,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (item.myVote != null || item.totalVotes > 0) {
                                        Text(
                                            text = "${(ratio * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (item.myVote != null) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { animatedRatio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(99.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (item.ctaLabel.isNotBlank() && item.ctaUrl.startsWith("http")) {
                Spacer(Modifier.height(12.dp))
                Button(onClick = { onOpenUrl(item.ctaUrl) }) {
                    Text(item.ctaLabel)
                }
            }

            if (item.replies.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                ConversationBubbles(item.replies)
            }

            if (item.allowReply) {
                Spacer(Modifier.height(10.dp))
                if (!replyOpen) {
                    OutlinedButton(onClick = { replyOpen = true }) {
                        Text(stringResource(R.string.inbox_reply_button))
                    }
                } else {
                    ReplyComposer(
                        value = draft,
                        onValueChange = { draft = it },
                        sending = sending,
                        onSend = {
                            onReply(draft)
                            draft = ""
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectMessagesCard(
    messages: List<InboxMessage>,
    sending: Boolean,
    onReply: (String) -> Unit
) {
    var draft by remember { mutableStateOf("") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ConversationBubbles(messages)
            Spacer(Modifier.height(10.dp))
            ReplyComposer(
                value = draft,
                onValueChange = { draft = it },
                sending = sending,
                onSend = {
                    onReply(draft)
                    draft = ""
                }
            )
        }
    }
}

@Composable
private fun ReportThreadCard(
    thread: InboxThread,
    sending: Boolean,
    onReply: (String) -> Unit
) {
    var replyOpen by remember(thread.id) { mutableStateOf(thread.messages.isNotEmpty()) }
    var draft by remember(thread.id) { mutableStateOf("") }
    val statusColor = when (thread.status) {
        "fixed" -> MaterialTheme.colorScheme.tertiary
        "investigating" -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "${if (thread.kind == "feedback") "💡" else "🐞"} ${thread.category}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = statusColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = thread.status,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = thread.body,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            if (thread.messages.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                ConversationBubbles(thread.messages)
            }
            Spacer(Modifier.height(10.dp))
            if (!replyOpen) {
                OutlinedButton(onClick = { replyOpen = true }) {
                    Text(stringResource(R.string.inbox_reply_button))
                }
            } else {
                ReplyComposer(
                    value = draft,
                    onValueChange = { draft = it },
                    sending = sending,
                    onSend = {
                        onReply(draft)
                        draft = ""
                    }
                )
            }
        }
    }
}

@Composable
private fun ConversationBubbles(messages: List<InboxMessage>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        messages.forEach { msg ->
            val isAdmin = msg.sender == "admin"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (isAdmin) Arrangement.Start else Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isAdmin) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column {
                        if (isAdmin) {
                            Text(
                                text = stringResource(R.string.inbox_admin_label),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = msg.body,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isAdmin) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatShortDate(msg.createdMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyComposer(
    value: String,
    onValueChange: (String) -> Unit,
    sending: Boolean,
    onSend: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = { Text(stringResource(R.string.inbox_reply_hint)) },
            singleLine = false,
            maxLines = 3,
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(14.dp)
        )
        IconButton(
            onClick = onSend,
            enabled = !sending && value.isNotBlank()
        ) {
            if (sending) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.inbox_send)
                )
            }
        }
    }
}

private fun formatShortDate(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ms))
    }.getOrDefault("")
}
