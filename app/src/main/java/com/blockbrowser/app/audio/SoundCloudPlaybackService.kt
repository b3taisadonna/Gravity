package com.blockbrowser.app.audio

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
import androidx.core.app.ServiceCompat
import com.blockbrowser.app.MainActivity
import com.blockbrowser.app.R

/**
 * Keeps the app process in the foreground while SoundCloud plays, so the Gecko
 * session and its audio keep running when the app is minimized or in the background.
 */
class SoundCloudPlaybackService : Service() {

    companion object {
        private const val CHANNEL_ID = "soundcloud_playback_channel"
        private const val NOTIF_ID = 43

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, SoundCloudPlaybackService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, SoundCloudPlaybackService::class.java))
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "SoundCloud-Wiedergabe",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("SoundCloud")
            .setContentText("Musik läuft im Hintergrund")
            .setSmallIcon(R.drawable.ic_soundcloud)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .build()
    }
}
