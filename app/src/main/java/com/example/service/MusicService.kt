package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.bridge.BridgeAnywhereManager
import com.example.bridge.BridgeManager
import com.example.data.MusicPlayerManager
import com.example.data.PlaybackStatus
import com.example.data.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Smart background player.
 *
 * - Foreground service with a media notification (artwork, prev/play/next).
 * - A real MediaSession, so lock-screen, headset and Bluetooth controls work
 *   and the system media controls show title/artist/artwork/position.
 * - Keeps playing when the app is backgrounded or swiped away; stops itself
 *   when playback is closed or nothing is loaded.
 * Audio focus, ducking and headphone-unplug handling live in
 * MusicPlayerManager, which owns the MediaPlayer.
 */
class MusicService : Service() {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var mediaSession: MediaSessionCompat? = null
    private var artworkBitmap: Bitmap? = null
    private var artworkSongKey: String? = null
    private var artworkLoadingKey: String? = null

    companion object {
        private const val CHANNEL_ID = "MusicPlayerPlaybackChannel"
        private const val NOTIFICATION_ID = 459123

        const val CHANNEL_SONG_CHANGE_ID = "MusicPlayerSongChangeChannel"
        const val NOTIFICATION_SONG_CHANGE_ID = 459124

        const val ACTION_PLAY_PAUSE = "com.example.service.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.service.ACTION_NEXT"
        const val ACTION_PREV = "com.example.service.ACTION_PREV"
        const val ACTION_CLOSE = "com.example.service.ACTION_CLOSE"
        const val ACTION_UPDATE_NOTIFICATION = "com.example.ACTION_UPDATE_NOTIFICATION"
        const val ACTION_SHOW_SYSTEM_PILL = "com.example.service.ACTION_SHOW_SYSTEM_PILL"
        const val ACTION_CANCEL_SYSTEM_PILL = "com.example.service.ACTION_CANCEL_SYSTEM_PILL"
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        MusicPlayerManager.initialize(applicationContext)
        mediaSession = MediaSessionCompat(this, "MuZikMediaSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = MusicPlayerManager.setPlaying(true)
                override fun onPause() = MusicPlayerManager.setPlaying(false)
                override fun onSkipToNext() = MusicPlayerManager.playNextSong()
                override fun onSkipToPrevious() = MusicPlayerManager.playPrevSong()
                override fun onSeekTo(pos: Long) =
                    MusicPlayerManager.setCurrentTime((pos / 1000).toInt())
                override fun onStop() {
                    MusicPlayerManager.closePlayer()
                    stopForegroundCompat()
                    stopSelf()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> MusicPlayerManager.togglePlay()
            ACTION_NEXT -> MusicPlayerManager.playNextSong()
            ACTION_PREV -> MusicPlayerManager.playPrevSong()
            ACTION_CLOSE -> {
                MusicPlayerManager.closePlayer()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_SYSTEM_PILL -> {
                MusicPlayerManager.getActiveSong()?.let { showSystemPillNotification(it) }
            }
            ACTION_CANCEL_SYSTEM_PILL -> cancelSystemPillNotification()
        }

        // Nothing loaded (e.g. after close, or a sticky restart with no
        // session): don't sit in the foreground with an empty notification.
        if (!bridgeRunning() &&
            (MusicPlayerManager.getActiveSong() == null ||
                !MusicPlayerManager.isPlayerActive.value)
        ) {
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        updateMediaSession()
        val notification = buildMusicNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        maybeLoadArtwork()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Swiping the app away must not kill music that is playing; if it is
        // paused there is nothing to keep alive.
        if (!MusicPlayerManager.isPlaying.value && !bridgeRunning()) {
            stopForegroundCompat()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun bridgeRunning(): Boolean =
        BridgeManager.isRunning.value || BridgeAnywhereManager.isRunning.value

    override fun onDestroy() {
        scope.cancel()
        mediaSession?.isActive = false
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    // ---------- MediaSession ----------

    private fun updateMediaSession() {
        val session = mediaSession ?: return
        val song = MusicPlayerManager.getActiveSong()
        if (song != null) {
            val metadata = MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, song.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, song.artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, song.album)
                .putLong(
                    MediaMetadataCompat.METADATA_KEY_DURATION,
                    MusicPlayerManager.totalDuration.value * 1000L
                )
            artworkBitmap?.let {
                metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
                metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, it)
            }
            session.setMetadata(metadata.build())
        }
        val state = when (MusicPlayerManager.playbackStatus.value) {
            PlaybackStatus.PLAYING -> PlaybackStateCompat.STATE_PLAYING
            PlaybackStatus.BUFFERING -> PlaybackStateCompat.STATE_BUFFERING
            PlaybackStatus.ERROR -> PlaybackStateCompat.STATE_ERROR
            PlaybackStatus.PAUSED -> PlaybackStateCompat.STATE_PAUSED
            PlaybackStatus.IDLE -> PlaybackStateCompat.STATE_STOPPED
        }
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(
                    state,
                    MusicPlayerManager.currentTime.value * 1000L,
                    if (MusicPlayerManager.isPlaying.value) {
                        MusicPlayerManager.playbackSpeed.value
                    } else {
                        0f
                    }
                )
                .build()
        )
    }

    /** Load the real cover art once per track, then refresh notification + session. */
    private fun maybeLoadArtwork() {
        val song = MusicPlayerManager.getActiveSong() ?: return
        val key = song.title + "|" + song.artist
        if (key == artworkSongKey || key == artworkLoadingKey) return
        val url = song.imageUrl
        if (url.isNullOrEmpty()) {
            artworkSongKey = key
            artworkBitmap = createSongIconBitmap(song.title, song.colorHex)
            return
        }
        artworkLoadingKey = key
        scope.launch {
            val bitmap = withContext(Dispatchers.IO) { downloadBitmap(url) }
            artworkLoadingKey = null
            // Only apply if this track is still the one playing.
            val current = MusicPlayerManager.getActiveSong()
            if (current != null && current.title + "|" + current.artist == key) {
                artworkSongKey = key
                artworkBitmap = bitmap ?: createSongIconBitmap(song.title, song.colorHex)
                updateMediaSession()
                val manager =
                    getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                manager?.notify(NOTIFICATION_ID, buildMusicNotification())
            }
        }
    }

    private fun downloadBitmap(url: String): Bitmap? = try {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.setRequestProperty("User-Agent", "MuZik/1.0 (Android)")
        connection.inputStream.use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }

    // ---------- Notification ----------

    private fun createSongIconBitmap(title: String, colorHex: String): Bitmap {
        val size = 256
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = try {
            android.graphics.Color.parseColor(colorHex)
        } catch (e: Throwable) {
            android.graphics.Color.DKGRAY
        }
        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 96f
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(
                android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD
            )
        }
        val words = title.trim().split("\\s+".toRegex())
        val initials = when {
            words.isEmpty() || words[0].isEmpty() -> "M"
            words.size == 1 -> words[0].take(1).uppercase()
            else -> (words[0].take(1) + words[1].take(1)).uppercase()
        }
        val textHeight = textPaint.descent() - textPaint.ascent()
        val textOffset = textHeight / 2 - textPaint.descent()
        canvas.drawText(initials, size / 2f, size / 2f + textOffset, textPaint)
        return bitmap
    }

    private fun servicePendingIntent(requestCode: Int, action: String): PendingIntent {
        val intent = Intent(this, MusicService::class.java).apply { this.action = action }
        return PendingIntent.getService(
            this, requestCode, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun buildMusicNotification(): Notification {
        val activeSong = MusicPlayerManager.getActiveSong()
        val isPlaying = MusicPlayerManager.isPlaying.value
        val isBuffering =
            MusicPlayerManager.playbackStatus.value == PlaybackStatus.BUFFERING

        val activityIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("OPEN_SCREEN", "nowplaying")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingActivityIntent = PendingIntent.getActivity(
            this, 0, activityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.nishantkumar.muzik.R.drawable.ic_play_crisp)
            .setContentTitle(activeSong?.title ?: "MuZik Bridge")
            .setContentText(
                when {
                    MusicPlayerManager.remoteOwnerName.value != null ->
                        "Playing on ${MusicPlayerManager.remoteOwnerName.value} · " +
                            (activeSong?.artist ?: "")
                    isBuffering -> "Buffering… · ${activeSong?.artist ?: ""}"
                    activeSong != null -> activeSong.artist
                    bridgeRunning() ->
                        "Bridge on · ${BridgeManager.devices.value.size} device(s) paired"
                    else -> "Ready to play"
                }
            )
            .setSubText(
                if (bridgeRunning()) {
                    "MuZik Bridge · encrypted session"
                } else {
                    "MuZik · Great Sage Audio"
                }
            )
            .setContentIntent(pendingActivityIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying || isBuffering || bridgeRunning())
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .addAction(
                com.nishantkumar.muzik.R.drawable.ic_prev_crisp, "Previous",
                servicePendingIntent(1, ACTION_PREV)
            )
            .addAction(
                if (isPlaying) com.nishantkumar.muzik.R.drawable.ic_pause_crisp
                else com.nishantkumar.muzik.R.drawable.ic_play_crisp,
                if (isPlaying) "Pause" else "Play",
                servicePendingIntent(2, ACTION_PLAY_PAUSE)
            )
            .addAction(
                com.nishantkumar.muzik.R.drawable.ic_next_crisp, "Next",
                servicePendingIntent(3, ACTION_NEXT)
            )
            .addAction(
                com.nishantkumar.muzik.R.drawable.ic_close_crisp, "Dismiss",
                servicePendingIntent(4, ACTION_CLOSE)
            )
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setShowActionsInCompactView(0, 1, 2)
                    .setMediaSession(mediaSession?.sessionToken)
            )

        if (activeSong != null) {
            val key = activeSong.title + "|" + activeSong.artist
            val bitmap = if (key == artworkSongKey && artworkBitmap != null) {
                artworkBitmap
            } else {
                createSongIconBitmap(activeSong.title, activeSong.colorHex)
            }
            builder.setLargeIcon(bitmap)
        }
        return builder.build()
    }

    // ---------- Song-change pill (original feature, kept) ----------

    private var systemPillHandler: android.os.Handler? = null
    private val systemPillRunnable = Runnable { cancelSystemPillNotification() }

    private fun showSystemPillNotification(song: Song) {
        val manager =
            getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        systemPillHandler?.removeCallbacks(systemPillRunnable)
        if (systemPillHandler == null) {
            systemPillHandler = android.os.Handler(android.os.Looper.getMainLooper())
        }
        val activityIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("OPEN_SCREEN", "nowplaying")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingActivityIntent = PendingIntent.getActivity(
            this, 124, activityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_SONG_CHANGE_ID)
            .setSmallIcon(com.nishantkumar.muzik.R.drawable.ic_play_crisp)
            .setLargeIcon(createSongIconBitmap(song.title, song.colorHex))
            .setContentTitle("Now Playing")
            .setContentText("${song.title} — ${song.artist}")
            .setContentIntent(pendingActivityIntent)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVibrate(longArrayOf(0, 10))
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setOngoing(false)
            .setAutoCancel(true)
            .setTimeoutAfter(4000)
        manager.notify(NOTIFICATION_SONG_CHANGE_ID, builder.build())
        systemPillHandler?.postDelayed(systemPillRunnable, 4000)
    }

    private fun cancelSystemPillNotification() {
        val manager =
            getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        systemPillHandler?.removeCallbacks(systemPillRunnable)
        try {
            manager.cancel(NOTIFICATION_SONG_CHANGE_ID)
        } catch (e: Exception) {}
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Music Player Playback Control",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows music controls in status bar and locking screen"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
            val songChangeChannel = NotificationChannel(
                CHANNEL_SONG_CHANGE_ID,
                "New Song Playback Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shows dynamic song notifications on status bar"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 10)
            }
            manager.createNotificationChannel(songChangeChannel)
        }
    }
}
