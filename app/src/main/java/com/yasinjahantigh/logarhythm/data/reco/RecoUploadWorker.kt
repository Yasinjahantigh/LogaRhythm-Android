package com.yasinjahantigh.logarhythm.data.reco

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yasinjahantigh.logarhythm.data.datastore.PreferencesManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Periodic outbox flush for collective learning. It is a no-op unless the listener explicitly
 * opted in, and it never touches Sync/room payloads.
 */
@HiltWorker
class RecoUploadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val preferencesManager: PreferencesManager,
    private val participationManager: RecoParticipationManager
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val enabled = runCatching { preferencesManager.recoContributionEnabled.first() }.getOrDefault(false)
        if (!enabled) return Result.success()
        val privateSession = runCatching { preferencesManager.privateSession.first() }.getOrDefault(false)
        if (privateSession) return Result.success()

        return when (participationManager.uploadPending()) {
            RecoParticipationManager.UploadOutcome.DONE -> {
                participationManager.pruneUploaded()
                Result.success()
            }

            RecoParticipationManager.UploadOutcome.RETRY -> Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "logarhythm_reco_upload"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RecoUploadWorker>(6, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}