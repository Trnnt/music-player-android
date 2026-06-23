package com.example.service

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
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.support.v4.media.MediaMetadataCompat
import androidx.media.MediaBrowserServiceCompat
import com.example.MainActivity
import com.example.data.MusicPlayerManager

class MusicService : MediaBrowserServiceCompat() {

    private lateinit var mediaSession: MediaSessionCompat

    private var lastSongId: Int? = null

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
        // Safeguard MusicPlayerManager initialization from background thread
        MusicPlayerManager.initialize(applicationContext)

        // Initialize MediaSession for Android Auto & Wear OS
        mediaSession = MediaSessionCompat(this, "MusicService").apply {
            setFlags(MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS)
            setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PLAY_PAUSE)
                    .build()
            )
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() { MusicPlayerManager.togglePlay() }
                override fun onPause() { MusicPlayerManager.togglePlay() }
                override fun onSkipToNext() { MusicPlayerManager.playNextSong() }
                override fun onSkipToPrevious() { MusicPlayerManager.playPrevSong() }
                override fun onStop() { MusicPlayerManager.closePlayer() }
                override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
                    super.onPlayFromMediaId(mediaId, extras)
                    if (mediaId != null && mediaId.startsWith("song_")) {
                        val id = mediaId.removePrefix("song_").toIntOrNull()
                        val songToPlay = MusicPlayerManager.songs.value.find { it.id == id }
                        if (songToPlay != null) {
                            MusicPlayerManager.playSong(songToPlay)
                        }
                    }
                }
            })
            isActive = true
        }
        sessionToken = mediaSession.sessionToken
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_PLAY_PAUSE -> {
                MusicPlayerManager.togglePlay()
            }
            ACTION_NEXT -> {
                MusicPlayerManager.playNextSong()
            }
            ACTION_PREV -> {
                MusicPlayerManager.playPrevSong()
            }
            ACTION_CLOSE -> {
                MusicPlayerManager.closePlayer()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } else {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW_SYSTEM_PILL -> {
                val activeSong = MusicPlayerManager.getActiveSong()
                if (activeSong != null) {
                    showSystemPillNotification(activeSong)
                }
            }
            ACTION_CANCEL_SYSTEM_PILL -> {
                cancelSystemPillNotification()
            }
            ACTION_UPDATE_NOTIFICATION -> {
                // Just update below
            }
        }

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

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        mediaSession.isActive = false
        mediaSession.release()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot {
        return BrowserRoot("root", null)
    }

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowserCompat.MediaItem>>) {
        if (parentId == "root") {
            val list = mutableListOf<MediaBrowserCompat.MediaItem>()
            val localSongs = MusicPlayerManager.songs.value
            if (localSongs.isNotEmpty()) {
                localSongs.forEach { song ->
                    val desc = android.support.v4.media.MediaDescriptionCompat.Builder()
                        .setMediaId("song_${song.id}")
                        .setTitle(song.title)
                        .setSubtitle(song.artist)
                        .setDescription("Offline Music")
                        .build()
                    list.add(MediaBrowserCompat.MediaItem(desc, MediaBrowserCompat.MediaItem.FLAG_PLAYABLE))
                }
            }
            result.sendResult(list)
        } else {
            result.sendResult(mutableListOf())
        }
    }

    private fun createSongIconBitmap(title: String, colorHex: String): android.graphics.Bitmap {
        val size = 256
        val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val colorInt = try {
            android.graphics.Color.parseColor(colorHex)
        } catch (e: Throwable) {
            android.graphics.Color.DKGRAY
        }
        paint.color = colorInt
        
        // Circular background
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        
        // Centered song initials
        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 96f
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.SANS_SERIF, android.graphics.Typeface.BOLD)
        }
        
        val words = title.trim().split("\\s+".toRegex())
        val initials = when {
            words.isEmpty() -> ""
            words.size == 1 -> words[0].take(1).uppercase()
            else -> (words[0].take(1) + words[1].take(1)).uppercase()
        }
        
        val textHeight = textPaint.descent() - textPaint.ascent()
        val textOffset = textHeight / 2 - textPaint.descent()
        canvas.drawText(initials, size / 2f, size / 2f + textOffset, textPaint)
        
        return bitmap
    }

    private fun buildMusicNotification(): Notification {
        val activeSong = MusicPlayerManager.getActiveSong()
        val isPlaying = MusicPlayerManager.isPlaying.value

        // PendingIntent to launch MainActivity on tapping the notification
        val activityIntent = Intent(this, MainActivity::class.java)
        val pendingActivityIntent = PendingIntent.getActivity(
            this, 
            0, 
            activityIntent, 
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // Action PendingIntents
        val prevIntent = Intent(this, MusicService::class.java).apply { action = ACTION_PREV }
        val pendingPrevIntent = PendingIntent.getService(
            this, 1, prevIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseIntent = Intent(this, MusicService::class.java).apply { action = ACTION_PLAY_PAUSE }
        val pendingPlayPauseIntent = PendingIntent.getService(
            this, 2, playPauseIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val nextIntent = Intent(this, MusicService::class.java).apply { action = ACTION_NEXT }
        val pendingNextIntent = PendingIntent.getService(
            this, 3, nextIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val playPauseIcon = if (isPlaying) {
            com.example.R.drawable.ic_pause_crisp
        } else {
            com.example.R.drawable.ic_play_crisp
        }

        val playPauseText = if (isPlaying) "Pause" else "Play"

        val closeIntent = Intent(this, MusicService::class.java).apply { action = ACTION_CLOSE }
        val pendingCloseIntent = PendingIntent.getService(
            this, 4, closeIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.example.R.drawable.ic_play_crisp)
            .setContentTitle(activeSong?.title ?: "Acoustify Music Streamer")
            .setContentText(activeSong?.artist ?: "Ready to play")
            .setContentIntent(pendingActivityIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .addAction(com.example.R.drawable.ic_prev_crisp, "Previous", pendingPrevIntent)
            .addAction(playPauseIcon, playPauseText, pendingPlayPauseIntent)
            .addAction(com.example.R.drawable.ic_next_crisp, "Next", pendingNextIntent)
            .addAction(com.example.R.drawable.ic_close_crisp, "Dismiss", pendingCloseIntent)
            .setStyle(androidx.media.app.NotificationCompat.MediaStyle()
                .setShowActionsInCompactView(0, 1, 2)
                .setMediaSession(mediaSession.sessionToken)
            )

        // Sync playback state with MediaSession
        val stateBuilder = PlaybackStateCompat.Builder()
            .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS)
            .setState(
                if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN,
                1.0f
            )
        mediaSession.setPlaybackState(stateBuilder.build())

        if (activeSong != null) {
            val bitmap = createSongIconBitmap(activeSong.title, activeSong.colorHex)
            builder.setLargeIcon(bitmap)
            
            // Update MediaSession metadata
            val metadataBuilder = MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, activeSong.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, activeSong.artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, "Acoustify Stream")
                .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, bitmap)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, activeSong.duration * 1000L)
            mediaSession.setMetadata(metadataBuilder.build())

            try {
                val colorInt = android.graphics.Color.parseColor(activeSong.colorHex)
                builder.setColor(colorInt)
                builder.setColorized(true)
            } catch (e: Throwable) {
                // ignore
            }
        }

        return builder.build()
    }

    private var systemPillHandler: android.os.Handler? = null
    private val systemPillRunnable = Runnable {
        cancelSystemPillNotification()
    }

    private fun showSystemPillNotification(song: com.example.data.Song) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        
        systemPillHandler?.removeCallbacks(systemPillRunnable)
        if (systemPillHandler == null) {
            systemPillHandler = android.os.Handler(android.os.Looper.getMainLooper())
        }

        val activityIntent = Intent(this, MainActivity::class.java).apply {
            putExtra("OPEN_SCREEN", "nowplaying")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingActivityIntent = PendingIntent.getActivity(
            this,
            124,
            activityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        
        val bitmap = createSongIconBitmap(song.title, song.colorHex)
        
        val builder = NotificationCompat.Builder(this, CHANNEL_SONG_CHANGE_ID)
            .setSmallIcon(com.example.R.drawable.ic_play_crisp)
            .setLargeIcon(bitmap)
            .setContentTitle("▶️ Now Playing")
            .setContentText(song.title)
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
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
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
