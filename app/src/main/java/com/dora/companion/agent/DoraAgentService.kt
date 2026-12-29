package com.dora.companion.agent

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.dora.companion.MainActivity
import com.dora.companion.R

/**
 * Lightweight foreground service active ONLY while a user-initiated autonomous task runs.
 * Displays real-time step progress and an Emergency Stop button in the notification shade.
 * Stops itself immediately when the task completes, fails, or is cancelled.
 */
class DoraAgentService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                onEmergencyStopCallback?.invoke()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE -> {
                val status = intent.getStringExtra(EXTRA_STATUS) ?: "Working on your request…"
                ensureChannel()
                startForeground(NOTIFICATION_ID, buildNotification(status))
            }
            ACTION_FINISH -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_agent),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.notification_channel_agent_desc)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(status: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, DoraAgentService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("DORA Agent Active")
            .setContentText(status)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, getString(R.string.action_emergency_stop), stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "dora_agent_status"
        private const val NOTIFICATION_ID = 4201
        private const val ACTION_UPDATE = "com.dora.companion.ACTION_UPDATE"
        private const val ACTION_STOP = "com.dora.companion.ACTION_STOP"
        private const val ACTION_FINISH = "com.dora.companion.ACTION_FINISH"
        private const val EXTRA_STATUS = "extra_status"

        var onEmergencyStopCallback: (() -> Unit)? = null

        fun notifyProgress(context: Context, status: String) {
            runCatching {
                val intent = Intent(context, DoraAgentService::class.java)
                    .setAction(ACTION_UPDATE)
                    .putExtra(EXTRA_STATUS, status)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }

        fun notifyFinished(context: Context) {
            runCatching {
                val intent = Intent(context, DoraAgentService::class.java).setAction(ACTION_FINISH)
                context.startService(intent)
            }
        }
    }
}
