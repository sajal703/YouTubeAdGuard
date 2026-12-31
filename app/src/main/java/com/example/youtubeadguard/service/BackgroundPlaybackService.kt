package com.example.youtubeadguard.service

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.youtubeadguard.R
import com.example.youtubeadguard.player.PlaybackBridge
import com.example.youtubeadguard.ui.PlayerActivity

/**
 * Foreground media playback service that keeps CPU awake (partial WakeLock while playing)
 * and displays Play/Pause/Stop controls in the notification shade and lock screen for the
 * built-in YouTube AdGuard player.
 */
class BackgroundPlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "YouTubeAdGuard:BackgroundPlayback"
        )?.apply {
            setReferenceCounted(false)
        }
        PlaybackBridge.setServiceActive(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                PlaybackBridge.sendCommand(PlaybackBridge.Command.TOGGLE_PLAY_PAUSE)
                val nextPlaying = !PlaybackBridge.state.value.isPlaying
                updateWakeLock(nextPlaying)
                startForegroundWithNotification(
                    title = PlaybackBridge.state.value.title,
                    isPlaying = nextPlaying
                )
            }

            ACTION_STOP -> {
                PlaybackBridge.sendCommand(PlaybackBridge.Command.STOP)
                stopPlaybackService()
            }

            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?: PlaybackBridge.state.value.title
                val isPlaying = intent?.getBooleanExtra(
                    EXTRA_IS_PLAYING,
                    PlaybackBridge.state.value.isPlaying
                ) ?: false
                updateWakeLock(isPlaying)
                startForegroundWithNotification(title = title, isPlaying = isPlaying)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseWakeLock()
        PlaybackBridge.setServiceActive(false)
        super.onDestroy()
    }

    private fun startForegroundWithNotification(title: String, isPlaying: Boolean) {
        val notification = buildNotification(title, isPlaying)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }.onFailure {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(title: String, isPlaying: Boolean): Notification {
        val openPlayerIntent = Intent(this, PlayerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openPlayerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = Intent(this, BackgroundPlaybackService::class.java).apply {
            action = ACTION_TOGGLE_PLAY_PAUSE
        }
        val togglePendingIntent = PendingIntent.getService(
            this,
            1,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, BackgroundPlaybackService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            2,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusText = getString(
            if (isPlaying) R.string.notification_playing else R.string.notification_paused
        )
        val toggleIcon = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
        val toggleLabel = getString(
            if (isPlaying) R.string.player_pause else R.string.player_play
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_shield)
            .setContentTitle(title)
            .setContentText(statusText)
            .setContentIntent(contentPendingIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(toggleIcon, toggleLabel, togglePendingIntent)
            .addAction(R.drawable.ic_stop, getString(R.string.player_stop), stopPendingIntent)
            .build()
    }

    private fun updateWakeLock(isPlaying: Boolean) {
        if (isPlaying) {
            wakeLock?.let {
                if (!it.isHeld) {
                    it.acquire(WAKE_LOCK_TIMEOUT_MS)
                }
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                runCatching { it.release() }
            }
        }
    }

    private fun stopPlaybackService() {
        releaseWakeLock()
        PlaybackBridge.setServiceActive(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_playback),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_playback_desc)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "youtube_adguard_playback"
        private const val NOTIFICATION_ID = 4201
        private const val WAKE_LOCK_TIMEOUT_MS = 4 * 60 * 60 * 1000L // 4 hours safety cap

        const val ACTION_UPDATE = "com.example.youtubeadguard.action.UPDATE_PLAYBACK"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.example.youtubeadguard.action.TOGGLE_PLAY_PAUSE"
        const val ACTION_STOP = "com.example.youtubeadguard.action.STOP_PLAYBACK"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        fun startOrUpdate(context: Context, title: String, isPlaying: Boolean) {
            val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, BackgroundPlaybackService::class.java))
            }
        }
    }
}
