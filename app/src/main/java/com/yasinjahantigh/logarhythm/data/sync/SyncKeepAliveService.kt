package com.yasinjahantigh.logarhythm.data.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.yasinjahantigh.logarhythm.MainActivity
import com.yasinjahantigh.logarhythm.R
import com.yasinjahantigh.logarhythm.data.analytics.AppLog
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Opt-in dataSync foreground service that keeps background Sync & Remote Control polling
 * alive when no audio is playing. Explicitly handles Android 15+ (API 35) 6-hour dataSync
 * timeout via [onTimeout] so the app never crashes with RemoteServiceException.
 */
@AndroidEntryPoint
class SyncKeepAliveService : Service() {

    @Inject
    lateinit var syncManager: SyncManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        syncManager.onKeepAliveServiceStateChanged(active = true)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        syncManager.onKeepAliveServiceTimedOut()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        syncManager.onKeepAliveServiceStateChanged(active = false)
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.sync_keepalive_channel_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            setShowBadge(false)
            description = getString(R.string.sync_keepalive_channel_desc)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_placeholder)
            .setContentTitle(getString(R.string.sync_keepalive_notif_title))
            .setContentText(getString(R.string.sync_keepalive_notif_desc))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "logarhythm_sync_keepalive"
        private const val NOTIFICATION_ID = 4109

        fun setRunning(context: Context, shouldRun: Boolean): Boolean {
            val intent = Intent(context, SyncKeepAliveService::class.java)
            return try {
                if (shouldRun) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.stopService(intent)
                }
                true
            } catch (error: Exception) {
                AppLog.w("SyncKeepAlive", "Unable to ${if (shouldRun) "start" else "stop"} keep-alive service", error)
                false
            }
        }
    }
}
