package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.provider.MediaStore
import android.content.ContentUris
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.media.MediaScannerConnection
import com.example.BuildConfig
import com.example.data.Song
import com.example.data.MusicPlayerManager
import com.example.service.AirGesture
import com.example.service.AirGestureManager
import com.example.service.GeminiMoodService
import com.example.service.MoodRecommendation
import com.example.service.OnlineMusicService
import com.example.ui.theme.PlayerTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

class MusicPlayerViewModel(application: Application) : AndroidViewModel(application) {

    // Theme state
    private val sharedPrefs = application.getSharedPreferences("PlayerPrefs", Context.MODE_PRIVATE)
    private val _currentPlayerTheme = MutableStateFlow(
        try {
            PlayerTheme.valueOf(sharedPrefs.getString("app_theme", PlayerTheme.LIGHT.name) ?: PlayerTheme.LIGHT.name)
        } catch (e: Exception) {
            PlayerTheme.LIGHT
        }
    )
    val currentPlayerTheme = _currentPlayerTheme.asStateFlow()

    fun setPlayerTheme(theme: PlayerTheme) {
        _currentPlayerTheme.value = theme
        sharedPrefs.edit().putString("app_theme", theme.name).apply()
    }

    // Music playback state routed from MusicPlayerManager
    val screen = MusicPlayerManager.screen
    val songs = MusicPlayerManager.songs
    val recentlyPlayed = MusicPlayerManager.recentlyPlayed
    val permissionGranted = MusicPlayerManager.permissionGranted
    val activeIndex = MusicPlayerManager.activeIndex
    val isPlaying = MusicPlayerManager.isPlaying
    val currentTime = MusicPlayerManager.currentTime
    val totalDuration = MusicPlayerManager.totalDuration
    val favorites = MusicPlayerManager.favorites
    val searchQuery = MusicPlayerManager.searchQuery
    val isPlayerActive = MusicPlayerManager.isPlayerActive
    val inAppPillVisible = MusicPlayerManager.inAppPillVisible
    val currentPillSong = MusicPlayerManager.currentPillSong
    val isSingleLoop = MusicPlayerManager.isSingleLoop
    val isShuffle = MusicPlayerManager.isShuffle
    val volume = MusicPlayerManager.volume

    // Download states flow
    private val _downloadStates = MutableStateFlow<Map<Int, String>>(emptyMap())
    val downloadStates = _downloadStates.asStateFlow()

    // Audio adjustments bridging
    val bassBoostPower = MusicPlayerManager.bassBoostPower
    val trebleClarityPower = MusicPlayerManager.trebleClarityPower
    val vocalPresencePower = MusicPlayerManager.vocalPresencePower
    val spatialReverbPower = MusicPlayerManager.spatialReverbPower
    val isEffectsEnabled = MusicPlayerManager.isEffectsEnabled

    fun setBassBoostPower(value: Float) {
        MusicPlayerManager.setBassBoostPower(value)
    }

    fun setTrebleClarityPower(value: Float) {
        MusicPlayerManager.setTrebleClarityPower(value)
    }

    fun setVocalPresencePower(value: Float) {
        MusicPlayerManager.setVocalPresencePower(value)
    }

    fun setSpatialReverbPower(value: Float) {
        MusicPlayerManager.setSpatialReverbPower(value)
    }

    fun setEffectsEnabled(enabled: Boolean) {
        MusicPlayerManager.setEffectsEnabled(enabled)
    }

    fun setVolume(value: Float) {
        MusicPlayerManager.setVolume(value)
    }

    fun triggerIntelligentShuffle() {
        MusicPlayerManager.intelligentShuffle()
    }

    // Firebase state
    private var firebaseApp: FirebaseApp? = null
    private var firebaseAuth: FirebaseAuth? = null
    private var databaseReference: DatabaseReference? = null

    private val _isFirebaseEnabled = MutableStateFlow(false)
    val isFirebaseEnabled = _isFirebaseEnabled.asStateFlow()

    private val _firebaseStatus = MutableStateFlow("Initializing...")
    val firebaseStatus = _firebaseStatus.asStateFlow()

    private val _userEmail = MutableStateFlow<String?>(null)
    val userEmail = _userEmail.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError = _authError.asStateFlow()

    private val _isAuthLoading = MutableStateFlow(false)
    val isAuthLoading = _isAuthLoading.asStateFlow()

    // Smart Mood-based Filter States using Gemini API
    private val _moodGreeting = MutableStateFlow<String?>(null)
    val moodGreeting = _moodGreeting.asStateFlow()

    private val _moodRecommendations = MutableStateFlow<List<MoodRecommendation>>(emptyList())
    val moodRecommendations = _moodRecommendations.asStateFlow()

    private val _isMoodLoading = MutableStateFlow(false)
    val isMoodLoading = _isMoodLoading.asStateFlow()

    private val _selectedMoodFilter = MutableStateFlow<MoodRecommendation?>(null)
    val selectedMoodFilter = _selectedMoodFilter.asStateFlow()

    // Real-time online streaming states
    private val _onlineSearchResults = MutableStateFlow<List<Song>>(emptyList())
    val onlineSearchResults = _onlineSearchResults.asStateFlow()

    private val _isOnlineSearching = MutableStateFlow(false)
    val isOnlineSearching = _isOnlineSearching.asStateFlow()

    private var searchJob: Job? = null
    
    private val airGestureManager: AirGestureManager

    init {
        // Initialize Music Player Manager with Context
        MusicPlayerManager.initialize(application)
        initializeFirebase(application)
        
        // Restore login session from private preferences if not already restored by Firebase Auth
        if (_userEmail.value == null) {
            val savedEmail = sharedPrefs.getString("user_email", null)
            if (!savedEmail.isNullOrEmpty()) {
                _userEmail.value = savedEmail
            }
        }
        
        checkAndLoadSongs(application)
        fetchGeminiMoodSuggestions()
        
        // Initialize Gesture Managers
        airGestureManager = AirGestureManager(application)
        
        airGestureManager.startListening()
        
        viewModelScope.launch {
            airGestureManager.onGestureDetected.collect { gesture ->
                when (gesture) {
                    AirGesture.SINGLE_WAVE -> playNextSong()
                    AirGesture.DOUBLE_WAVE -> playPrevSong()
                    AirGesture.HOVER_PAUSE -> togglePlay()
                    AirGesture.COVER_MUTE -> {
                        // Toggle mute by setting volume to 0 or restoring
                        if (volume.value > 0f) {
                            sharedPrefs.edit().putFloat("last_vol", volume.value).apply()
                            setVolume(0f)
                        } else {
                            val last = sharedPrefs.getFloat("last_vol", 0.5f)
                            setVolume(last)
                        }
                    }
                }
            }
        }


        // Observe search query to fetch matching streams from online music API
        viewModelScope.launch {
            searchQuery.collect { query ->
                searchJob?.cancel()
                if (query.isBlank()) {
                    _onlineSearchResults.value = emptyList()
                    _isOnlineSearching.value = false
                } else {
                    searchJob = launch {
                        _isOnlineSearching.value = true
                        delay(600) // debounce API requests
                        try {
                            val results = OnlineMusicService.searchSongs(query)
                            _onlineSearchResults.value = results
                        } catch (t: Throwable) {
                            Log.e("MusicPlayerVM", "Failed fetching online music matches", t)
                            _onlineSearchResults.value = emptyList()
                        } finally {
                            _isOnlineSearching.value = false
                        }
                    }
                }
            }
        }
    }

    fun setPermissionGranted(granted: Boolean) {
        MusicPlayerManager.setPermissionGranted(granted)
    }

    fun checkAndLoadSongs(context: Context) {
        val hasPermission = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        MusicPlayerManager.setPermissionGranted(hasPermission)
        if (hasPermission) {
            loadSongsFromDevice(context)
        } else {
            // Manager automatically sets mock streams
            MusicPlayerManager.setSongs(emptyList())
        }
    }

    fun loadSongsFromDevice(context: Context) {
        val tempSongs = mutableListOf<Song>()
        val contentResolver = context.contentResolver
        
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        
        val uri = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID
        )
        
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        
        try {
            val cursor = contentResolver.query(
                uri,
                projection,
                selection,
                null,
                sortOrder
            )
            
            cursor?.use { c ->
                val idColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durationColumn = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val albumIdColumn = c.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                
                val beautifulColors = listOf("#C8C8D0", "#D4C5A0", "#2A2A2A", "#888888", "#8B4040", "#A0A8B8", "#606070", "#1A1A1A", "#4A6E8A", "#6C5B7B")
                
                var localId = 1
                while (c.moveToNext()) {
                    val title = c.getString(titleColumn) ?: "Unknown Track"
                    val artist = c.getString(artistColumn) ?: "Unknown Artist"
                    val id = c.getLong(idColumn)
                    val albumId = if (albumIdColumn != -1) c.getLong(albumIdColumn) else -1L
                    
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()
                    
                    val cleanTitle = title.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                    val cleanArtist = artist.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                    val localCoverFile = java.io.File(context.filesDir, "${cleanTitle}_${cleanArtist}.jpg")
                    
                    var artworkUri = if (localCoverFile.exists()) {
                        "file://" + localCoverFile.absolutePath
                    } else null
                    
                    if (artworkUri == null) {
                        try {
                            val retriever = android.media.MediaMetadataRetriever()
                            retriever.setDataSource(context, Uri.parse(contentUri))
                            val artBytes = retriever.embeddedPicture
                            retriever.release()
                            if (artBytes != null) {
                                val imgFile = java.io.File(context.filesDir, "${cleanTitle}_${cleanArtist}_embedded.jpg")
                                java.io.FileOutputStream(imgFile).use { out ->
                                    out.write(artBytes)
                                }
                                artworkUri = "file://" + imgFile.absolutePath
                            }
                        } catch (e: Exception) {
                            Log.e("MusicPlayerVM", "Failed to extract embedded art for $title", e)
                        }
                    }
                    
                    if (artworkUri == null && albumId != -1L) {
                        artworkUri = ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    }
                    
                    val durationMs = if (durationColumn != -1) c.getLong(durationColumn) else 169000L
                    val durationSecs = if (durationMs > 0) (durationMs / 1000).toInt() else 169
                    
                    val colorHex = beautifulColors[(title.hashCode() and 0x7FFFFFFF) % beautifulColors.size]
                    
                    tempSongs.add(
                        Song(
                            id = localId++,
                            title = title,
                            artist = if (artist == "<unknown>" || artist.isEmpty()) "Unknown Artist" else artist,
                            colorHex = colorHex,
                            contentUri = contentUri,
                            duration = durationSecs,
                            imageUrl = artworkUri
                        )
                    )
                }
            }
        } catch (e: Throwable) {
            Log.e("MusicPlayerVM", "Error querying MediaStore", e)
        }
        
        MusicPlayerManager.setSongs(tempSongs)
    }

    fun downloadSong(context: Context, song: Song) {
        val uriStr = song.contentUri ?: return
        if (!uriStr.startsWith("jiosaavn://") && !uriStr.startsWith("http")) {
            try {
                android.widget.Toast.makeText(context, "Song is already locally stored.", android.widget.Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {}
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _downloadStates.value = _downloadStates.value + (song.id to "Downloading")
            withContext(Dispatchers.Main) {
                try {
                    android.widget.Toast.makeText(context, "Downloading \"${song.title}\"...", android.widget.Toast.LENGTH_SHORT).show()
                } catch (t: Throwable) {}
            }

            try {
                val resolvedUri = if (uriStr.startsWith("jiosaavn://")) {
                    val encrypted = uriStr.removePrefix("jiosaavn://")
                    OnlineMusicService.resolveJioSaavnUrl(encrypted)
                } else {
                    uriStr
                }

                if (resolvedUri.isNullOrEmpty()) {
                    throw Exception("Could not resolve song stream URL.")
                }

                val client = OkHttpClient.Builder()
                    .connectTimeout(30, TimeUnit.SECONDS)
                    .readTimeout(30, TimeUnit.SECONDS)
                    .build()

                val request = Request.Builder()
                    .url(resolvedUri)
                    .header("Referer", "https://www.jiosaavn.com/")
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw Exception("HTTP error code: ${response.code}")
                    }
                    val body = response.body ?: throw Exception("Response body is empty.")
                    
                    val cleanTitle = song.title.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                    val cleanArtist = song.artist.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                    val filename = "$cleanTitle - $cleanArtist.mp3"
                    
                    val tempAudioFile = java.io.File(context.cacheDir, "temp_$filename")
                    body.byteStream().use { inputStream ->
                        java.io.FileOutputStream(tempAudioFile).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    
                    var coverBytes: ByteArray? = null
                    if (!song.imageUrl.isNullOrEmpty() && song.imageUrl.startsWith("http")) {
                        try {
                            val imgRequest = Request.Builder().url(song.imageUrl).build()
                            client.newCall(imgRequest).execute().use { imgResponse ->
                                if (imgResponse.isSuccessful) {
                                    coverBytes = imgResponse.body?.bytes()
                                    // Also save to filesDir as backup
                                    if (coverBytes != null) {
                                        val imgFile = java.io.File(context.filesDir, "${cleanTitle}_${cleanArtist}.jpg")
                                        java.io.FileOutputStream(imgFile).use { out -> out.write(coverBytes!!) }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            Log.e("MusicPlayerVM", "Failed to download cover art", e)
                        }
                    }
                    
                    val taggedTempFile = java.io.File(context.cacheDir, "tagged_$filename")
                    try {
                        val mp3file = com.mpatric.mp3agic.Mp3File(tempAudioFile.absolutePath)
                        val id3v2Tag = if (mp3file.hasId3v2Tag()) mp3file.id3v2Tag else com.mpatric.mp3agic.ID3v24Tag()
                        id3v2Tag.title = song.title
                        id3v2Tag.artist = song.artist
                        if (coverBytes != null) {
                            id3v2Tag.setAlbumImage(coverBytes, "image/jpeg")
                        }
                        mp3file.id3v2Tag = id3v2Tag
                        mp3file.save(taggedTempFile.absolutePath)
                    } catch (e: Exception) {
                        Log.e("MusicPlayerVM", "Failed to tag MP3", e)
                        // fallback to untagged if tagging fails
                        tempAudioFile.copyTo(taggedTempFile, overwrite = true)
                    }
                    
                    val finalInputStream = java.io.FileInputStream(taggedTempFile)
                    val success = saveSongToMediaStore(context, finalInputStream, filename, song.title, song.artist)
                    finalInputStream.close()
                    
                    // cleanup
                    tempAudioFile.delete()
                    taggedTempFile.delete()

                    if (success) {

                            _downloadStates.value = _downloadStates.value + (song.id to "Downloaded")
                            withContext(Dispatchers.Main) {
                                try {
                                    android.widget.Toast.makeText(context, "\"${song.title}\" downloaded successfully!", android.widget.Toast.LENGTH_LONG).show()
                                } catch (t: Throwable) {}
                                checkAndLoadSongs(context)
                            }
                        } else {
                            throw Exception("Failed to write track file to MediaStore.")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("MusicPlayerVM", "Failed to download song: ${e.message}", e)
                _downloadStates.value = _downloadStates.value + (song.id to "Failed")
                withContext(Dispatchers.Main) {
                    try {
                        android.widget.Toast.makeText(context, "Download failed: ${e.localizedMessage}", android.widget.Toast.LENGTH_LONG).show()
                    } catch (t: Throwable) {}
                }
            }
        }
    }

    private fun saveSongToMediaStore(
        context: Context,
        inputStream: InputStream,
        filename: String,
        title: String,
        artist: String
    ): Boolean {
        return try {
            val resolver = context.contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Audio.Media.TITLE, title)
                    put(MediaStore.Audio.Media.ARTIST, artist)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/AcousticDownloads")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }

                val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, contentValues) ?: return false
                resolver.openOutputStream(uri).use { outputStream ->
                    if (outputStream == null) return false
                    inputStream.copyTo(outputStream)
                }

                contentValues.clear()
                contentValues.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
                true
            } else {
                val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val targetDir = File(musicDir, "AcousticDownloads")
                if (!targetDir.exists()) {
                    targetDir.mkdirs()
                }
                val file = File(targetDir, filename)
                FileOutputStream(file).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(file.absolutePath),
                    arrayOf("audio/mpeg"),
                    null
                )
                true
            }
        } catch (e: Exception) {
            Log.e("MusicPlayerVM", "Error saving file to public music storage", e)
            false
        }
    }

    private fun initializeFirebase(context: Context) {
        val apiKey = try { BuildConfig.FIREBASE_API_KEY } catch (e: Throwable) { null }
        val projectId = try { BuildConfig.FIREBASE_PROJECT_ID } catch (e: Throwable) { null }
        val appId = try { BuildConfig.FIREBASE_APPLICATION_ID } catch (e: Throwable) { null }
        val dbUrl = try { BuildConfig.FIREBASE_DATABASE_URL } catch (e: Throwable) { null }

        if (!apiKey.isNullOrEmpty() &&
            apiKey != "AIzaSyDummyKeyValueHereForCompilation" &&
            !projectId.isNullOrEmpty() &&
            projectId != "music-player-default-id"
        ) {
            try {
                val options = FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setProjectId(projectId)
                    .setApplicationId(appId ?: "")
                    .setDatabaseUrl(dbUrl ?: "")
                    .build()

                firebaseApp = try {
                    FirebaseApp.getInstance()
                } catch (t: Throwable) {
                    FirebaseApp.initializeApp(context, options)
                }

                firebaseAuth = try {
                    FirebaseAuth.getInstance(firebaseApp!!)
                } catch (t: Throwable) {
                    null
                }
                
                try {
                    val db = FirebaseDatabase.getInstance(firebaseApp!!)
                    databaseReference = db.reference
                } catch (t: Throwable) {
                    Log.e("Firebase", "Failed to retrieve Database reference", t)
                }

                _isFirebaseEnabled.value = firebaseAuth != null
                _firebaseStatus.value = if (firebaseAuth != null) "Connected to Live Firebase Cloud" else "Firebase Offline Fallback"
                
                // Track current user
                firebaseAuth?.currentUser?.let { user ->
                    _userEmail.value = user.email
                    restoreUserState(user.uid)
                }
            } catch (e: Throwable) {
                Log.e("Firebase", "Programmatic init failed, switching to offline fallback", e)
                _isFirebaseEnabled.value = false
                _firebaseStatus.value = "Firebase Offline Mock Fallback"
            }
        } else {
            _isFirebaseEnabled.value = false
            _firebaseStatus.value = "Configure credentials in the Secrets Panel to connect to Firebase Live"
        }
    }

    fun playNextSong() {
        MusicPlayerManager.playNextSong()
        syncStateToCloud()
    }

    fun playPrevSong() {
        MusicPlayerManager.playPrevSong()
        syncStateToCloud()
    }

    fun toggleSingleLoop() {
        MusicPlayerManager.toggleSingleLoop()
    }

    fun toggleShuffle() {
        MusicPlayerManager.toggleShuffle()
    }

    fun setScreen(newScreen: String) {
        MusicPlayerManager.setScreen(newScreen)
    }

    fun closePlayer() {
        MusicPlayerManager.closePlayer()
    }

    fun setActiveIndex(index: Int) {
        MusicPlayerManager.setActiveIndex(index)
        syncStateToCloud()
    }

    fun playSong(song: Song) {
        MusicPlayerManager.playSong(song)
        syncStateToCloud()
    }

    fun togglePlay() {
        MusicPlayerManager.togglePlay()
        syncStateToCloud()
    }

    fun setPlaying(playing: Boolean) {
        MusicPlayerManager.setPlaying(playing)
        syncStateToCloud()
    }

    fun setCurrentTime(secs: Int) {
        MusicPlayerManager.setCurrentTime(secs)
    }

    fun toggleFavorite(songId: Int) {
        MusicPlayerManager.toggleFavorite(songId)
        syncStateToCloud()
    }

    fun setSearchQuery(query: String) {
        MusicPlayerManager.setSearchQuery(query)
    }

    fun playOnlineSong(song: Song) {
        MusicPlayerManager.playOnlineSong(song)
        syncStateToCloud()
    }

    // Auth actions
    fun signUpWithEmailAndPassword(email: String, password: String) {
        val auth = firebaseAuth
        if (auth == null) {
            _isAuthLoading.value = true
            viewModelScope.launch {
                delay(1000)
                sharedPrefs.edit()
                    .putString("user_email", email)
                    .putString("mock_acc_pwd_$email", password)
                    .apply()
                _userEmail.value = email
                _isAuthLoading.value = false
                _authError.value = null
            }
            return
        }

        _isAuthLoading.value = true
        _authError.value = null
        try {
            auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    _isAuthLoading.value = false
                    try {
                        if (task.isSuccessful) {
                            val user = task.result?.user
                            _userEmail.value = user?.email
                            sharedPrefs.edit().putString("user_email", user?.email ?: "").apply()
                            user?.uid?.let { restoreUserState(it) }
                        } else {
                            _authError.value = task.exception?.localizedMessage ?: "Sign up failed"
                        }
                    } catch (t: Throwable) {
                        _authError.value = t.localizedMessage ?: "Sign up callback failed"
                    }
                }
        } catch (t: Throwable) {
            _isAuthLoading.value = false
            _authError.value = t.localizedMessage ?: "Create user call failed"
        }
    }

    fun signInWithEmailAndPassword(email: String, password: String) {
        val auth = firebaseAuth
        if (auth == null) {
            _isAuthLoading.value = true
            viewModelScope.launch {
                delay(1000)
                val storedPwd = sharedPrefs.getString("mock_acc_pwd_$email", null)
                if (storedPwd == null) {
                    _authError.value = "Username does not exist. Please sign up."
                } else if (storedPwd != password) {
                    _authError.value = "Incorrect password."
                } else {
                    sharedPrefs.edit().putString("user_email", email).apply()
                    _userEmail.value = email
                    _authError.value = null
                }
                _isAuthLoading.value = false
            }
            return
        }

        _isAuthLoading.value = true
        _authError.value = null
        try {
            auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    _isAuthLoading.value = false
                    try {
                        if (task.isSuccessful) {
                            val user = task.result?.user
                            _userEmail.value = user?.email
                            sharedPrefs.edit().putString("user_email", user?.email ?: "").apply()
                            user?.uid?.let { restoreUserState(it) }
                        } else {
                            _authError.value = task.exception?.localizedMessage ?: "Sign in failed"
                        }
                    } catch (t: Throwable) {
                        _authError.value = t.localizedMessage ?: "Sign in callback failed"
                    }
                }
        } catch (t: Throwable) {
            _isAuthLoading.value = false
            _authError.value = t.localizedMessage ?: "Sign in call failed"
        }
    }

    fun signOut() {
        try {
            firebaseAuth?.signOut()
        } catch (t: Throwable) {
            Log.e("Firebase", "Sign out failed", t)
        }
        sharedPrefs.edit().remove("user_email").apply()
        _userEmail.value = null
        // Default values upon sign out
        MusicPlayerManager.setActiveIndex(-1)
    }

    // Synchronization logic
    private fun syncStateToCloud() {
        val uid = try { firebaseAuth?.currentUser?.uid } catch (t: Throwable) { null } ?: return
        val db = databaseReference ?: return

        val stateMap = mapOf(
            "activeIndex" to MusicPlayerManager.activeIndex.value,
            "isPlaying" to MusicPlayerManager.isPlaying.value,
            "favorites" to MusicPlayerManager.favorites.value.toList()
        )

        viewModelScope.launch {
            try {
                db.child("users").child(uid).child("playbackState").setValue(stateMap)
            } catch (e: Throwable) {
                Log.e("Firebase", "Failed to write state online", e)
            }
        }
    }

    private fun restoreUserState(uid: String) {
        val db = databaseReference ?: return
        try {
            db.child("users").child(uid).child("playbackState").get()
                .addOnSuccessListener { snapshot ->
                    try {
                        if (snapshot.exists()) {
                            val index = snapshot.child("activeIndex").getValue(Long::class.java)?.toInt()
                            val wasPlaying = snapshot.child("isPlaying").getValue(Boolean::class.java) == true
                            if (index != null && index in MusicPlayerManager.songs.value.indices && wasPlaying) {
                                MusicPlayerManager.setActiveIndex(index, startPlayback = true)
                            }
                            val favList = snapshot.child("favorites").value as? List<*>
                            if (favList != null) {
                                val favSet = favList.mapNotNull { (it as? Long)?.toInt() }.toSet()
                                for (id in favSet) {
                                    if (!MusicPlayerManager.favorites.value.contains(id)) {
                                        MusicPlayerManager.toggleFavorite(id)
                                    }
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        Log.e("Firebase", "Failed parsing state snapshot", t)
                    }
                }
                .addOnFailureListener { e ->
                    Log.e("Firebase", "Failed fetching state snapshot", e)
                }
        } catch (t: Throwable) {
            Log.e("Firebase", "Failed starting state restore call", t)
        }
    }

    fun fetchGeminiMoodSuggestions() {
        _isMoodLoading.value = true
        _selectedMoodFilter.value = null // reset selection when reloading
        viewModelScope.launch {
            try {
                val response = GeminiMoodService.fetchMoodRecommendations(getApplication())
                _moodGreeting.value = response.greeting
                _moodRecommendations.value = response.recommendations
                Log.d("MusicPlayerVM", "Successfully fetched ${response.recommendations.size} mood recommendations.")
            } catch (e: Throwable) {
                Log.e("MusicPlayerVM", "Error fetching mood recommendations from Gemini", e)
            } finally {
                _isMoodLoading.value = false
            }
        }
    }

    fun selectMoodFilter(recommendation: MoodRecommendation?) {
        _selectedMoodFilter.value = recommendation
    }

    override fun onCleared() {
        super.onCleared()
        airGestureManager.stopListening()
    }
}
