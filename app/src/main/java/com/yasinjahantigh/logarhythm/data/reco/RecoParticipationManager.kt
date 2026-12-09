package com.yasinjahantigh.logarhythm.data.reco

import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import com.yasinjahantigh.logarhythm.domain.reco.RecoApiClient
import com.yasinjahantigh.logarhythm.domain.reco.RecoResult
import com.yasinjahantigh.logarhythm.domain.reco.RecoSessionCodec
import com.yasinjahantigh.logarhythm.domain.repository.PlaySessionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the collective-learning consent lifecycle and the upload outbox.
 *
 * Rules enforced here (stage 3):
 *  - nothing leaves the device without an explicit opt-in stored with its copy version and time,
 *  - only sessions produced on this device after that opt-in are queued,
 *  - revoking stops uploads immediately, clears queued rows and asks the server to delete them,
 *  - Sync is never involved; a missing account is not a blocker (anonymous contributor token).
 */
@Singleton
class RecoParticipationManager @Inject constructor(
    private val preferencesManager: PreferencesManager,
    private val sessionRepository: PlaySessionRepository,
    private val api: RecoApiClient
) {
    enum class UploadOutcome { DONE, RETRY }

    private val uploadLock = Mutex()

    suspend fun setEnabled(enabled: Boolean) {
        preferencesManager.setRecoContributionEnabled(enabled, RecoSessionCodec.CONSENT_VERSION)
        if (!enabled) {
            sessionRepository.clearPending()
            val token = preferencesManager.recoContributorToken.first()
            if (!token.isNullOrBlank()) {
                runCatching { api.optOut(baseUrl(), token) }
            }
        }
    }

    suspend fun uploadPending(): UploadOutcome = uploadLock.withLock {
        val enabled = runCatching { preferencesManager.recoContributionEnabled.first() }.getOrDefault(false)
        if (!enabled) return UploadOutcome.DONE
        val consentAtMs = runCatching { preferencesManager.recoConsentAtMs.first() }.getOrDefault(0L)
        if (consentAtMs <= 0L) return UploadOutcome.DONE

        val token = ensureToken() ?: return UploadOutcome.RETRY
        val pending = runCatching { sessionRepository.pendingUploads(consentAtMs, RecoApiClient.MAX_BATCH) }
            .getOrDefault(emptyList())
        if (pending.isEmpty()) return UploadOutcome.DONE

        val baseUrl = baseUrl()
        return when (val result = api.contribute(baseUrl, token, pending)) {
            is RecoResult.Success -> {
                sessionRepository.markUploaded(pending.map { it.eventId })
                UploadOutcome.DONE
            }

            is RecoResult.Failure -> {
                if (result.message.contains("unauthorized", ignoreCase = true)) {
                    // Token was revoked server-side; drop it so the next run enrols again.
                    preferencesManager.setRecoContributorToken(null)
                    UploadOutcome.RETRY
                } else if (result.retryable) {
                    UploadOutcome.RETRY
                } else {
                    UploadOutcome.DONE
                }
            }
        }
    }

    suspend fun pruneUploaded() {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(UPLOADED_RETENTION_DAYS)
        runCatching { sessionRepository.pruneUploadedBefore(cutoff) }
    }

    private suspend fun ensureToken(): String? {
        val existing = runCatching { preferencesManager.recoContributorToken.first() }.getOrNull()
        if (!existing.isNullOrBlank()) return existing
        return when (val result = api.enroll(baseUrl(), platform())) {
            is RecoResult.Success -> {
                preferencesManager.setRecoContributorToken(result.value.contributorToken)
                result.value.contributorToken
            }

            is RecoResult.Failure -> null
        }
    }

    private suspend fun baseUrl(): String {
        val custom = runCatching { preferencesManager.syncPreferences.first().customServerBaseUrl }.getOrNull()
        return api.resolveBaseUrl(custom)
    }

    private fun platform(): String = "android"

    private companion object {
        const val UPLOADED_RETENTION_DAYS = 120L
    }
}