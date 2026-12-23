package com.yasinjahantigh.logarhythm.feature.download

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.domain.download.DownloadErrorClassifier
import com.yasinjahantigh.logarhythm.domain.model.DownloadErrorKind
import com.yasinjahantigh.logarhythm.domain.model.DownloadItem
import com.yasinjahantigh.logarhythm.domain.model.DownloadSource
import com.yasinjahantigh.logarhythm.domain.model.DownloadStatus

@Composable
fun downloadStatusLabel(item: DownloadItem): String = when {
    item.status == DownloadStatus.QUEUED -> stringResource(R.string.download_status_queued)
    item.status == DownloadStatus.DOWNLOADING -> stringResource(R.string.download_status_downloading, item.progress)
    item.status == DownloadStatus.SAVING -> stringResource(R.string.download_status_saving)
    item.status == DownloadStatus.SAVED -> stringResource(R.string.download_status_saved)
    item.status == DownloadStatus.FAILED -> stringResource(R.string.download_status_failed)
    item.status == DownloadStatus.CANCELLED -> stringResource(R.string.download_status_cancelled)
    else -> stringResource(R.string.download_status_queued)
}

@Composable
fun downloadErrorText(item: DownloadItem): String = when (item.errorKind) {
    DownloadErrorKind.STORAGE -> stringResource(R.string.download_error_storage)
    DownloadErrorKind.CANCELLED -> stringResource(R.string.download_status_cancelled)
    DownloadErrorKind.NETWORK -> stringResource(R.string.download_error_network_message)
    DownloadErrorKind.RUNTIME -> stringResource(R.string.download_error_runtime)
    DownloadErrorKind.UPDATE -> if (DownloadErrorClassifier.isBotOrSignInError(item.errorMessage)) {
        stringResource(R.string.download_error_bot_check)
    } else {
        stringResource(R.string.download_error_update)
    }
    DownloadErrorKind.CONTENT -> {
        val msg = item.errorMessage.orEmpty().lowercase()
        when {
            msg.contains("did not match") || msg.contains("mismatch") ->
                stringResource(R.string.download_error_mismatch)
            msg.contains("could not find") || msg.contains("no verified") ||
                msg.contains("not available") || msg.contains("no matching") ->
                stringResource(R.string.download_error_not_found)
            else -> stringResource(R.string.download_error_content)
        }
    }
    DownloadErrorKind.UNKNOWN, null -> stringResource(R.string.download_error_content)
}

@StringRes
fun downloadSourceLabelRes(source: DownloadSource): Int = when (source) {
    DownloadSource.RADIOJAVAN -> R.string.download_source_radiojavan
    DownloadSource.PERSIAN_WEB -> R.string.download_source_persian_web
    DownloadSource.DEEZER -> R.string.download_source_deezer
    DownloadSource.ITUNES -> R.string.download_source_itunes
    DownloadSource.SAAVN -> R.string.download_source_saavn
    DownloadSource.YOUTUBE -> R.string.download_source_youtube
    DownloadSource.SOUNDCLOUD -> R.string.download_source_soundcloud
    DownloadSource.BANDCAMP -> R.string.download_source_bandcamp
    DownloadSource.WEB_DIRECT -> R.string.download_source_web
}
