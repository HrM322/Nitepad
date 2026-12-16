package com.xnotes.platform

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
import androidx.core.content.ContextCompat
import com.xnotes.R
import com.xnotes.ui.SpotifyUrl

/**
 * Keeps Nitepad's process and network access alive on Android 14+ while the embedded Spotify Web
 * Player runs in the background, and exposes Play/Pause, Next, and Stop actions in the ongoing
 * media notification (including on the lock screen). Holds a partial CPU wake lock only while
 * Nitepad is backgrounded, released automatically on return to foreground or stop.
 */
class SpotifyPlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                if (running) syncWakeLock()
                bridge?.onPlayPause?.invoke()
            }
            ACTION_NEXT -> {
                if (running) syncWakeLock()
                bridge?.onNext?.invoke()
            }
            ACTION_STOP -> {
                val cb = bridge?.onStop
                finish()
                cb?.invoke()
            }
            else -> {
                // Always enter the foreground when launched via startForegroundService so Android
                // 12+ never raises ForegroundServiceDidNotStartInTimeException.
                val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
                val shown = runCatching {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, build(this, currentTitle), type)
                }.isSuccess
                if (shown && bridge != null) {
                    running = true
                    instance = this
                    syncWakeLock()
                } else {
                    finish()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val cb = bridge?.onStop
        finish()
        cb?.invoke()
    }

    override fun onDestroy() {
        running = false
        if (instance === this) instance = null
        releaseWakeLock()
        super.onDestroy()
    }

    private fun finish() {
        running = false
        if (instance === this) instance = null
        releaseWakeLock()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun syncWakeLock() {
        if (running && inBackground) {
            runCatching {
                val wl = wakeLock ?: getSystemService(PowerManager::class.java)
                    ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG)
                    ?.apply { setReferenceCounted(false) }
                    ?.also { wakeLock = it }
                wl?.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        } else {
            releaseWakeLock()
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
    }

    class Bridge(
        val onPlayPause: () -> Unit,
        val onNext: () -> Unit,
        val onStop: () -> Unit,
    )

    companion object {
        private const val CHANNEL = "spotify_playback"
        private const val NOTIFICATION_ID = 43
        private const val WAKE_LOCK_TAG = "nitepad:spotify-playback"
        private const val WAKE_LOCK_TIMEOUT_MS = 4L * 60L * 60L * 1000L

        private const val ACTION_START = "com.nitepad.spotify.START"
        private const val ACTION_PLAY_PAUSE = "com.nitepad.spotify.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.nitepad.spotify.NEXT"
        private const val ACTION_STOP = "com.nitepad.spotify.STOP"

        @Volatile
        var bridge: Bridge? = null

        @Volatile
        private var running = false

        @Volatile
        private var inBackground = false

        @Volatile
        private var currentTitle = ""

        private var instance: SpotifyPlaybackService? = null

        fun start(context: Context, title: String) {
            val app = context.applicationContext
            currentTitle = title
            if (running) {
                update(app, title)
                return
            }
            ensureChannel(app)
            runCatching {
                ContextCompat.startForegroundService(app, Intent(app, SpotifyPlaybackService::class.java).setAction(ACTION_START))
            }
        }

        fun update(context: Context, title: String) {
            currentTitle = title
            if (!running) return
            val app = context.applicationContext
            runCatching {
                app.getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, build(app, title))
            }
            if (inBackground) instance?.syncWakeLock()
        }

        fun setInBackground(background: Boolean) {
            inBackground = background
            instance?.syncWakeLock()
        }

        fun stop(context: Context) {
            running = false
            inBackground = false
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, SpotifyPlaybackService::class.java)) }
        }

        private fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL) != null) return
            val channel = NotificationChannel(
                CHANNEL,
                context.getString(R.string.spotify_notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            channel.setShowBadge(false)
            nm.createNotificationChannel(channel)
        }

        private fun build(context: Context, rawTitle: String): Notification {
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?.let {
                    PendingIntent.getActivity(
                        context,
                        NOTIFICATION_ID,
                        it,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                }

            fun action(name: String) = PendingIntent.getService(
                context,
                name.hashCode(),
                Intent(context, SpotifyPlaybackService::class.java).setAction(name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

            val spotifyName = context.getString(R.string.spotify)
            val (contentTitle, contentText) = SpotifyUrl.notificationText(
                rawTitle = rawTitle,
                defaultTitle = spotifyName,
                defaultSubtitle = context.getString(R.string.spotify_notification_subtitle),
                playingSubtitle = "${context.getString(R.string.app_name)} · $spotifyName",
            )

            return NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification_headphones)
                .setContentTitle(contentTitle)
                .setContentText(contentText)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(false)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.spotify_action_play_pause), action(ACTION_PLAY_PAUSE))
                .addAction(0, context.getString(R.string.spotify_action_next), action(ACTION_NEXT))
                .addAction(0, context.getString(R.string.recording_stop), action(ACTION_STOP))
                .build()
        }
    }
}
