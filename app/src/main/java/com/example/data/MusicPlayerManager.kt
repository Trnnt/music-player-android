package com.example.data

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object MusicPlayerManager {
    private var mediaPlayer: MediaPlayer? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_isPlaying.value) {
                    scope.launch(Dispatchers.Main) {
                        setPlaying(false)
                    }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Duck volume by 80% smoothly
                try { mediaPlayer?.setVolume(_volume.value * 0.2f, _volume.value * 0.2f) } catch (e: Throwable) {}
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                // Restore volume
                try { mediaPlayer?.setVolume(_volume.value, _volume.value) } catch (e: Throwable) {}
                if (!_isPlaying.value) {
                    scope.launch(Dispatchers.Main) { setPlaying(true) }
                }
            }
        }
    }

    private var fadingOutPlayer: MediaPlayer? = null
    private var crossfadeJob: Job? = null
    private var isCrossfadeTriggeredForCurrent = false

    // Audio effects hardware controllers
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    // Audio effect states
    private val _bassBoostPower = MutableStateFlow(50f)
    val bassBoostPower = _bassBoostPower.asStateFlow()

    private val _trebleClarityPower = MutableStateFlow(40f)
    val trebleClarityPower = _trebleClarityPower.asStateFlow()

    private val _vocalPresencePower = MutableStateFlow(60f)
    val vocalPresencePower = _vocalPresencePower.asStateFlow()

    private val _spatialReverbPower = MutableStateFlow(30f)
    val spatialReverbPower = _spatialReverbPower.asStateFlow()

    private val _isEffectsEnabled = MutableStateFlow(true)
    val isEffectsEnabled = _isEffectsEnabled.asStateFlow()

    // Active playback states
    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs = _songs.asStateFlow()

    private val _recentlyPlayed = MutableStateFlow<List<Song>>(emptyList())
    val recentlyPlayed = _recentlyPlayed.asStateFlow()

    private val _activeIndex = MutableStateFlow(-1)
    val activeIndex = _activeIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying = _isPlaying.asStateFlow()

    private val _currentTime = MutableStateFlow(0)
    val currentTime = _currentTime.asStateFlow()

    private val _totalDuration = MutableStateFlow(169)
    val totalDuration = _totalDuration.asStateFlow()

    private val _favorites = MutableStateFlow<Set<Int>>(emptySet())
    val favorites = _favorites.asStateFlow()

    private val _screen = MutableStateFlow("explore")
    val screen = _screen.asStateFlow()

    private val _isPlayerActive = MutableStateFlow(false)
    val isPlayerActive = _isPlayerActive.asStateFlow()

    private val _isAppForeground = MutableStateFlow(true)
    val isAppForeground = _isAppForeground.asStateFlow()

    private val _inAppPillVisible = MutableStateFlow(false)
    val inAppPillVisible = _inAppPillVisible.asStateFlow()

    private val _currentPillSong = MutableStateFlow<Song?>(null)
    val currentPillSong = _currentPillSong.asStateFlow()

    private var pillDismissJob: Job? = null

    private val _isSingleLoop = MutableStateFlow(false)
    val isSingleLoop = _isSingleLoop.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle = _isShuffle.asStateFlow()

    private val _volume = MutableStateFlow(0.8f)
    val volume = _volume.asStateFlow()

    fun setVolume(value: Float) {
        _volume.value = value.coerceIn(0f, 1f)
        try {
            mediaPlayer?.setVolume(_volume.value, _volume.value)
        } catch (e: Throwable) {}
    }

    fun toggleSingleLoop() {
        _isSingleLoop.value = !_isSingleLoop.value
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
    }

    fun setAppForeground(isForeground: Boolean) {
        _isAppForeground.value = isForeground
        if (isForeground) {
            cancelSystemPill()
            val song = getActiveSong()
            if (song != null) {
                _inAppPillVisible.value = true
                pillDismissJob?.cancel()
                pillDismissJob = scope.launch {
                    delay(4000)
                    _inAppPillVisible.value = false
                }
            }
        } else {
            _inAppPillVisible.value = false
        }
    }

    fun triggerPlaybackPill(song: Song) {
        _currentPillSong.value = song
        pillDismissJob?.cancel()
        if (_isAppForeground.value) {
            _inAppPillVisible.value = true
            cancelSystemPill()
            pillDismissJob = scope.launch {
                delay(4000)
                _inAppPillVisible.value = false
            }
        } else {
            _inAppPillVisible.value = false
            showSystemPill(song)
        }
    }

    private fun showSystemPill(song: Song) {
        val context = appContext ?: return
        try {
            val intent = Intent(context, Class.forName("com.example.service.MusicService")).apply {
                action = "com.example.service.ACTION_SHOW_SYSTEM_PILL"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Throwable) {
            Log.e("MusicPlayerManager", "Could not showSystemPill: ${e.localizedMessage}")
        }
    }

    fun cancelSystemPill() {
        val context = appContext ?: return
        try {
            val intent = Intent(context, Class.forName("com.example.service.MusicService")).apply {
                action = "com.example.service.ACTION_CANCEL_SYSTEM_PILL"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Throwable) {
            Log.e("MusicPlayerManager", "Could not cancelSystemPill: ${e.localizedMessage}")
        }
    }

    private val _permissionGranted = MutableStateFlow<Boolean?>(null)
    val permissionGranted = _permissionGranted.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery = _searchQuery.asStateFlow()

    // 8 fallback songs with streamable mock URLs
    private val defaultMockSongs = listOf(
        Song(1, "Dreams", "Miles, Esther", "#C8C8D0", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3", 372, imageUrl = "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=300&q=80"),
        Song(2, "Horizon", "Kristin", "#D4C5A0", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3", 425, imageUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=300&q=80"),
        Song(3, "Day Light", "Kernin Joki", "#2A2A2A", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3", 344, imageUrl = "https://images.unsplash.com/photo-1498038432885-c6f3f1b912ee?w=300&q=80"),
        Song(4, "Cassette", "Black, Marvin", "#888888", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3", 302, imageUrl = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=300&q=80"),
        Song(5, "Crimson", "Henry, Arthur", "#8B4040", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3", 362, imageUrl = "https://images.unsplash.com/photo-1507838153414-b4b713384a76?w=300&q=80"),
        Song(6, "Forgotten", "Nguyen, Shine", "#A0A8B8", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-6.mp3", 338, imageUrl = "https://images.unsplash.com/photo-1511379938547-c1f69419868d?w=300&q=80"),
        Song(7, "Phantom", "Sullivan", "#606070", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-7.mp3", 328, imageUrl = "https://images.unsplash.com/photo-1459749411175-04bf5292ceea?w=300&q=80"),
        Song(8, "One Week Last", "Justin Bibber", "#1A1A1A", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3", 318, imageUrl = "https://images.unsplash.com/photo-1516450360452-9312f5e86fc7?w=300&q=80")
    )

    // A rich collection of online songs for searchable streaming
    val onlineDatabase = listOf(
        Song(1001, "Ethereal Journey", "Chill Out Records", "#6C5B7B", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-9.mp3", 372, imageUrl = "https://images.unsplash.com/photo-1446776811953-b23d57bd21aa?w=300&q=80"),
        Song(1002, "Synthwave Sunset", "Retro Beats", "#D4C5A0", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-10.mp3", 425, imageUrl = "https://images.unsplash.com/photo-1508700115892-45ecd05ae2ad?w=300&q=80"),
        Song(1003, "Cosmic Horizon", "Skyline Trio", "#8B4040", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-11.mp3", 302, imageUrl = "https://images.unsplash.com/photo-1451187580459-43490279c0fa?w=300&q=80"),
        Song(1004, "Cyberpunk Rain", "Neon Hacker", "#1A1A1A", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-12.mp3", 318, imageUrl = "https://images.unsplash.com/photo-1515621061946-eff1c2a352bd?w=300&q=80"),
        Song(1005, "Acoustic Breeze", "Wood Cabin Collective", "#A0A8B8", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-13.mp3", 286, imageUrl = "https://images.unsplash.com/photo-1452421820064-e70a9a86b09e?w=300&q=80"),
        Song(1006, "Deep Ocean Echo", "Submarine Ambient", "#4A6E8A", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-14.mp3", 384, imageUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=300&q=80"),
        Song(1007, "Neo-Soul Lounge", "Urban Groove", "#888888", "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-15.mp3", 375, imageUrl = "https://images.unsplash.com/photo-1486591978090-58e619d37fe7?w=300&q=80")
    )

    private var isInitialized = false
    private var songDao: com.example.data.room.UserSongDao? = null

    fun initialize(context: Context) {
        appContext = context.applicationContext
        audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        
        // Initialize Room Database
        songDao = com.example.data.room.AppDatabase.getDatabase(context).userSongDao()
        
        // Load initial state from Room asynchronously
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            songDao?.getFavorites()?.collect { favs ->
                _favorites.value = favs.map { it.songId }.toSet()
            }
        }
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            songDao?.getRecentlyPlayed()?.collect { recent ->
                val mapped = recent.map { 
                    Song(it.songId, it.title, it.artist, it.colorHex, it.contentUri, it.duration, it.imageUrl)
                }
                _recentlyPlayed.value = mapped
            }
        }
        
        // Register Noisy Receiver to pause when headphones are disconnected
        try {
            val filter = android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            context.applicationContext.registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (_isPlaying.value) {
                        setPlaying(false)
                    }
                }
            }, filter)
        } catch (t: Throwable) {
            Log.e("MusicPlayerManager", "Failed to register AUDIO_BECOMING_NOISY receiver", t)
        }
        
        // Reset active selection and active player states on app loading/start
        _activeIndex.value = -1
        _isPlayerActive.value = false
        _isPlaying.value = false
        
        if (isInitialized) return
        isInitialized = true
        // Populate default songs originally
        if (_songs.value.isEmpty()) {
            _songs.value = defaultMockSongs
        }
        startPlaybackTimer()
    }

    private fun startPlaybackTimer() {
        // A single, robust 500ms ticker loop that handles playback timing accurately
        scope.launch {
            while (isActive) {
                delay(500)
                val mp = mediaPlayer
                val isMpPlaying = try { mp?.isPlaying == true } catch (e: Throwable) { false }
                if (isMpPlaying && mp != null) {
                    try {
                        val posSec = mp.currentPosition / 1000
                        val durSec = _totalDuration.value
                        _currentTime.value = posSec

                        // Start crossfade when 4 seconds are remaining
                        if (durSec > 5 && posSec >= durSec - 4 && !isCrossfadeTriggeredForCurrent) {
                            isCrossfadeTriggeredForCurrent = true
                            Log.d("MusicPlayerManager", "Auto-transition crossfade triggered at $posSec / $durSec")
                            scope.launch(Dispatchers.Main) {
                                playNextSong(isAuto = true)
                            }
                        }
                    } catch (e: Throwable) {
                        // ignore
                    }
                } else if (_isPlaying.value) {
                    // Only increment fallback clock if we are manually playing or simulating without an active player engine,
                    // and we don't have a real audio source that is preparing.
                    val song = getActiveSong()
                    val hasRealAudio = song != null && !song.contentUri.isNullOrEmpty()
                    if (mp == null && !hasRealAudio) {
                        val current = _currentTime.value
                        if (current >= _totalDuration.value) {
                            _currentTime.value = 0
                            playNextSong(isAuto = true)
                        } else {
                            _currentTime.value = current + 1
                        }
                    }
                }
            }
        }
    }

    fun setSongs(songList: List<Song>) {
        if (songList.isEmpty()) {
            _songs.value = defaultMockSongs
        } else {
            _songs.value = songList
        }
        // Force safe index
        if (_songs.value.isNotEmpty() && _activeIndex.value >= _songs.value.size) {
            _activeIndex.value = 0
            _totalDuration.value = _songs.value[0].duration
        }
    }

    fun setPermissionGranted(granted: Boolean) {
        _permissionGranted.value = granted
        val context = appContext
        if (context != null) {
            AudioVisualizerHelper.triggerPermissionGranted(context)
        }
    }

    fun setScreen(newScreen: String) {
        _screen.value = newScreen
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun getActiveSong(): Song? {
        val list = _songs.value
        val index = _activeIndex.value
        return if (list.isNotEmpty() && index in list.indices) list[index] else null
    }

    fun setBassBoostPower(value: Float) {
        _bassBoostPower.value = value
        applyAudioEffects()
    }

    fun setTrebleClarityPower(value: Float) {
        _trebleClarityPower.value = value
        applyAudioEffects()
    }

    fun setVocalPresencePower(value: Float) {
        _vocalPresencePower.value = value
        applyAudioEffects()
    }

    fun setSpatialReverbPower(value: Float) {
        _spatialReverbPower.value = value
        applyAudioEffects()
    }

    fun setEffectsEnabled(enabled: Boolean) {
        _isEffectsEnabled.value = enabled
        applyAudioEffects()
    }

    private fun applyAudioEffects() {
        val mp = mediaPlayer ?: return
        val sessionId = try { mp.audioSessionId } catch (e: Throwable) { 0 }
        if (sessionId <= 0) return
        AudioVisualizerHelper.onAudioSessionChanged(appContext, sessionId)

        if (!_isEffectsEnabled.value) {
            try {
                bassBoost?.enabled = false
                equalizer?.enabled = false
            } catch (e: Throwable) {}
            return
        }

        try {
            if (bassBoost == null) {
                bassBoost = BassBoost(0, sessionId)
            }
            bassBoost?.apply {
                enabled = true
                val boostValue = (_bassBoostPower.value * 10).toInt().toShort() // 0-1000
                setStrength(boostValue)
            }

            if (equalizer == null) {
                equalizer = Equalizer(0, sessionId)
            }
            equalizer?.apply {
                enabled = true
                val bands = numberOfBands
                if (bands > 0) {
                    val minEQ = bandLevelRange[0]
                    val maxEQ = bandLevelRange[1]
                    
                    // Simple map of our custom UI bands to the hardware equalizer
                    // For a typical 5-band EQ: 60Hz, 230Hz, 910Hz, 3.6kHz, 14kHz
                    
                    for (i in 0 until bands) {
                        val level = when (i) {
                            0 -> ((_bassBoostPower.value / 100f) * maxEQ).toInt().toShort() // Low
                            (bands - 1) -> ((_trebleClarityPower.value / 100f) * maxEQ).toInt().toShort() // High
                            (bands / 2) -> ((_vocalPresencePower.value / 100f) * maxEQ).toInt().toShort() // Mids/Vocals
                            else -> 0.toShort()
                        }
                        setBandLevel(i.toShort(), level)
                    }
                }
            }
        } catch (e: Throwable) {
            Log.e("MusicPlayerManager", "AudioFX not supported on this device/emulator", e)
        }
    }

    private fun releaseAudioEffects() {
        try {
            AudioVisualizerHelper.release()
        } catch (e: Throwable) {}
        try {
            bassBoost?.enabled = false
            bassBoost?.release()
        } catch (e: Throwable) {}
        bassBoost = null

        try {
            equalizer?.enabled = false
            equalizer?.release()
        } catch (e: Throwable) {}
        equalizer = null
    }

    private fun startCrossfade(oldPlayer: MediaPlayer?, newPlayer: MediaPlayer) {
        crossfadeJob?.cancel()

        // Stop and release previous fading out player if still alive
        val prevFading = fadingOutPlayer
        if (prevFading != null) {
            try {
                if (prevFading.isPlaying) {
                    prevFading.stop()
                }
                prevFading.release()
            } catch (e: Throwable) {}
            fadingOutPlayer = null
        }

        if (oldPlayer == null) {
            try { newPlayer.setVolume(_volume.value, _volume.value) } catch (e: Throwable) {}
            return
        }

        fadingOutPlayer = oldPlayer

        crossfadeJob = scope.launch(Dispatchers.Main) {
            val steps = 15
            val delayMs = 200L // 3000ms total

            try { oldPlayer.setVolume(_volume.value, _volume.value) } catch (e: Throwable) {}
            try { newPlayer.setVolume(0.0f, 0.0f) } catch (e: Throwable) {}

            for (i in 1..steps) {
                delay(delayMs)
                if (!isActive) break

                val progress = i.toFloat() / steps

                try {
                    val outVol = (1.0f - progress) * _volume.value
                    oldPlayer.setVolume(outVol, outVol)
                } catch (e: Throwable) {}

                try {
                    val inVol = progress * _volume.value
                    newPlayer.setVolume(inVol, inVol)
                } catch (e: Throwable) {}
            }

            // Cleanup faded out player
            try {
                oldPlayer.stop()
                oldPlayer.release()
            } catch (e: Throwable) {}

            if (fadingOutPlayer == oldPlayer) {
                fadingOutPlayer = null
            }

            try {
                newPlayer.setVolume(_volume.value, _volume.value)
            } catch (e: Throwable) {}
        }
    }

    fun playActiveSong(isAuto: Boolean = false) {
        val song = getActiveSong() ?: return
        _isPlayerActive.value = true
        _totalDuration.value = song.duration
        _currentTime.value = 0

        // Trigger the playback pill notification system
        triggerPlaybackPill(song)

        val oldPlayer = mediaPlayer
        isCrossfadeTriggeredForCurrent = false
        mediaPlayer = null

        // Stop any active crossfade quickly and completely
        crossfadeJob?.cancel()
        crossfadeJob = null
        val prevFading = fadingOutPlayer
        if (prevFading != null) {
            try {
                if (prevFading.isPlaying) {
                    prevFading.stop()
                }
                prevFading.release()
            } catch (e: Throwable) {}
            fadingOutPlayer = null
        }

        try {
            releaseAudioEffects()
        } catch (e: Throwable) {
            // ignore
        }

        if (!isAuto && oldPlayer != null) {
            try {
                if (oldPlayer.isPlaying) {
                    oldPlayer.stop()
                }
                oldPlayer.release()
            } catch (e: Throwable) {}
        }

        val context = appContext ?: return
        UserHabitTracker.trackSongPlay(context, song)
        val uriStr = song.contentUri
        if (!uriStr.isNullOrEmpty()) {
            scope.launch(Dispatchers.Main) {
                try {
                    val resolvedUri = if (uriStr.startsWith("jiosaavn://")) {
                        val encrypted = uriStr.removePrefix("jiosaavn://")
                        val resolved = withContext(Dispatchers.IO) {
                            com.example.service.OnlineMusicService.resolveJioSaavnUrl(encrypted)
                        }
                        resolved ?: ""
                    } else {
                        uriStr
                    }

                    if (resolvedUri.isEmpty()) {
                        Log.e("MusicPlayerManager", "Resolved URL is empty for $uriStr")
                        try {
                            android.widget.Toast.makeText(context, "URL resolution failed. Loading fallback...", android.widget.Toast.LENGTH_SHORT).show()
                        } catch (t: Throwable) {}
                        val fallbackIdx = (Math.abs(song.title.hashCode()) % 16) + 1
                        val fallbackUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$fallbackIdx.mp3"
                        playSongWithUrl(context, fallbackUrl, song, oldPlayer, isAuto)
                        return@launch
                    }

                    val newPlayer = MediaPlayer()
                    mediaPlayer = newPlayer
                    newPlayer.apply {
                        val headers = if (resolvedUri.contains("saavncdn.com")) {
                            mapOf(
                                "Referer" to "https://www.jiosaavn.com/",
                                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                            )
                        } else null

                        if (headers != null) {
                            setDataSource(context, Uri.parse(resolvedUri), headers)
                        } else {
                            setDataSource(context, Uri.parse(resolvedUri))
                        }

                        setOnPreparedListener { mp ->
                            if (mp != mediaPlayer) {
                                try {
                                    mp.stop()
                                    mp.release()
                                } catch (e: Throwable) {}
                                return@setOnPreparedListener
                            }
                            val durationMs = mp.duration
                            if (durationMs > 0) {
                                _totalDuration.value = durationMs / 1000
                                // Sync current song metadata duration
                                scope.launch {
                                    val currentList = _songs.value.toMutableList()
                                    val activeIdx = _activeIndex.value
                                    if (activeIdx in currentList.indices) {
                                        val currentSong = currentList[activeIdx]
                                        if (currentSong.duration != durationMs / 1000) {
                                            currentList[activeIdx] = currentSong.copy(duration = durationMs / 1000)
                                            _songs.value = currentList
                                        }
                                    }
                                }
                            }
                            if (_isPlaying.value) {
                                mp.start()
                                applyAudioEffects()
                            }
                            // Perform the transition gracefully
                            if (isAuto) {
                                startCrossfade(oldPlayer, mp)
                            } else {
                                try { mp.setVolume(_volume.value, _volume.value) } catch (e: Throwable) {}
                            }
                        }
                        setOnCompletionListener { mp ->
                            if (mp == mediaPlayer && !isCrossfadeTriggeredForCurrent) {
                                playNextSong(isAuto = true)
                            }
                        }
                        setOnErrorListener { mp, what, extra ->
                            if (mp == mediaPlayer) {
                                Log.e("MusicPlayerManager", "MediaPlayer error for $resolvedUri: what=$what, extra=$extra.")
                                if (uriStr != null && !uriStr.startsWith("http") && !uriStr.contains("soundhelix.com") && !uriStr.startsWith("jiosaavn://")) {
                                    Log.w("MusicPlayerManager", "Local media player error, falling back to online stream...")
                                    scope.launch(Dispatchers.Main) {
                                        try {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Streaming \"${song.title}\" from Online Backup...",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        } catch (t: Throwable) {}
                                        
                                        val fallbackIdx = (Math.abs(song.title.hashCode()) % 16) + 1
                                        val fallbackUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$fallbackIdx.mp3"
                                        playSongWithUrl(context, fallbackUrl, song, oldPlayer, isAuto)
                                    }
                                } else {
                                    scope.launch(Dispatchers.Main) {
                                        try {
                                            android.widget.Toast.makeText(
                                                context,
                                                "Stream connection lost. Advancing track...",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        } catch (t: Throwable) {}
                                        delay(800)
                                        if (mp == mediaPlayer) {
                                            playNextSong(isAuto = true)
                                        }
                                    }
                                }
                            }
                            true
                        }
                        prepareAsync()
                    }
                } catch (e: Throwable) {
                    Log.e("MusicPlayerManager", "Error preparing MediaPlayer for $uriStr", e)
                    if (uriStr != null && !uriStr.startsWith("http") && !uriStr.contains("soundhelix.com") && !uriStr.startsWith("jiosaavn://")) {
                        Log.w("MusicPlayerManager", "Exception setting up local file, falling back to online stream...")
                        try {
                            android.widget.Toast.makeText(
                                context,
                                "Streaming \"${song.title}\" from Online Backup...",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } catch (t: Throwable) {}
                        
                        val fallbackIdx = (Math.abs(song.title.hashCode()) % 16) + 1
                        val fallbackUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-$fallbackIdx.mp3"
                        playSongWithUrl(context, fallbackUrl, song, oldPlayer, isAuto)
                    } else {
                        mediaPlayer = null
                        try {
                            oldPlayer?.stop()
                            oldPlayer?.release()
                        } catch (ex: Throwable) {}
                        // Automatically transition to the next song if setup fails, to prevent a hard lock
                        scope.launch(Dispatchers.Main) {
                            try {
                                android.widget.Toast.makeText(
                                    context,
                                    "Playback setup failed. Loading next track...",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } catch (t: Throwable) {}
                            delay(1200)
                            if (mediaPlayer == null) {
                                playNextSong(isAuto = true)
                            }
                        }
                    }
                }
            }
        } else {
            try {
                oldPlayer?.stop()
                oldPlayer?.release()
            } catch (ex: Throwable) {}
        }

        // Add to recently played list (original song log)
        addToRecentlyPlayed(song)

        // Sync to service notification
        triggerServiceUpdate()
    }

    private fun addToRecentlyPlayed(song: Song) {
        val currentLogs = _recentlyPlayed.value.toMutableList()
        // Remove duplicate to bubble up to head
        currentLogs.removeAll { it.title == song.title && it.artist == song.artist }
        currentLogs.add(0, song)
        _recentlyPlayed.value = currentLogs.take(10) // Limit to 10 entries

        // Save to Room DB
        kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val existing = songDao?.getSongData(song.id)
            val isFav = existing?.isFavorite ?: _favorites.value.contains(song.id)
            songDao?.insertOrUpdate(
                com.example.data.room.UserSongData(
                    songId = song.id,
                    title = song.title,
                    artist = song.artist,
                    colorHex = song.colorHex,
                    contentUri = song.contentUri,
                    duration = song.duration,
                    imageUrl = song.imageUrl,
                    isFavorite = isFav,
                    lastPlayedTimestamp = System.currentTimeMillis()
                )
            )
        }
    }

    private fun playSongWithUrl(
        context: Context,
        url: String,
        song: Song,
        oldPlayer: MediaPlayer?,
        isAuto: Boolean
    ) {
        try {
            // Clean up old active player
            val currentMp = mediaPlayer
            if (currentMp != null) {
                try {
                    currentMp.stop()
                    currentMp.release()
                } catch (t: Throwable) {}
            }
            
            val newPlayer = MediaPlayer()
            mediaPlayer = newPlayer
            newPlayer.apply {
                val headers = if (url.contains("saavncdn.com")) {
                    mapOf(
                        "Referer" to "https://www.jiosaavn.com/",
                        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                    )
                } else null

                if (headers != null) {
                    setDataSource(context, Uri.parse(url), headers)
                } else {
                    setDataSource(context, Uri.parse(url))
                }

                setOnPreparedListener { mp ->
                    if (mp != mediaPlayer) {
                        try {
                            mp.stop()
                            mp.release()
                        } catch (e: Throwable) {}
                        return@setOnPreparedListener
                    }
                    val durationMs = mp.duration
                    if (durationMs > 0) {
                        _totalDuration.value = durationMs / 1000
                    }
                    if (_isPlaying.value) {
                        mp.start()
                        applyAudioEffects()
                    }
                    if (isAuto) {
                        startCrossfade(oldPlayer, mp)
                    } else {
                        try { mp.setVolume(_volume.value, _volume.value) } catch (e: Throwable) {}
                    }
                }
                setOnCompletionListener { mp ->
                    if (mp == mediaPlayer && !isCrossfadeTriggeredForCurrent) {
                        playNextSong(isAuto = true)
                    }
                }
                setOnErrorListener { mp, what, extra ->
                    if (mp == mediaPlayer) {
                        Log.e("MusicPlayerManager", "Fallback stream error for $url: what=$what, extra=$extra")
                        scope.launch(Dispatchers.Main) {
                            try {
                                android.widget.Toast.makeText(
                                    context,
                                    "Fallback stream error. Advancing...",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } catch (t: Throwable) {}
                            delay(800)
                            if (mp == mediaPlayer) {
                                playNextSong(isAuto = true)
                            }
                        }
                    }
                    true
                }
                prepareAsync()
            }
        } catch (e: Throwable) {
            mediaPlayer = null
            Log.e("MusicPlayerManager", "Fail to play fallback stream URL $url", e)
            try {
                oldPlayer?.stop()
                oldPlayer?.release()
            } catch (ex: Throwable) {}
            scope.launch {
                delay(1200)
                playNextSong(isAuto = true)
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        val am = audioManager ?: return true
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(true)
                    .setOnAudioFocusChangeListener(audioFocusChangeListener)
                    .build()
                focusRequest = request
                am.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    audioFocusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        } catch (t: Throwable) {
            Log.e("MusicPlayerManager", "Failed requesting audio focus", t)
            true
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusChangeListener)
            }
        } catch (t: Throwable) {
            Log.e("MusicPlayerManager", "Failed abandoning audio focus", t)
        }
    }

    fun togglePlay() {
        val wasPlaying = _isPlaying.value
        setPlaying(!wasPlaying)
    }

    fun setPlaying(playing: Boolean) {
        _isPlaying.value = playing
        try {
            val mp = mediaPlayer
            if (playing) {
                requestAudioFocus()
                if (mp == null) {
                    if (_activeIndex.value == -1 && _songs.value.isNotEmpty()) {
                        _activeIndex.value = 0
                        _totalDuration.value = _songs.value[0].duration
                    }
                    playActiveSong()
                } else {
                    mp.start()
                    applyAudioEffects()
                }
            } else {
                abandonAudioFocus()
                if (mp?.isPlaying == true) {
                    mp.pause()
                }
            }
        } catch (e: Throwable) {
            Log.e("MusicPlayerManager", "Error handling play state change", e)
        }
        triggerServiceUpdate()
    }

    fun playNextSong(isAuto: Boolean = false) {
        val list = _songs.value
        if (list.isEmpty()) return

        if (_activeIndex.value < 0) {
            _activeIndex.value = 0
            _totalDuration.value = list[0].duration
            playActiveSong(isAuto = isAuto)
            return
        }

        if (isAuto && _isSingleLoop.value) {
            // Replay current song for single loop mode (automatic transition only)
            _currentTime.value = 0
            playActiveSong(isAuto = isAuto)
            return
        }

        if (_isShuffle.value && list.size > 1) {
            // Select random next index different from current if possible
            var nextIndex = (0 until list.size).random()
            while (nextIndex == _activeIndex.value) {
                nextIndex = (0 until list.size).random()
            }
            _activeIndex.value = nextIndex
            _totalDuration.value = list[nextIndex].duration
            playActiveSong(isAuto = isAuto)
        } else {
            val nextIndex = (_activeIndex.value + 1) % list.size
            _activeIndex.value = nextIndex
            _totalDuration.value = list[nextIndex].duration
            playActiveSong(isAuto = isAuto)
        }
    }

    fun playPrevSong(isAuto: Boolean = false) {
        val list = _songs.value
        if (list.isEmpty()) return

        if (_activeIndex.value < 0) {
            _activeIndex.value = 0
            _totalDuration.value = list[0].duration
            playActiveSong(isAuto = isAuto)
            return
        }

        if (isAuto && _isSingleLoop.value) {
            // Replay current song for single loop mode
            _currentTime.value = 0
            playActiveSong(isAuto = isAuto)
            return
        }

        if (_isShuffle.value && list.size > 1) {
            // Select random prev index different from current if possible
            var prevIndex = (0 until list.size).random()
            while (prevIndex == _activeIndex.value) {
                prevIndex = (0 until list.size).random()
            }
            _activeIndex.value = prevIndex
            _totalDuration.value = list[prevIndex].duration
            playActiveSong(isAuto = isAuto)
        } else {
            val prevIndex = (_activeIndex.value - 1 + list.size) % list.size
            _activeIndex.value = prevIndex
            _totalDuration.value = list[prevIndex].duration
            playActiveSong(isAuto = isAuto)
        }
    }

    fun setActiveIndex(index: Int, startPlayback: Boolean = true) {
        val list = _songs.value
        if (index == -1) {
            _activeIndex.value = -1
            _isPlaying.value = false
            _isPlayerActive.value = false
            try {
                mediaPlayer?.stop()
                mediaPlayer?.release()
            } catch (e: Throwable) {}
            mediaPlayer = null
            triggerServiceUpdate()
        } else if (index in list.indices) {
            _activeIndex.value = index
            _totalDuration.value = list[index].duration
            if (startPlayback) {
                _isPlaying.value = true
                playActiveSong(isAuto = false)
            } else {
                _isPlayerActive.value = true
                _isPlaying.value = false
                triggerServiceUpdate()
            }
        }
    }

    fun setCurrentTime(secs: Int) {
        val target = secs.coerceIn(0, _totalDuration.value)
        _currentTime.value = target
        
        // If they seek backwards before the crossfade window, reset the trigger
        if (target < _totalDuration.value - 4) {
            isCrossfadeTriggeredForCurrent = false
        }
        
        try {
            mediaPlayer?.seekTo(target * 1000)
        } catch (e: Throwable) {
            // ignore
        }

        // Proactively trigger the transitional crossfade if they seek into the last 4 seconds,
        // rather than waiting up to 500ms for the playback tick loop.
        val durSec = _totalDuration.value
        if (durSec > 5 && target >= durSec - 4 && !isCrossfadeTriggeredForCurrent) {
            isCrossfadeTriggeredForCurrent = true
            Log.d("MusicPlayerManager", "Proactive transition triggered by seek to $target / $durSec")
            scope.launch(Dispatchers.Main) {
                playNextSong(isAuto = true)
            }
        }
    }

    fun toggleFavorite(songId: Int) {
        val currentFavorites = _favorites.value.toMutableSet()
        val isFav = !currentFavorites.contains(songId)
        if (currentFavorites.contains(songId)) {
            currentFavorites.remove(songId)
        } else {
            currentFavorites.add(songId)
        }
        _favorites.value = currentFavorites

        // Update Room DB
        val song = _songs.value.find { it.id == songId } ?: onlineDatabase.find { it.id == songId } ?: _recentlyPlayed.value.find { it.id == songId }
        if (song != null) {
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                val existing = songDao?.getSongData(songId)
                if (existing != null) {
                    songDao?.updateFavorite(songId, isFav)
                } else {
                    songDao?.insertOrUpdate(
                        com.example.data.room.UserSongData(
                            songId = song.id,
                            title = song.title,
                            artist = song.artist,
                            colorHex = song.colorHex,
                            contentUri = song.contentUri,
                            duration = song.duration,
                            imageUrl = song.imageUrl,
                            isFavorite = isFav,
                            lastPlayedTimestamp = 0L
                        )
                    )
                }
            }
        }

        triggerServiceUpdate()
    }

    fun triggerServiceUpdate() {
        val context = appContext ?: return
        try {
            val intent = Intent(context, Class.forName("com.example.service.MusicService")).apply {
                action = "com.example.ACTION_UPDATE_NOTIFICATION"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (e: Throwable) {
            Log.e("MusicPlayerManager", "Could not start MusicService: ${e.localizedMessage}")
        }
    }

    fun closePlayer() {
        _isPlaying.value = false
        _isPlayerActive.value = false
        _activeIndex.value = -1
        crossfadeJob?.cancel()
        crossfadeJob = null

        try {
            fadingOutPlayer?.stop()
            fadingOutPlayer?.release()
        } catch (e: Throwable) {}
        fadingOutPlayer = null

        try {
            releaseAudioEffects()
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (e: Throwable) {
            // ignore
        }
        mediaPlayer = null
        _screen.value = "explore"
        _currentTime.value = 0
        triggerServiceUpdate()
    }

    /**
     * Re-shuffles the player queue to prioritize songs that have NOT been recently played.
     * The currently active song resides untouched at index 0, followed by unplayed songs (shuffled),
     * followed tailward by recently played items ordered oldest-first.
     */
    fun intelligentShuffle() {
        val allSongs = _songs.value
        if (allSongs.isEmpty()) return

        val currentSong = getActiveSong()
        val recentIds = _recentlyPlayed.value.map { it.id }.toSet()

        val otherSongs = allSongs.filter { it.id != currentSong?.id }

        // Filter: not in recently played list at all
        val unplayedPart = otherSongs.filter { !recentIds.contains(it.id) }.shuffled()

        // Filter: recently played, sorted oldest played first (newest played is index 0 in recentlyPlayed, so index is higher for older)
        val playedPart = otherSongs.filter { recentIds.contains(it.id) }
            .sortedByDescending { song ->
                _recentlyPlayed.value.indexOfFirst { it.id == song.id }
            }

        val rebuiltQueue = mutableListOf<Song>()
        if (currentSong != null) {
            rebuiltQueue.add(currentSong)
        }
        rebuiltQueue.addAll(unplayedPart)
        rebuiltQueue.addAll(playedPart)

        _songs.value = rebuiltQueue
        _activeIndex.value = if (currentSong != null) 0 else 0
        
        Log.d("MusicPlayerManager", "Intelligent Shuffle successfully rebuilt the queue with unplayed songs prioritized.")
    }

    /**
     * Plays a custom searched online song directly, resolving original details in the now playing logs.
     */
    fun playOnlineSong(customSong: Song) {
        // Look if the item is already in standard list
        val currentSongsList = _songs.value.toMutableList()
        var matchIndex = currentSongsList.indexOfFirst { it.title.equals(customSong.title, ignoreCase = true) && it.artist.equals(customSong.artist, ignoreCase = true) }
        
        if (matchIndex == -1) {
            // Append virtual custom online song to songs list so the carousel and backstack are seamless
            val nextId = (currentSongsList.maxOfOrNull { it.id } ?: 0) + 1
            val adjustedSong = customSong.copy(id = nextId)
            currentSongsList.add(adjustedSong)
            _songs.value = currentSongsList
            matchIndex = currentSongsList.lastIndex
        }

        _activeIndex.value = matchIndex
        _totalDuration.value = currentSongsList[matchIndex].duration
        _isPlaying.value = true
        playActiveSong()
    }

    /**
     * Unified object-based song selection playback handler.
     * Matches the song against current queue, registers external streams, and manages active index safely.
     */
    fun playSong(song: Song) {
        val currentSongsList = _songs.value.toMutableList()
        // 1. First search by exact ID match
        var matchIndex = currentSongsList.indexOfFirst { it.id == song.id }
        
        // 2. Fallback search by title and artist, or content URI
        if (matchIndex == -1) {
            matchIndex = currentSongsList.indexOfFirst { 
                (it.title.equals(song.title, ignoreCase = true) && it.artist.equals(song.artist, ignoreCase = true)) ||
                (!it.contentUri.isNullOrEmpty() && it.contentUri == song.contentUri)
            }
        }
        
        // 3. If not found in standard list, append it as a virtual song
        if (matchIndex == -1) {
            val nextId = if (song.id > 0 && currentSongsList.none { it.id == song.id }) song.id else (currentSongsList.maxOfOrNull { it.id } ?: 0) + 1
            val adjustedSong = song.copy(id = nextId)
            currentSongsList.add(adjustedSong)
            _songs.value = currentSongsList
            matchIndex = currentSongsList.lastIndex
        }

        _activeIndex.value = matchIndex
        _totalDuration.value = _songs.value[matchIndex].duration
        _isPlaying.value = true
        playActiveSong()
    }
}
