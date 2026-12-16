package com.yasinjahantigh.logarhythm

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yasinjahantigh.logarhythm.core.library.IncomingAudioHandler
import com.yasinjahantigh.logarhythm.playback.PlayerController
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * "Open with LogaRhythm" entry point. Shows a small dialog instead of the whole app, so the user
 * decides whether to play the file or keep a copy in the library.
 */
@AndroidEntryPoint
class IncomingAudioActivity : ComponentActivity() {

    @Inject
    lateinit var incomingAudioHandler: IncomingAudioHandler

    @Inject
    lateinit var playerController: PlayerController

    private var pendingImport: IncomingAudioHandler.OpenedAudio? = null

    private val writePermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val opened = pendingImport
        pendingImport = null
        if (granted && opened != null) {
            importAndFinish(opened)
        } else {
            toast(R.string.incoming_audio_permission_needed)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val uris = incomingUris(intent)

        setContent {
            MaterialTheme(
                colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            ) {
                var opened by remember { mutableStateOf<List<IncomingAudioHandler.OpenedAudio>>(emptyList()) }
                var failed by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    val result = incomingAudioHandler.inspectAll(uris)
                    if (result.isEmpty()) failed = true else opened = result
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(onClick = { finish() })
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        tonalElevation = 6.dp
                    ) {
                        // Swallow clicks so tapping the card does not dismiss it.
                        Column(
                            modifier = Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                        ) {
                            Column(modifier = Modifier.padding(20.dp)) {
                                Text(
                                    text = stringResource(R.string.incoming_audio_dialog_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                val current = opened.firstOrNull()
                                when {
                                    failed -> Text(
                                        text = stringResource(R.string.incoming_audio_cannot_play),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(top = 8.dp)
                                    )

                                    current == null -> Row(
                                        modifier = Modifier.padding(top = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                                        Text(
                                            text = stringResource(R.string.incoming_audio_preparing),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.padding(start = 10.dp)
                                        )
                                    }

                                    else -> {
                                        Row(
                                            modifier = Modifier.padding(top = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            com.yasinjahantigh.logarhythm.ui.components.ArtworkImage(
                                                uri = current.track.artworkUri,
                                                fallbackKey = current.track.title,
                                                modifier = Modifier
                                                    .padding(end = 14.dp)
                                                    .size(64.dp),
                                                contentDescription = current.track.title
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = current.track.title,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (opened.size > 1) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.incoming_audio_files_count,
                                                            opened.size
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                } else if (current.track.artist.isNotBlank()) {
                                                    Text(
                                                        text = current.track.artist,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val current = opened.firstOrNull()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { finish() }) {
                                    Text(stringResource(R.string.incoming_audio_cancel))
                                }
                                if (current != null) {
                                    if (opened.size == 1 && current.canAddToLibrary) {
                                        TextButton(onClick = {
                                            if (incomingAudioHandler.needsLegacyWritePermission()) {
                                                pendingImport = current
                                                writePermission.launch(
                                                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                                                )
                                            } else {
                                                importAndFinish(current)
                                            }
                                        }) {
                                            Text(stringResource(R.string.incoming_audio_add))
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            // The service may not be bound yet in this short-lived
                                            // dialog; queue the play behind a fresh connection.
                                            playerController.reconnectIfNeeded()
                                            playerController.play(opened.map { it.track })
                                            openLibrary()
                                            finish()
                                        },
                                        modifier = Modifier.padding(start = 4.dp)
                                    ) {
                                        Text(stringResource(R.string.incoming_audio_play))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun importAndFinish(opened: IncomingAudioHandler.OpenedAudio) {
        Toast.makeText(this, R.string.incoming_audio_importing, Toast.LENGTH_SHORT).show()
        // The handler owns an application-scoped coroutine, so the copy survives this activity
        // finishing immediately after the user taps the button.
        incomingAudioHandler.importInBackground(opened)
        openLibrary()
        finish()
    }

    /** Brings the player forward so the imported/playing track is visible where it belongs. */
    private fun openLibrary() {
        runCatching {
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                )
            )
        }
    }

    private fun toast(resId: Int) {
        Toast.makeText(this, resId, Toast.LENGTH_SHORT).show()
    }

    private fun incomingUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        if (intent.action == Intent.ACTION_VIEW) {
            return listOfNotNull(intent.data)
        }
        if (intent.action == Intent.ACTION_SEND) {
            return listOfNotNull(streamUri(intent))
        }
        if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            return streamUris(intent)
        }
        return emptyList()
    }

    @Suppress("DEPRECATION")
    private fun streamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    @Suppress("DEPRECATION")
    private fun streamUris(intent: Intent): List<Uri> {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        }
        return raw.orEmpty()
    }
}