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

enum class PlaybackStatus { IDLE, BUFFERING, PLAYING, PAUSED, ERROR }

object MusicPlayerManager {
    private var mediaPlayer: MediaPlayer? = null
    private var appContext: Context? = null
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    // True when playback was interrupted by a transient focus loss (call,
    // navigation prompt) and should resume by itself when focus returns.
    private var resumeOnFocusGain = false
    private var isDucked = false

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        scope.launch(Dispatchers.Main) {
            when (focusChange) {
                AudioManager.AUDIOFOCUS_LOSS -> {
                    // Another app took audio for good: pause, never auto-resume.
                    resumeOnFocusGain = false
                    isDucked = false
                    if (_isPlaying.value) pauseInternal()
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                    // Phone call / alarm: pause now, resume when it ends.
                    if (_isPlaying.value) {
                        resumeOnFocusGain = true
                        pauseInternal()
                    }
                }
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                    // Short prompt: keep playing quietly instead of pausing.
                    if (_isPlaying.value) {
                        isDucked = true
                        applyEffectiveVolume()
                    }
                }
                AudioManager.AUDIOFOCUS_GAIN -> {
                    if (isDucked) {
                        isDucked = false
                        applyEffectiveVolume()
                    }
                    if (resumeOnFocusGain) {
                        resumeOnFocusGain = false
                        setPlaying(true)
                    }
                }
            }
        }
    }

    private fun applyEffectiveVolume() {
        val effective = if (isDucked) _volume.value * 0.2f else _volume.value
        try {
            mediaPlayer?.setVolume(effective, effective)
        } catch (e: Throwable) {}
    }

    /** Pause without abandoning audio focus, so transient interruptions can resume. */
    private fun pauseInternal() {
        // A Bridge device owns the audio; phone focus changes are irrelevant.
        if (_remoteOwnerName.value != null) return
        _isPlaying.value = false
        if (_playbackStatus.value == PlaybackStatus.PLAYING) {
            _playbackStatus.value = PlaybackStatus.PAUSED
        }
        try {
            if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        } catch (e: Throwable) {}
        saveContinuePosition()
        triggerServiceUpdate()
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

    // --- Spotify-style Up Next queue (explicit, plays before the normal list order) ---
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue = _queue.asStateFlow()

    // Repeat: 0 = off, 1 = repeat all (original wrap-around behaviour), 2 = repeat one.
    private val _repeatMode = MutableStateFlow(1)
    val repeatMode = _repeatMode.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed = _playbackSpeed.asStateFlow()

    // --- Professional playback state: buffering / error / context / A-B loop ---
    private val _playbackStatus = MutableStateFlow(PlaybackStatus.IDLE)
    val playbackStatus = _playbackStatus.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError = _playbackError.asStateFlow()

    /** Where the current track was started from ("Liked Songs", a playlist name...). */
    private val _contextLabel = MutableStateFlow("MuZik")
    val contextLabel = _contextLabel.asStateFlow()

    private val _continueListening = MutableStateFlow<List<ContinueEntry>>(emptyList())
    val continueListening = _continueListening.asStateFlow()

    private val _abLoopStart = MutableStateFlow<Int?>(null)
    val abLoopStart = _abLoopStart.asStateFlow()

    private val _abLoopEnd = MutableStateFlow<Int?>(null)
    val abLoopEnd = _abLoopEnd.asStateFlow()

    private val _streamQualityKbps = MutableStateFlow(PlaybackStore.DEFAULT_QUALITY)
    val streamQualityKbps = _streamQualityKbps.asStateFlow()

    // --- MuZik Bridge playback owner (v1.3) ---
    // Exactly one device owns the audio at a time: this phone (null) or a
    // paired Bridge device such as a laptop browser. While a remote device
    // owns playback, this manager remains the source of truth for song,
    // queue and position, but the phone itself stays silent and every
    // transport command just updates state for the remote device to follow.
    private val _remoteOwnerName = MutableStateFlow<String?>(null)
    val remoteOwnerName = _remoteOwnerName.asStateFlow()
    val isRemoteOwner: Boolean get() = _remoteOwnerName.value != null

    /** Bumped when a seek command must be applied by the remote device. */
    private val _remoteSeekNonce = MutableStateFlow(0)
    val remoteSeekNonce = _remoteSeekNonce.asStateFlow()

    /** Bumped on every track (re)start so Bridge clients reload the stream. */
    private val _trackNonce = MutableStateFlow(0)
    val trackNonce = _trackNonce.asStateFlow()

    /**
     * Hand audio ownership to a Bridge device. The phone pauses immediately
     * (including any crossfade tail) so both devices never play at once;
     * [isPlaying]/[currentTime] keep their values for the remote device to
     * pick up exactly where the phone left off.
     */
    fun handoffToRemote(deviceName: String) {
        crossfadeJob?.cancel()
        crossfadeJob = null
        try {
            fadingOutPlayer?.stop()
            fadingOutPlayer?.release()
        } catch (e: Throwable) {}
        fadingOutPlayer = null
        try {
            if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
        } catch (e: Throwable) {}
        abandonAudioFocus()
        resumeOnFocusGain = false
        isDucked = false
        _remoteOwnerName.value = deviceName.ifBlank { "Bridge device" }
        _playbackStatus.value = if (_isPlaying.value) {
            PlaybackStatus.PLAYING
        } else {
            PlaybackStatus.PAUSED
        }
        saveContinuePosition()
        triggerServiceUpdate()
        Log.d("MusicPlayerManager", "Bridge handoff: now playing on $deviceName")
    }

    /**
     * Take audio ownership back to this phone at the remote device's exact
     * position. [resumePlaying] mirrors whether the remote device was
     * actually playing, so bringing playback back never blasts audio the
     * user had paused.
     */
    fun bringBackToPhone(positionSec: Int, resumePlaying: Boolean) {
        if (_remoteOwnerName.value == null) return
        _remoteOwnerName.value = null
        val song = getActiveSong()
        if (song == null) {
            _isPlaying.value = false
            _playbackStatus.value = PlaybackStatus.IDLE
            triggerServiceUpdate()
            return
        }
        pendingResumeSec = positionSec.coerceAtLeast(0)
        _currentTime.value = pendingResumeSec
        _isPlaying.value = resumePlaying
        _isPlayerActive.value = true
        playActiveSong()
        Log.d(
            "MusicPlayerManager",
            "Bridge bring-back at ${pendingResumeSec}s, playing=$resumePlaying"
        )
    }

    /** Position/state heartbeat from the Bridge device that owns playback. */
    fun remoteHeartbeat(positionSec: Int, durationSec: Int, playing: Boolean) {
        if (_remoteOwnerName.value == null) return
        if (durationSec > 0) _totalDuration.value = durationSec
        _currentTime.value = positionSec.coerceIn(0, _totalDuration.value)
        _isPlaying.value = playing
        if (_playbackStatus.value != PlaybackStatus.ERROR) {
            _playbackStatus.value = if (playing) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.PAUSED
            }
        }
        if (positionSec - lastContinueSaveSec >= 5) {
            lastContinueSaveSec = positionSec
            saveContinuePosition()
        }
    }

    /** The remote device reports its stream failed; surface it honestly. */
    fun remotePlaybackError(reason: String) {
        if (_remoteOwnerName.value == null) return
        _playbackError.value = reason
        _isPlaying.value = false
        _playbackStatus.value = PlaybackStatus.ERROR
        triggerServiceUpdate()
    }

    private var consecutiveFailures = 0
    private var pendingResumeSec = 0
    private var lastContinueSaveSec = -1

    fun setContextLabel(label: String) {
        _contextLabel.value = label.ifBlank { "MuZik" }
    }

    fun setStreamQuality(kbps: Int) {
        if (kbps !in PlaybackStore.SUPPORTED_QUALITIES) return
        _streamQualityKbps.value = kbps
        appContext?.let { PlaybackStore.saveStreamQuality(it, kbps) }
    }

    /** Insert a track to play immediately after the current one. */
    fun playNextInQueue(song: Song) {
        _queue.value = listOf(song) + _queue.value
    }

    fun seekBy(deltaSec: Int) {
        setCurrentTime(_currentTime.value + deltaSec)
    }

    /**
     * A-B loop: first tap marks A at the current position, second tap marks
     * B and looping starts, third tap clears it.
     */
    fun cycleAbLoop() {
        val now = _currentTime.value
        when {
            _abLoopStart.value == null -> {
                _abLoopStart.value = now
                _abLoopEnd.value = null
            }
            _abLoopEnd.value == null -> {
                if (now > (_abLoopStart.value ?: 0) + 1) {
                    _abLoopEnd.value = now
                } else {
                    _abLoopStart.value = now
                }
            }
            else -> clearAbLoop()
        }
    }

    fun clearAbLoop() {
        _abLoopStart.value = null
        _abLoopEnd.value = null
    }

    /** Retry the current track after a stream failure, from the same spot. */
    fun retryPlayback() {
        val song = getActiveSong() ?: return
        consecutiveFailures = 0
        _playbackError.value = null
        _isPlaying.value = true
        pendingResumeSec = _currentTime.value
        playActiveSong()
        Log.d("MusicPlayerManager", "Retrying playback of ${song.title}")
    }

    private fun saveContinuePosition() {
        val context = appContext ?: return
        val song = getActiveSong() ?: return
        val pos = _currentTime.value
        val dur = _totalDuration.value
        val rest = _continueListening.value.filterNot {
            it.song.title.equals(song.title, true) && it.song.artist.equals(song.artist, true)
        }
        _continueListening.value = if (pos >= 15 && dur > 0 && pos < dur - 15) {
            listOf(ContinueEntry(song, pos, dur)) + rest
        } else {
            rest
        }
        PlaybackStore.saveContinueListening(context, _continueListening.value)
    }

    /**
     * One honest failure path for every stream error: never substitute a
     * different song. Skips ahead a limited number of times when there is
     * somewhere to skip to, otherwise stops with a visible error + retry.
     */
    private fun handlePlaybackError(reason: String) {
        if (_remoteOwnerName.value != null) return
        consecutiveFailures += 1
        val hasNext = _queue.value.isNotEmpty() || _songs.value.size > 1
        _playbackError.value = reason
        if (hasNext && consecutiveFailures < 3) {
            _playbackStatus.value = PlaybackStatus.BUFFERING
            scope.launch(Dispatchers.Main) {
                delay(1200)
                playNextSong(isAuto = true)
            }
        } else {
            _isPlaying.value = false
            _playbackStatus.value = PlaybackStatus.ERROR
            triggerServiceUpdate()
        }
    }

    fun setVolume(value: Float) {
        _volume.value = value.coerceIn(0f, 1f)
        applyEffectiveVolume()
    }

    fun toggleSingleLoop() {
        _isSingleLoop.value = !_isSingleLoop.value
        _repeatMode.value = if (_isSingleLoop.value) 2 else 1
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
    }

    fun setQueue(songs: List<Song>) { _queue.value = songs }

    fun addToQueue(song: Song) { _queue.value = _queue.value + song }

    fun removeFromQueue(index: Int) {
        if (index in _queue.value.indices) {
            _queue.value = _queue.value.toMutableList().also { it.removeAt(index) }
        }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val list = _queue.value.toMutableList()
        if (from in list.indices && to in list.indices && from != to) {
            val item = list.removeAt(from)
            list.add(to, item)
            _queue.value = list
        }
    }

    fun clearQueue() { _queue.value = emptyList() }

    fun playQueueItem(index: Int) {
        val list = _queue.value
        if (index !in list.indices) return
        val target = list[index]
        _queue.value = list.drop(index + 1)
        playSong(target)
    }

    fun toggleRepeatMode() {
        // Cycle: repeat all -> repeat one -> off -> repeat all ...
        _repeatMode.value = when (_repeatMode.value) {
            1 -> 2
            2 -> 0
            else -> 1
        }
        _isSingleLoop.value = _repeatMode.value == 2
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed.coerceIn(0.5f, 2.0f)
        applyPlaybackSpeed(mediaPlayer)
    }

    private fun applyPlaybackSpeed(mp: MediaPlayer?) {
        if (mp == null) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                mp.playbackParams = mp.playbackParams.setSpeed(_playbackSpeed.value)
            }
        } catch (e: Throwable) {
            Log.w("MusicPlayerManager", "Playback speed not applied: ${e.localizedMessage}")
        }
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

    fun initialize(context: Context) {
        appContext = context.applicationContext
        audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (isInitialized) return
        isInitialized = true
        _streamQualityKbps.value = PlaybackStore.loadStreamQuality(context)
        _recentlyPlayed.value = PlaybackStore.loadRecentlyPlayed(context)
        _continueListening.value = PlaybackStore.loadContinueListening(context)
        
        // Register Noisy Receiver to pause when headphones are disconnected
        try {
            val filter = android.content.IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            context.applicationContext.registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    if (_isPlaying.value && _remoteOwnerName.value == null) {
                        setPlaying(false)
                    }
                }
            }, filter)
        } catch (t: Throwable) {
            Log.e("MusicPlayerManager", "Failed to register AUDIO_BECOMING_NOISY receiver", t)
        }
        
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
                        if (_playbackStatus.value == PlaybackStatus.BUFFERING) {
                            _playbackStatus.value = PlaybackStatus.PLAYING
                        }
                        // A-B loop boundary.
                        val abEnd = _abLoopEnd.value
                        val abStart = _abLoopStart.value
                        if (abEnd != null && abStart != null && posSec >= abEnd) {
                            try { mp.seekTo(abStart * 1000) } catch (e: Throwable) {}
                            _currentTime.value = abStart
                        }
                        // Persist resume position roughly every 5 seconds.
                        if (posSec - lastContinueSaveSec >= 5) {
                            lastContinueSaveSec = posSec
                            saveContinuePosition()
                        }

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
                } else if (_isPlaying.value && _remoteOwnerName.value == null) {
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

        // Always use virtualization/simulation to manipulate display states.
        // We do not instantiate hardware-backed BassBoost and Equalizer objects
        // to prevent AppOps permission blocks (CONTROL_AUDIO / CONTROL_AUDIO_PARTIAL)
        // and attributionTag warnings on cloud hosted Android emulators.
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
        val resumeSec = pendingResumeSec
        pendingResumeSec = 0
        _currentTime.value = resumeSec
        lastContinueSaveSec = resumeSec
        clearAbLoop()
        _playbackError.value = null
        _playbackStatus.value = if (_isPlaying.value) {
            PlaybackStatus.BUFFERING
        } else {
            PlaybackStatus.PAUSED
        }

        _trackNonce.value += 1
        if (_remoteOwnerName.value != null) {
            // A Bridge device owns the audio: track state only, stay silent.
            // The remote client sees the new trackNonce and loads the stream.
            try {
                if (mediaPlayer?.isPlaying == true) mediaPlayer?.pause()
            } catch (e: Throwable) {}
            _playbackStatus.value = if (_isPlaying.value) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.PAUSED
            }
            appContext?.let { UserHabitTracker.trackSongPlay(it, song) }
            addToRecentlyPlayed(song)
            triggerServiceUpdate()
            return
        }

        requestAudioFocus()
        triggerPlaybackPill(song)

        val oldPlayer = mediaPlayer
        isCrossfadeTriggeredForCurrent = false
        mediaPlayer = null

        crossfadeJob?.cancel()
        crossfadeJob = null
        val prevFading = fadingOutPlayer
        if (prevFading != null) {
            try {
                if (prevFading.isPlaying) prevFading.stop()
                prevFading.release()
            } catch (e: Throwable) {}
            fadingOutPlayer = null
        }
        try {
            releaseAudioEffects()
        } catch (e: Throwable) {}

        if (!isAuto && oldPlayer != null) {
            try {
                if (oldPlayer.isPlaying) oldPlayer.stop()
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
                        withContext(Dispatchers.IO) {
                            com.example.service.OnlineMusicService.resolveJioSaavnUrl(
                                encrypted, _streamQualityKbps.value
                            )
                        } ?: ""
                    } else {
                        uriStr
                    }

                    if (resolvedUri.isEmpty()) {
                        Log.e("MusicPlayerManager", "Stream URL resolution failed for ${song.title}")
                        handlePlaybackError(
                            "Couldn't load \"${song.title}\". Check your connection and try again."
                        )
                        return@launch
                    }

                    val newPlayer = MediaPlayer()
                    mediaPlayer = newPlayer
                    newPlayer.apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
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
                            consecutiveFailures = 0
                            val durationMs = mp.duration
                            if (durationMs > 0) {
                                _totalDuration.value = durationMs / 1000
                                val currentList = _songs.value.toMutableList()
                                val activeIdx = _activeIndex.value
                                if (activeIdx in currentList.indices &&
                                    currentList[activeIdx].duration != durationMs / 1000
                                ) {
                                    currentList[activeIdx] =
                                        currentList[activeIdx].copy(duration = durationMs / 1000)
                                    _songs.value = currentList
                                }
                            }
                            if (resumeSec > 0 && resumeSec < _totalDuration.value - 5) {
                                try { mp.seekTo(resumeSec * 1000) } catch (e: Throwable) {}
                            }
                            if (_isPlaying.value) {
                                mp.start()
                                _playbackStatus.value = PlaybackStatus.PLAYING
                                applyPlaybackSpeed(mp)
                                applyAudioEffects()
                            } else {
                                _playbackStatus.value = PlaybackStatus.PAUSED
                            }
                            if (isAuto) {
                                startCrossfade(oldPlayer, mp)
                            } else {
                                applyEffectiveVolume()
                            }
                            triggerServiceUpdate()
                        }
                        setOnInfoListener { mp, what, _ ->
                            if (mp == mediaPlayer) {
                                when (what) {
                                    MediaPlayer.MEDIA_INFO_BUFFERING_START ->
                                        if (_isPlaying.value) {
                                            _playbackStatus.value = PlaybackStatus.BUFFERING
                                        }
                                    MediaPlayer.MEDIA_INFO_BUFFERING_END ->
                                        if (_isPlaying.value) {
                                            _playbackStatus.value = PlaybackStatus.PLAYING
                                        }
                                }
                            }
                            true
                        }
                        setOnCompletionListener { mp ->
                            if (mp == mediaPlayer && !isCrossfadeTriggeredForCurrent) {
                                saveContinuePosition()
                                playNextSong(isAuto = true)
                            }
                        }
                        setOnErrorListener { mp, what, extra ->
                            if (mp == mediaPlayer) {
                                Log.e(
                                    "MusicPlayerManager",
                                    "MediaPlayer error for ${song.title}: what=$what, extra=$extra"
                                )
                                handlePlaybackError(
                                    "Playback of \"${song.title}\" failed. " +
                                        "Check your connection and try again."
                                )
                            }
                            true
                        }
                        prepareAsync()
                    }
                } catch (e: Throwable) {
                    Log.e("MusicPlayerManager", "Error preparing MediaPlayer for ${song.title}", e)
                    handlePlaybackError(
                        "Playback of \"${song.title}\" failed. Check your connection and try again."
                    )
                }
            }
        } else {
            try {
                oldPlayer?.stop()
                oldPlayer?.release()
            } catch (ex: Throwable) {}
            _playbackStatus.value = if (_isPlaying.value) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.PAUSED
            }
        }

        addToRecentlyPlayed(song)
        triggerServiceUpdate()
    }

    private fun addToRecentlyPlayed(song: Song) {
        val currentLogs = _recentlyPlayed.value.toMutableList()
        // Remove duplicate to bubble up to head
        currentLogs.removeAll { it.title == song.title && it.artist == song.artist }
        currentLogs.add(0, song)
        _recentlyPlayed.value = currentLogs.take(20)
        appContext?.let { PlaybackStore.saveRecentlyPlayed(it, _recentlyPlayed.value) }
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
        if (_remoteOwnerName.value != null) {
            // Phone acts as a remote control for the Bridge device.
            if (playing) _playbackError.value = null
            _isPlaying.value = playing
            _playbackStatus.value = if (playing) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.PAUSED
            }
            if (!playing) saveContinuePosition()
            triggerServiceUpdate()
            return
        }
        if (playing && _playbackStatus.value == PlaybackStatus.ERROR) {
            retryPlayback()
            return
        }
        _isPlaying.value = playing
        try {
            val mp = mediaPlayer
            if (playing) {
                resumeOnFocusGain = false
                requestAudioFocus()
                if (mp == null) {
                    if (_activeIndex.value == -1 && _songs.value.isNotEmpty()) {
                        _activeIndex.value = 0
                        _totalDuration.value = _songs.value[0].duration
                    }
                    playActiveSong()
                } else {
                    mp.start()
                    _playbackStatus.value = PlaybackStatus.PLAYING
                    applyAudioEffects()
                }
            } else {
                // User-initiated pause: no auto-resume, remember the spot.
                resumeOnFocusGain = false
                if (mp?.isPlaying == true) {
                    mp.pause()
                }
                if (_playbackStatus.value != PlaybackStatus.ERROR) {
                    _playbackStatus.value = PlaybackStatus.PAUSED
                }
                saveContinuePosition()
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

        // Explicit Up Next queue wins over shuffle/list order (Spotify behaviour).
        if (_queue.value.isNotEmpty()) {
            val nextQueued = _queue.value.first()
            _queue.value = _queue.value.drop(1)
            playSong(nextQueued)
            return
        }

        // Repeat off: stop after the last track instead of wrapping around.
        if (isAuto && _repeatMode.value == 0 && !_isShuffle.value &&
            _activeIndex.value >= list.size - 1
        ) {
            val remainingMs = ((_totalDuration.value - _currentTime.value).coerceAtLeast(0)) * 1000L
            val endingSongId = getActiveSong()?.id
            scope.launch {
                delay(remainingMs)
                if (getActiveSong()?.id == endingSongId && _queue.value.isEmpty()) {
                    setPlaying(false)
                    _currentTime.value = 0
                }
            }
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

        if (!isAuto && _currentTime.value > 3 && getActiveSong() != null) {
            setCurrentTime(0)
            if (!_isPlaying.value) setPlaying(true)
            return
        }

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
            _remoteOwnerName.value = null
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
        if (_remoteOwnerName.value != null) {
            // Tell the Bridge device to seek; it confirms via heartbeat.
            _remoteSeekNonce.value += 1
            triggerServiceUpdate()
            return
        }

        // If they seek backwards before the crossfade window, reset the trigger
        if (target < _totalDuration.value - 4) {
            isCrossfadeTriggeredForCurrent = false
        }
        
        try {
            mediaPlayer?.seekTo(target * 1000)
        } catch (e: Throwable) {
            // ignore
        }

        triggerServiceUpdate()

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
        if (currentFavorites.contains(songId)) {
            currentFavorites.remove(songId)
        } else {
            currentFavorites.add(songId)
        }
        _favorites.value = currentFavorites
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
        _remoteOwnerName.value = null
        saveContinuePosition()
        abandonAudioFocus()
        resumeOnFocusGain = false
        isDucked = false
        clearAbLoop()
        _playbackError.value = null
        _playbackStatus.value = PlaybackStatus.IDLE
        _queue.value = emptyList()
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
    fun playSong(song: Song, resumeAtSec: Int = 0) {
        pendingResumeSec = resumeAtSec.coerceAtLeast(0)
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
