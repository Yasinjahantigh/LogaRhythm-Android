package com.yasinjahantigh.logarhythm.desktop.reco

import com.yasinjahantigh.logarhythm.desktop.data.DesktopDatabase
import com.yasinjahantigh.logarhythm.desktop.data.DesktopSettingsStore
import com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient
import com.yasinjahantigh.logarhythm.domain.reco.RecoResult
import com.yasinjahantigh.logarhythm.domain.reco.RecoSessionCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * Desktop counterpart of the Android participation manager: anonymous opt-in, local outbox and a
 * periodic flush that never touches Sync. Consent is off by default and stored with its copy version.
 */
class DesktopRecoManager(
    private val database: DesktopDatabase,
    private val settingsStore: DesktopSettingsStore,
    private val api: RecoApiClient,
    private val scope: CoroutineScope
) {
    enum class UploadOutcome { DONE, RETRY }

    fun start() {
        scope.launch(Dispatchers.IO) {
            val initial = settingsStore.current
            if (initial.recoContributionEnabled && initial.recoConsentAtMs <= 0L) {
                settingsStore.update {
                    it.copy(
                        recoConsentAtMs = System.currentTimeMillis(),
                        recoConsentVersion = RecoSessionCodec.CONSENT_VERSION
                    )
                }
            }
            delay(INITIAL_DELAY_MS)
            while (isActive) {
                runCatching { uploadPending() }
                delay(UPLOAD_INTERVAL_MS)
            }
        }
    }

    suspend fun setEnabled(enabled: Boolean) {
        settingsStore.update {
            it.copy(
                recoContributionEnabled = enabled,
                recoConsentVersion = RecoSessionCodec.CONSENT_VERSION,
                recoConsentAtMs = if (enabled) System.currentTimeMillis() else it.recoConsentAtMs
            )
        }
        if (!enabled) {
            database.deletePendingPlaySessions()
            val token = settingsStore.current.recoContributorToken
            if (!token.isNullOrBlank()) {
                runCatching { api.optOut(baseUrl(), token) }
            }
        }
    }

    suspend fun uploadPending(): UploadOutcome = withContext(Dispatchers.IO) {
        val settings = settingsStore.current
        if (!settings.recoContributionEnabled) return@withContext UploadOutcome.DONE
        val consentAt = settings.recoConsentAtMs
        if (consentAt <= 0L) return@withContext UploadOutcome.DONE

        val token = ensureToken() ?: return@withContext UploadOutcome.RETRY
        val pending = database.pendingPlaySessions(consentAt, RecoApiClient.MAX_BATCH)
        if (pending.isEmpty()) return@withContext UploadOutcome.DONE

        return@withContext when (val result = api.contribute(baseUrl(), token, pending)) {
            is RecoResult.Success -> {
                database.markPlaySessionsUploaded(pending.map { it.eventId })
                settingsStore.update { it.copy(recoLastUploadAtMs = System.currentTimeMillis()) }
                database.pruneUploadedPlaySessions(
                    System.currentTimeMillis() - TimeUnit.DAYS.toMillis(UPLOADED_RETENTION_DAYS)
                )
                UploadOutcome.DONE
            }

            is RecoResult.Failure -> {
                if (result.message.contains("unauthorized", ignoreCase = true)) {
                    settingsStore.update { it.copy(recoContributorToken = null) }
                    UploadOutcome.RETRY
                } else if (result.retryable) {
                    UploadOutcome.RETRY
                } else {
                    UploadOutcome.DONE
                }
            }
        }
    }

    private suspend fun ensureToken(): String? {
        val existing = settingsStore.current.recoContributorToken
        if (!existing.isNullOrBlank()) return existing
        return when (val result = api.enroll(baseUrl(), PLATFORM)) {
            is RecoResult.Success -> {
                settingsStore.update { it.copy(recoContributorToken = result.value.contributorToken) }
                result.value.contributorToken
            }

            is RecoResult.Failure -> null
        }
    }

    private fun baseUrl(): String =
        api.resolveBaseUrl(settingsStore.current.syncCustomServerBaseUrl)

    private companion object {
        const val PLATFORM = "desktop"
        const val UPLOADED_RETENTION_DAYS = 120L
        const val INITIAL_DELAY_MS = 2L * 60L * 1000L
        const val UPLOAD_INTERVAL_MS = 6L * 60L * 60L * 1000L
    }
}

