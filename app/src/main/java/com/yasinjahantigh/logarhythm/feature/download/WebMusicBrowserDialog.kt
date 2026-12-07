package com.yasinjahantigh.logarhythm.feature.download

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Build
import android.webkit.DownloadListener
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.download.DirectWebDownloader
import org.json.JSONArray
import java.net.URLDecoder
import java.net.URLEncoder

data class DetectedWebAudioLink(
    val url: String,
    val label: String,
    val qualityBadge: String,
    val fileName: String = ""
)

/**
 * Full-screen in-app Google / Web Music Browser.
 * Lets users search Google right inside LogaRhythm, automatically sniffs direct audio links
 * (.mp3, .m4a, .flac, .ogg, .aac, .opus) on visited pages, and intercepts audio download clicks
 * directly into LogaRhythm's MediaStore download queue.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebMusicBrowserDialog(
    initialQuery: String,
    onEnqueueAudio: (url: String, suggestedTitle: String, pageTitle: String) -> Boolean,
    onOpenDownloadsTab: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    val startUrl = remember(initialQuery) {
        buildGoogleSearchUrl(initialQuery)
    }
    var addressText by remember(initialQuery) {
        mutableStateOf(
            if (initialQuery.isNotBlank()) initialQuery else "https://www.google.com"
        )
    }
    var currentPageTitle by remember { mutableStateOf("") }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var detectedLinks by remember { mutableStateOf<List<DetectedWebAudioLink>>(emptyList()) }
    var audioPanelExpanded by remember { mutableStateOf(false) }
    var queuedCount by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingConfirmLink by remember { mutableStateOf<DetectedWebAudioLink?>(null) }

    fun triggerAudioDownload(url: String, label: String, qualityBadge: String = "", fileName: String = "") {
        val resolvedName = fileName.ifBlank { extractAudioFileName(url) }
        pendingConfirmLink = DetectedWebAudioLink(
            url = url,
            label = label.ifBlank { resolvedName.substringBeforeLast('.').ifBlank { "Audio" } },
            qualityBadge = qualityBadge,
            fileName = resolvedName
        )
    }

    fun confirmPendingEnqueue(openDownloadsAfter: Boolean) {
        val target = pendingConfirmLink ?: return
        pendingConfirmLink = null
        val suggested = target.fileName.substringBeforeLast('.').takeIf { it.isNotBlank() } ?: target.label
        val ok = onEnqueueAudio(target.url, suggested, currentPageTitle)
        if (ok) {
            queuedCount++
            Toast.makeText(
                context,
                context.getString(R.string.web_browser_download_queued),
                Toast.LENGTH_SHORT
            ).show()
            if (openDownloadsAfter) {
                onOpenDownloadsTab()
                onDismiss()
            }
        }
    }

    fun navigateToInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return
        val target = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.contains('.') && !trimmed.contains(' ') -> "https://$trimmed"
            else -> buildGoogleSearchUrl(trimmed, appendMusicHint = false)
        }
        detectedLinks = emptyList()
        audioPanelExpanded = false
        webViewRef?.loadUrl(target)
        focusManager.clearFocus()
    }

    fun sniffPageAudio(view: WebView) {
        view.evaluateJavascript(AUDIO_SNIFFER_JS) { rawJson ->
            val parsed = parseSniffedAudioJson(rawJson)
            if (parsed.isNotEmpty()) {
                val merged = (detectedLinks + parsed).distinctBy { it.url }.take(16)
                detectedLinks = merged
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        BackHandler {
            val wv = webViewRef
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
            } else {
                onDismiss()
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("web_music_browser_dialog"),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Top Browser Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("web_browser_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close)
                        )
                    }
                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("web_browser_address_input"),
                        placeholder = { Text(stringResource(R.string.web_browser_search_hint), maxLines = 1) },
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { navigateToInput(addressText) })
                    )
                    IconButton(
                        onClick = { webViewRef?.goBack() },
                        enabled = canGoBack
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back)
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.goForward() },
                        enabled = canGoForward
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.web_browser_forward_cd)
                        )
                    }
                    IconButton(
                        onClick = { webViewRef?.reload() }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.web_browser_reload_cd)
                        )
                    }
                }

                // Quick Google music search helper chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val baseTerm = initialQuery.trim()
                    FilterChip(
                        selected = false,
                        onClick = {
                            val q = if (baseTerm.isNotBlank()) "دانلود آهنگ $baseTerm" else "دانلود آهنگ جدید"
                            addressText = q
                            navigateToInput(q)
                        },
                        label = { Text(stringResource(R.string.web_browser_chip_persian)) }
                    )
                    FilterChip(
                        selected = false,
                        onClick = {
                            val q = if (baseTerm.isNotBlank()) "$baseTerm mp3 download 320" else "download mp3 320"
                            addressText = q
                            navigateToInput(q)
                        },
                        label = { Text(stringResource(R.string.web_browser_chip_mp3_320)) }
                    )
                    if (queuedCount > 0) {
                        FilterChip(
                            selected = true,
                            onClick = {
                                onDismiss()
                                onOpenDownloadsTab()
                            },
                            label = { Text(stringResource(R.string.web_browser_view_downloads, queuedCount)) },
                            modifier = Modifier.testTag("web_browser_open_downloads")
                        )
                    }
                }

                if (loadProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                    )
                }

                // Hardened WebView Container
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                webViewRef = this
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    settings.safeBrowsingEnabled = true
                                }
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false

                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        loadProgress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        if (!title.isNullOrBlank()) currentPageTitle = title
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                        if (!url.isNullOrBlank()) addressText = url
                                        detectedLinks = emptyList()
                                        audioPanelExpanded = false
                                        canGoBack = view?.canGoBack() == true
                                        canGoForward = view?.canGoForward() == true
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!url.isNullOrBlank()) addressText = url
                                        canGoBack = view?.canGoBack() == true
                                        canGoForward = view?.canGoForward() == true
                                        if (view != null) sniffPageAudio(view)
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): Boolean {
                                        val targetUrl = request?.url?.toString().orEmpty()
                                        val lower = targetUrl.lowercase()
                                        // Allow strictly http/https navigation; block file/javascript/intent/content schemes
                                        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
                                            return true
                                        }
                                        // Intercept direct audio links into LogaRhythm's downloader
                                        if (DirectWebDownloader.isAudioUrl(targetUrl)) {
                                            val guess = URLUtil.guessFileName(targetUrl, null, "audio/mpeg")
                                            triggerAudioDownload(targetUrl, guess)
                                            return true
                                        }
                                        return false
                                    }
                                }

                                setDownloadListener(
                                    DownloadListener { url, _, contentDisposition, mimeType, _ ->
                                        val isAudioMime = mimeType.orEmpty().startsWith("audio/", ignoreCase = true) ||
                                            mimeType.orEmpty().equals("application/octet-stream", ignoreCase = true)
                                        if (DirectWebDownloader.isAudioUrl(url) || isAudioMime) {
                                            val guessed = URLUtil.guessFileName(url, contentDisposition, mimeType)
                                            triggerAudioDownload(url, guessed)
                                        } else {
                                            Toast.makeText(
                                                ctx,
                                                ctx.getString(R.string.web_browser_not_audio_file),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )

                                loadUrl(startUrl)
                            }
                        }
                    )

                    // Floating Detected Audio Links Drawer
                    androidx.compose.animation.AnimatedVisibility(
                        visible = detectedLinks.isNotEmpty(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            tonalElevation = 6.dp,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("web_browser_detected_audio_card")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { audioPanelExpanded = !audioPanelExpanded },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AudioFile,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = stringResource(R.string.web_browser_audio_found, detectedLinks.size),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (detectedLinks.size == 1) {
                                        val first = detectedLinks.first()
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = first.fileName.ifBlank { first.label },
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Button(
                                            onClick = { triggerAudioDownload(first.url, first.label, first.qualityBadge, first.fileName) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 40.dp)
                                                .testTag("web_browser_quick_download_btn")
                                        ) {
                                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(stringResource(R.string.sync_download))
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (audioPanelExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                            contentDescription = null
                                        )
                                    }
                                }

                                if (detectedLinks.size > 1 && audioPanelExpanded) {
                                    Spacer(Modifier.height(8.dp))
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 220.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        items(detectedLinks, key = { it.url }) { link ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { triggerAudioDownload(link.url, link.label, link.qualityBadge, link.fileName) }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        val displayName = link.fileName.ifBlank { link.label }
                                                        Text(
                                                            text = displayName,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            if (link.qualityBadge.isNotBlank()) {
                                                                Text(
                                                                    text = link.qualityBadge,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.primary
                                                                )
                                                            }
                                                            if (link.label.isNotBlank() && !link.label.equals(displayName, ignoreCase = true)) {
                                                                Text(
                                                                    text = link.label,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis
                                                                )
                                                            }
                                                        }
                                                    }
                                                    TextButton(onClick = { triggerAudioDownload(link.url, link.label, link.qualityBadge, link.fileName) }) {
                                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(stringResource(R.string.sync_download))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else if (detectedLinks.size > 1) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        detectedLinks.take(4).forEach { link ->
                                            Button(
                                                onClick = { triggerAudioDownload(link.url, link.label, link.qualityBadge, link.fileName) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                                            ) {
                                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(4.dp))
                                                val shortFile = link.fileName.substringBeforeLast('.').ifBlank { link.label }.take(20)
                                                val chipText = if (link.qualityBadge.isNotBlank()) "$shortFile · ${link.qualityBadge}" else shortFile
                                                Text(
                                                    text = chipText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingConfirmLink?.let { candidate ->
        AlertDialog(
            onDismissRequest = { pendingConfirmLink = null },
            title = { Text(stringResource(R.string.web_browser_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = candidate.fileName.ifBlank { candidate.label },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.web_browser_confirm_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { confirmPendingEnqueue(openDownloadsAfter = true) }) {
                    Text(stringResource(R.string.web_browser_confirm_go_downloads))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingConfirmLink = null }) {
                        Text(stringResource(R.string.btn_cancel))
                    }
                    OutlinedButton(onClick = { confirmPendingEnqueue(openDownloadsAfter = false) }) {
                        Text(stringResource(R.string.web_browser_confirm_stay))
                    }
                }
            }
        )
    }
}

private fun buildGoogleSearchUrl(query: String, appendMusicHint: Boolean = true): String {
    val clean = query.trim()
    if (clean.isBlank()) return "https://www.google.com"
    val hasPersian = clean.any { it in '\u0600'..'\u06FF' }
    val finalQuery = if (!appendMusicHint) {
        clean
    } else if (hasPersian) {
        if (clean.contains("دانلود")) clean else "دانلود آهنگ $clean"
    } else {
        if (clean.contains("mp3", ignoreCase = true) || clean.contains("download", ignoreCase = true)) {
            clean
        } else {
            "$clean mp3 download"
        }
    }
    return "https://www.google.com/search?q=${URLEncoder.encode(finalQuery, "UTF-8")}"
}

private const val AUDIO_SNIFFER_JS = """
(function() {
  try {
    var out = [];
    var seen = {};
    var extRe = /\.(mp3|m4a|flac|ogg|aac|opus|wav)(\?|#|$)/i;
    function add(u, text) {
      if (!u || typeof u !== 'string') return;
      if (!/^https?:\/\//i.test(u)) return;
      if (!extRe.test(u)) return;
      if (seen[u]) return;
      seen[u] = true;
      out.push({ url: u, text: (text || '').trim().slice(0, 80) });
    }
    var links = document.querySelectorAll('a[href]');
    for (var i = 0; i < links.length && out.length < 20; i++) {
      add(links[i].href, links[i].innerText || links[i].getAttribute('title') || '');
    }
    var medias = document.querySelectorAll('audio[src], audio source[src]');
    for (var j = 0; j < medias.length && out.length < 20; j++) {
      add(medias[j].src, document.title || '');
    }
    return JSON.stringify(out);
  } catch (e) {
    return '[]';
  }
})();
"""

internal fun extractAudioFileName(url: String): String {
    val rawSegment = url.substringBefore('#').substringBefore('?').substringAfterLast('/')
    val decoded = runCatching { URLDecoder.decode(rawSegment, "UTF-8") }.getOrDefault(rawSegment)
    return decoded.replace('+', ' ').trim()
}

internal fun parseSniffedAudioJson(rawEvalResult: String?): List<DetectedWebAudioLink> {
    if (rawEvalResult.isNullOrBlank() || rawEvalResult == "null") return emptyList()
    // WebView.evaluateJavascript wraps returned JS string in double quotes with escaped characters
    val unquoted = if (rawEvalResult.startsWith("\"") && rawEvalResult.endsWith("\"")) {
        runCatching { org.json.JSONTokener(rawEvalResult).nextValue() as? String }.getOrNull() ?: return emptyList()
    } else {
        rawEvalResult
    }
    return runCatching {
        val arr = JSONArray(unquoted)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (!DirectWebDownloader.isAudioUrl(url)) continue
                val text = obj.optString("text").trim()
                val fileName = extractAudioFileName(url)
                val lowerAll = "$url $text $fileName".lowercase()
                val qualityBadge = when {
                    lowerAll.contains("flac") -> "FLAC"
                    lowerAll.contains("320") -> "320 kbps"
                    lowerAll.contains("256") -> "256 kbps"
                    lowerAll.contains("192") -> "192 kbps"
                    lowerAll.contains("128") -> "128 kbps"
                    lowerAll.contains(".m4a") -> "M4A"
                    else -> "MP3"
                }
                val fileFallback = fileName.substringBeforeLast('.').trim()
                val label = text.ifBlank { fileFallback.ifBlank { "Audio" } }
                add(DetectedWebAudioLink(url = url, label = label, qualityBadge = qualityBadge, fileName = fileName))
            }
        }
    }.getOrDefault(emptyList())
}
