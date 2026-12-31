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

    /**
     * Bumped on EVERY play request / stop / handoff (v1.5.1). Async
     * prepare work captures its generation and must still be current
     * before it may create or start a player — see PlaybackGate. This is
     * what stops a stale local prepare from starting underneath a newer
     * online song and becoming an unstoppable ghost.
     */
    private var playbackGeneration = 0

    // v1.7.1 instant seek: while a seek is in flight, the 500ms ticker
    // must not overwrite the target with the old position.
    @Volatile private var seekTargetSec: Int? = null
    @Volatile private var seekStartedAtMs: Long = 0L

    private fun stopAndRelease(mp: MediaPlayer?) {
        if (mp == null) return
        try { if (mp.isPlaying) mp.stop() } catch (e: Throwable) {}
        try { mp.release() } catch (e: Throwable) {}
    }

    /** Kill the crossfade tail so pause/stop means total silence. */
    private fun killFadingPlayer() {
        crossfadeJob?.cancel()
        crossfadeJob = null
        stopAndRelease(fadingOutPlayer)
        fadingOutPlayer = null
    }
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
        killFadingPlayer()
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

    // --- Up Next queue (explicit, plays before the normal list order) ---
    private val _queue = MutableStateFlow<List<Song>>(emptyList())
    val queue = _queue.asStateFlow()

    // Repeat: 0 = off, 1 = repeat all (original wrap-around behaviour), 2 = repeat one.
    private val _repeatMode = MutableStateFlow(0) // off by default: sequential, stops at list end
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
        playbackGeneration++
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
    /** Shuffle back-history so Previous returns to the song actually heard. */
    private val shuffleHistory = ArrayDeque<Int>()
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
        val (a, b) = QueueLogic.cycleAbLoop(_abLoopStart.value, _abLoopEnd.value, _currentTime.value)
        _abLoopStart.value = a
        _abLoopEnd.value = b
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
        appContext?.let { CrashLog.log(it, "Playback error: $reason (song=${getActiveSong()?.title})") }
        if (hasNext && consecutiveFailures < 3) {
            _playbackStatus.value = PlaybackStatus.BUFFERING
            val failedSongId = getActiveSong()?.id
            val failureToken = consecutiveFailures
            scope.launch(Dispatchers.Main) {
                delay(1200)
                // Only auto-skip if nothing changed meanwhile: user may have
                // paused, retried, or picked another song during the delay.
                if (getActiveSong()?.id == failedSongId &&
                    consecutiveFailures == failureToken &&
                    _playbackStatus.value == PlaybackStatus.BUFFERING
                ) {
                    playNextSong(isAuto = true)
                }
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
        _repeatMode.value = if (_isSingleLoop.value) 2 else 0
    }

    fun toggleShuffle() {
        _isShuffle.value = !_isShuffle.value
    }

    /** Explicit shuffle state. Sequential playback is the default everywhere;
     *  shuffle turns on only when the user taps a shuffle control. */
    fun setShuffle(enabled: Boolean) {
        _isShuffle.value = enabled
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
        // Cycle: off -> repeat all -> repeat one -> off ...
        _repeatMode.value = QueueLogic.nextRepeatMode(_repeatMode.value)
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
            com.example.service.FloatingSongPopup.dismiss()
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

    fun dismissPill() {
        pillDismissJob?.cancel()
        _inAppPillVisible.value = false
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
            // Floating song popup when the user enabled it and granted
            // "Display over other apps"; otherwise the song-change
            // notification remains the fallback.
            val context = appContext
            val popupShown = context != null &&
                com.example.service.FloatingSongPopup.show(context, song)
            if (!popupShown) showSystemPill(song)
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
            _songs.value = emptyList() // honest empty library until the user adds music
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
                        if (InstantSwitchPolicy.acceptTickerPosition(
                                seekTargetSec, seekStartedAtMs, posSec,
                                System.currentTimeMillis()
                            )
                        ) {
                            _currentTime.value = posSec
                            if (seekTargetSec != null &&
                                kotlin.math.abs(posSec - (seekTargetSec ?: posSec)) <= 1
                            ) seekTargetSec = null
                        }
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
                        if (durSec > 5 && posSec >= durSec - 4 && !isCrossfadeTriggeredForCurrent &&
                            QueueLogic.hasAutoNext(
                                _songs.value.size, _activeIndex.value, _isShuffle.value,
                                _repeatMode.value, _queue.value.isNotEmpty()
                            )
                        ) {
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
        val activeId = getActiveSong()?.id
        _songs.value = songList // empty stays honestly empty
        shuffleHistory.clear()
        if (songList.isEmpty()) {
            _activeIndex.value = -1
            return
        }
        // Keep pointing at the same song if it survived the list change;
        // otherwise clamp to a safe index instead of a random song.
        val preserved = if (activeId != null) songList.indexOfFirst { it.id == activeId } else -1
        _activeIndex.value = when {
            preserved >= 0 -> preserved
            _activeIndex.value in songList.indices -> _activeIndex.value
            else -> 0
        }
        _totalDuration.value = songList[_activeIndex.value].duration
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
        val generation = ++playbackGeneration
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
            killFadingPlayer()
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

        // v1.7.1: manual switch silences the old song IMMEDIATELY, before
        // any pill/service/habit work — no previous-song tail on tap.
        // Auto (natural-end) transitions keep the crossfade.
        if (!isAuto) {
            killFadingPlayer()
            stopAndRelease(mediaPlayer)
            mediaPlayer = null
            seekTargetSec = null
            if (_isPlaying.value) _playbackStatus.value = PlaybackStatus.BUFFERING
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

                    if (!PlaybackGate.isCurrent(generation, playbackGeneration)) {
                        // A newer song/stop superseded this request while
                        // the stream URL resolved. Never create a player.
                        return@launch
                    }
                    if (resolvedUri.isEmpty()) {
                        Log.e("MusicPlayerManager", "Stream URL resolution failed for ${song.title}")
                        handlePlaybackError(
                            "Couldn't load \"${song.title}\". Check your connection and try again."
                        )
                        return@launch
                    }

                    // One engine only: anything still referenced here is a
                    // stale player from an older request. Kill it before
                    // the new one takes ownership.
                    stopAndRelease(mediaPlayer)
                    mediaPlayer = null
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
                            if (mp != mediaPlayer ||
                                !PlaybackGate.isCurrent(generation, playbackGeneration)
                            ) {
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
                            if (PlaybackGate.shouldStart(
                                    generation, playbackGeneration,
                                    _isPlaying.value, _remoteOwnerName.value != null
                                )
                            ) {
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
                            preResolveUpcoming()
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
                            if (mp == mediaPlayer &&
                                PlaybackGate.isCurrent(generation, playbackGeneration) &&
                                !isCrossfadeTriggeredForCurrent
                            ) {
                                saveContinuePosition()
                                playNextSong(isAuto = true)
                            }
                        }
                        setOnErrorListener { mp, what, extra ->
                            if (mp == mediaPlayer &&
                                PlaybackGate.isCurrent(generation, playbackGeneration)
                            ) {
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
                        setOnSeekCompleteListener { mp ->
                            if (mp == mediaPlayer) {
                                seekTargetSec = null
                                try { _currentTime.value = mp.currentPosition / 1000 } catch (e: Throwable) {}
                                if (_isPlaying.value) {
                                    _playbackStatus.value = PlaybackStatus.PLAYING
                                }
                            }
                        }
                        prepareAsync()
                    }
                } catch (e: Throwable) {
                    if (!PlaybackGate.isCurrent(generation, playbackGeneration)) {
                        return@launch
                    }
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
                    // A pause during crossfade cancels the fade job; make
                    // sure the surviving player is back at full volume.
                    applyEffectiveVolume()
                    applyAudioEffects()
                }
            } else {
                // User-initiated pause: no auto-resume, remember the spot.
                // Silence EVERY engine, including a crossfade tail.
                killFadingPlayer()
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

    /**
     * v1.7.1: while the current song plays, resolve the next song's stream
     * URL in the background (cached 5 min in OnlineMusicService) so tapping
     * Next skips the auth-token network round-trip entirely.
     */
    private fun preResolveUpcoming() {
        val candidates = mutableListOf<Song>()
        _queue.value.firstOrNull()?.let { candidates.add(it) }
        val list = _songs.value
        val idx = _activeIndex.value
        if (list.isNotEmpty() && idx in list.indices) {
            val nextIdx = when {
                idx + 1 < list.size -> idx + 1
                _repeatMode.value != 0 -> 0
                else -> -1
            }
            if (nextIdx in list.indices && nextIdx != idx) candidates.add(list[nextIdx])
            if (idx - 1 >= 0) candidates.add(list[idx - 1])
        }
        val quality = _streamQualityKbps.value
        // Also warm next-track artwork so Next never shows a blank cover.
        appContext?.let { ctx ->
            candidates.forEach { song ->
                scope.launch(Dispatchers.IO) {
                    try {
                        com.example.ui.components.ArtworkLoader.prefetch(ctx, song.imageUrl, 500)
                    } catch (e: Throwable) {}
                }
            }
        }
        candidates.distinctBy { it.contentUri }.forEach { song ->
            val uri = song.contentUri ?: return@forEach
            if (uri.startsWith("jiosaavn://")) {
                scope.launch(Dispatchers.IO) {
                    try {
                        com.example.service.OnlineMusicService.resolveJioSaavnUrl(
                            uri.removePrefix("jiosaavn://"), quality
                        )
                    } catch (e: Throwable) {}
                }
            }
        }
    }

    fun playNextSong(isAuto: Boolean = false) {
        // Explicit Up Next queue wins over shuffle/list order, and works
        // even when the main list is empty.
        if (_queue.value.isNotEmpty() && !(isAuto && _isSingleLoop.value)) {
            val nextQueued = _queue.value.first()
            _queue.value = _queue.value.drop(1)
            playSong(nextQueued)
            return
        }
        val list = _songs.value
        if (list.isEmpty()) return
        val nextIndex = QueueLogic.nextIndex(
            size = list.size,
            current = _activeIndex.value,
            shuffle = _isShuffle.value,
            repeatMode = _repeatMode.value,
            isAuto = isAuto
        )
        if (nextIndex == null) {
            // Repeat off + end of list: stop cleanly, keep last song loaded.
            setPlaying(false)
            _currentTime.value = 0
            saveContinuePosition()
            return
        }
        if (_isShuffle.value && _activeIndex.value in list.indices &&
            nextIndex != _activeIndex.value
        ) {
            shuffleHistory.addLast(_activeIndex.value)
            if (shuffleHistory.size > 100) shuffleHistory.removeFirst()
        }
        _activeIndex.value = nextIndex
        _totalDuration.value = list[nextIndex].duration
        playActiveSong(isAuto = isAuto)
    }

    fun playPrevSong(isAuto: Boolean = false) {
        val list = _songs.value
        if (list.isEmpty()) return

        if (!isAuto && _currentTime.value > 3 && getActiveSong() != null) {
            setCurrentTime(0)
            if (!_isPlaying.value) setPlaying(true)
            return
        }
        if (isAuto && _isSingleLoop.value) {
            _currentTime.value = 0
            playActiveSong(isAuto = isAuto)
            return
        }
        // Shuffle: Previous goes back through what was actually heard.
        if (_isShuffle.value) {
            while (shuffleHistory.isNotEmpty()) {
                val prev = shuffleHistory.removeLast()
                if (prev in list.indices && prev != _activeIndex.value) {
                    _activeIndex.value = prev
                    _totalDuration.value = list[prev].duration
                    playActiveSong(isAuto = isAuto)
                    return
                }
            }
        }
        val prevIndex = QueueLogic.prevIndex(
            size = list.size,
            current = _activeIndex.value,
            shuffle = _isShuffle.value
        ) ?: return
        _activeIndex.value = prevIndex
        _totalDuration.value = list[prevIndex].duration
        playActiveSong(isAuto = isAuto)
    }

    fun setActiveIndex(index: Int, startPlayback: Boolean = true) {
        val list = _songs.value
        if (index == -1) {
            playbackGeneration++
            killFadingPlayer()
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
        
        seekTargetSec = target
        seekStartedAtMs = System.currentTimeMillis()
        try {
            val mp = mediaPlayer
            if (mp != null) {
                if (_isPlaying.value) _playbackStatus.value = PlaybackStatus.BUFFERING
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    // Closest sync frame: audio resumes at the new spot
                    // fast instead of decoding to the exact sample.
                    mp.seekTo((target * 1000).toLong(), MediaPlayer.SEEK_CLOSEST_SYNC)
                } else {
                    mp.seekTo(target * 1000)
                }
            } else {
                seekTargetSec = null
            }
        } catch (e: Throwable) {
            seekTargetSec = null
        }

        triggerServiceUpdate()

        // Proactively trigger the transitional crossfade if they seek into the last 4 seconds,
        // rather than waiting up to 500ms for the playback tick loop.
        val durSec = _totalDuration.value
        if (durSec > 5 && target >= durSec - 4 && !isCrossfadeTriggeredForCurrent &&
            QueueLogic.hasAutoNext(
                _songs.value.size, _activeIndex.value, _isShuffle.value,
                _repeatMode.value, _queue.value.isNotEmpty()
            )
        ) {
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
        playbackGeneration++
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
