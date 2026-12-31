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
import com.nishantkumar.muzik.BuildConfig
import com.example.data.Song
import com.example.data.MusicPlayerManager
import com.example.service.GeminiMoodService
import com.example.service.MoodRecommendation
import com.example.service.MuzikApiClient
import com.example.service.OnlineMusicService
import com.example.ui.theme.PlayerTheme
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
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
            PlayerTheme.valueOf(sharedPrefs.getString("app_theme", PlayerTheme.DARK.name) ?: PlayerTheme.DARK.name)
        } catch (e: Exception) {
            PlayerTheme.DARK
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
    val queue = MusicPlayerManager.queue
    val repeatMode = MusicPlayerManager.repeatMode
    val playbackSpeed = MusicPlayerManager.playbackSpeed
    val playbackStatus = MusicPlayerManager.playbackStatus
    val playbackError = MusicPlayerManager.playbackError
    val contextLabel = MusicPlayerManager.contextLabel
    val continueListening = MusicPlayerManager.continueListening
    val abLoopStart = MusicPlayerManager.abLoopStart
    val abLoopEnd = MusicPlayerManager.abLoopEnd
    val streamQualityKbps = MusicPlayerManager.streamQualityKbps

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

    private val _userName = MutableStateFlow<String?>(null)
    val userName = _userName.asStateFlow()

    // Owner-only analytics (guarded by email + Firestore rules). Null = not loaded.
    private val _adminStats = MutableStateFlow<String?>(null)
    val adminStats = _adminStats.asStateFlow()
    val isOwnerAccount: Boolean get() = _userEmail.value == OWNER_EMAIL

    companion object { const val OWNER_EMAIL = "satroug36@gmail.com" }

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

    private val _trendingSongs = MutableStateFlow<List<Song>>(emptyList())
    val trendingSongs = _trendingSongs.asStateFlow()

    private val _isTrendingLoading = MutableStateFlow(false)
    val isTrendingLoading = _isTrendingLoading.asStateFlow()

    fun fetchTrending(force: Boolean = false) {
        if (_isTrendingLoading.value) return
        // Already loaded: tab returns must not refetch (v1.9.0 speed).
        if (!force && _trendingSongs.value.isNotEmpty()) return
        _isTrendingLoading.value = true
        viewModelScope.launch {
            try {
                _trendingSongs.value = OnlineMusicService.searchSongs(
                    "trending songs",
                    hideExplicit = com.example.data.AppSettings.explicitFilter(getApplication())
                ).take(10)
            } catch (t: Throwable) {
                Log.e("MusicPlayerVM", "Trending fetch failed", t)
            } finally {
                _isTrendingLoading.value = false
            }
        }
    }

    private var searchJob: Job? = null

    private val _artistResults =
        MutableStateFlow<List<com.example.service.ArtistResult>>(emptyList())
    val artistResults = _artistResults.asStateFlow()

    private val _collectionResults =
        MutableStateFlow<List<com.example.service.CollectionResult>>(emptyList())
    val collectionResults = _collectionResults.asStateFlow()

    init {
        try { OnlineMusicService.init(application) } catch (t: Throwable) {
            Log.e("MusicPlayerVM", "Online cache init failed", t)
        }
        // Startup must never crash the app: each step isolated (v1.8.3 crash fix)
        try { MusicPlayerManager.initialize(application) } catch (t: Throwable) { Log.e("MusicPlayerVM","Player init failed",t) }
        try { initializeFirebase(application) } catch (t: Throwable) { Log.e("Firebase","Init failed, guest mode",t); _isFirebaseEnabled.value=false }
        
        // Restore login session from private preferences if not already restored by Firebase Auth
        if (_userEmail.value == null) {
            val savedEmail = sharedPrefs.getString("user_email", null)
            if (!savedEmail.isNullOrEmpty()) {
                _userEmail.value = savedEmail
            }
        }
        
        try { checkAndLoadSongs(application) } catch (t: Throwable) { Log.e("MusicPlayerVM","Load songs failed",t) }
        try { fetchGeminiMoodSuggestions() } catch (t: Throwable) { Log.e("MusicPlayerVM","Mood failed",t) }
        try { fetchTrending() } catch (t: Throwable) { Log.e("MusicPlayerVM","Trending failed",t) }

        // Observe search query to fetch matching streams from online music API
        viewModelScope.launch {
            searchQuery.collect { query ->
                searchJob?.cancel()
                if (query.isBlank()) {
                    _onlineSearchResults.value = emptyList()
                    _artistResults.value = emptyList()
                    _collectionResults.value = emptyList()
                    _isOnlineSearching.value = false
                } else {
                    searchJob = launch {
                        _isOnlineSearching.value = true
                        delay(350) // debounce; stale jobs are cancelled above
                        try {
                            val bundle = OnlineMusicService.searchBundle(
                                query,
                                hideExplicit = com.example.data.AppSettings
                                    .explicitFilter(getApplication())
                            )
                            _onlineSearchResults.value = bundle.songs
                            _artistResults.value = bundle.artists
                            _collectionResults.value = bundle.collections
                        } catch (t: Throwable) {
                            // Keep previous results on screen instead of
                            // blanking the list on a flaky connection.
                            Log.e("MusicPlayerVM", "Failed fetching online music matches", t)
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
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.ALBUM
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
                val albumColumn = c.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                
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
                    
                    val artworkUri = if (albumId != -1L) {
                        ContentUris.withAppendedId(
                            Uri.parse("content://media/external/audio/albumart"),
                            albumId
                        ).toString()
                    } else {
                        null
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
                            imageUrl = artworkUri,
                            album = if (albumColumn != -1) (c.getString(albumColumn) ?: "") else ""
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
        if (com.example.data.AppSettings.wifiOnlyDownloads(context)) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            val onWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true ||
                caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) == true
            if (!onWifi) {
                try {
                    android.widget.Toast.makeText(
                        context,
                        "Wi-Fi only downloads is on — connect to Wi-Fi to download.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                } catch (t: Throwable) {}
                return
            }
        }
        if (com.nishantkumar.muzik.BuildConfig.STORE_SAFE_MODE) {
            try {
                android.widget.Toast.makeText(context, "Downloads are disabled in store-safe mode.", android.widget.Toast.LENGTH_SHORT).show()
            } catch (t: Throwable) {}
            return
        }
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
                    body.byteStream().use { inputStream ->
                        val cleanTitle = song.title.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                        val cleanArtist = song.artist.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                        val filename = "$cleanTitle - $cleanArtist.mp3"

                        val success = saveSongToMediaStore(context, inputStream, filename, song.title, song.artist)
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

    fun deleteSong(context: Context, song: Song) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val cleanTitle = song.title.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                val cleanArtist = song.artist.replace("[\\\\/:*?\"<>|]".toRegex(), "_")
                val filename = "$cleanTitle - $cleanArtist.mp3"
                
                var deleted = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = context.contentResolver
                    val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    val selection = "${MediaStore.Audio.Media.DISPLAY_NAME} = ?"
                    val selectionArgs = arrayOf(filename)
                    val deletedRows = resolver.delete(collection, selection, selectionArgs)
                    if (deletedRows > 0) deleted = true
                } else {
                    val musicDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                    val targetDir = File(musicDir, "AcousticDownloads")
                    val file = File(targetDir, filename)
                    if (file.exists() && file.delete()) {
                        deleted = true
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(file.absolutePath),
                            arrayOf("audio/mpeg"),
                            null
                        )
                    }
                }

                // If deleted by filename failed, try deleting by content URI if it's a local file
                if (!deleted && song.contentUri?.startsWith("content://") == true) {
                    try {
                        val resolver = context.contentResolver
                        val deletedRows = resolver.delete(Uri.parse(song.contentUri), null, null)
                        if (deletedRows > 0) deleted = true
                    } catch (e: Exception) {}
                }

                if (deleted) {
                    val newMap = _downloadStates.value.toMutableMap()
                    newMap.remove(song.id)
                    _downloadStates.value = newMap
                    withContext(Dispatchers.Main) {
                        try {
                            android.widget.Toast.makeText(context, "\"${song.title}\" deleted successfully.", android.widget.Toast.LENGTH_SHORT).show()
                        } catch (t: Throwable) {}
                        checkAndLoadSongs(context)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        try {
                            android.widget.Toast.makeText(context, "Could not find or delete \"${song.title}\".", android.widget.Toast.LENGTH_SHORT).show()
                        } catch (t: Throwable) {}
                    }
                }
            } catch (e: Exception) {
                Log.e("MusicPlayerVM", "Failed to delete song: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    try {
                        android.widget.Toast.makeText(context, "Delete failed: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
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

        val configValid = !apiKey.isNullOrBlank() && apiKey.startsWith("AIza") && apiKey.length > 20 &&
            !projectId.isNullOrBlank() && projectId.matches(Regex("[a-z0-9-]+")) &&
            !appId.isNullOrBlank() && appId.contains(":android:") &&
            !dbUrl.isNullOrBlank() && dbUrl.startsWith("https://")
        if (configValid) {
            try {
                val options = FirebaseOptions.Builder()
                    .setApiKey(apiKey)
                    .setProjectId(projectId)
                    .setApplicationId(appId!!)
                    .setDatabaseUrl(dbUrl!!)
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
                try { firebaseAuth?.currentUser?.let { user ->
                    _userEmail.value = user.email
                    _userName.value = user.displayName
                    upsertUserDoc(user.uid, user.displayName ?: "", user.email ?: "", isNew = false)
                    restoreUserState(user.uid)
                } } catch (t: Throwable) { Log.e("Firebase","Session restore failed",t) }
            } catch (e: Throwable) {
                Log.e("Firebase", "Programmatic init failed, switching to offline fallback", e)
                _isFirebaseEnabled.value = false
                _firebaseStatus.value = "Accounts unavailable right now - guest mode works fully"
            }
        } else {
            _isFirebaseEnabled.value = false
            _firebaseStatus.value = "Accounts unavailable right now - guest mode works fully"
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
        MuzikApiClient.queueEvent("play", song.id, song.title, song.artist)
        // Direct play starts fresh: a stale Up Next queue from an earlier
        // list must not hijack what plays next (felt like random playback).
        MusicPlayerManager.clearQueue()
        MusicPlayerManager.setShuffle(false)
        MusicPlayerManager.playSong(song)
        syncStateToCloud()
    }

    fun resumeSong(song: Song, positionSec: Int) {
        MusicPlayerManager.setContextLabel("Continue listening")
        MusicPlayerManager.playSong(song, resumeAtSec = positionSec)
        syncStateToCloud()
    }

    fun playNextInQueue(song: Song) = MusicPlayerManager.playNextInQueue(song)
    fun seekBy(deltaSec: Int) = MusicPlayerManager.seekBy(deltaSec)
    fun cycleAbLoop() = MusicPlayerManager.cycleAbLoop()
    fun retryPlayback() = MusicPlayerManager.retryPlayback()
    fun setStreamQuality(kbps: Int) = MusicPlayerManager.setStreamQuality(kbps)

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
        val nowFav = songId !in MusicPlayerManager.favorites.value
        val favSong = MusicPlayerManager.songs.value.firstOrNull { it.id == songId }
        MuzikApiClient.queueEvent(if (nowFav) "like" else "unlike", songId,
            favSong?.title ?: "", favSong?.artist ?: "")
        MusicPlayerManager.toggleFavorite(songId)
        syncStateToCloud()
    }

    fun setSearchQuery(query: String) {
        MusicPlayerManager.setSearchQuery(query)
    }

    fun playOnlineSong(song: Song) {
        MuzikApiClient.queueEvent("play", song.id, song.title, song.artist)
        MusicPlayerManager.playOnlineSong(song)
        syncStateToCloud()
    }

    // Auth actions
    fun signUpWithEmailAndPassword(name: String, email: String, password: String) {
        val auth = firebaseAuth
        if (auth == null) {
            // No fake login: Firebase not configured yet (see docs/FIREBASE_SETUP.md)
            _authError.value = "Accounts not set up yet. Continue without account — music works fully."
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
                            _userName.value = name.ifBlank { null }
                            sharedPrefs.edit().putString("user_email", user?.email ?: "").apply()
                            user?.let { upsertUserDoc(it.uid, name, it.email ?: email, isNew = true); restoreUserState(it.uid) }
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
            // No fake login: Firebase not configured yet (see docs/FIREBASE_SETUP.md)
            _authError.value = "Accounts not set up yet. Continue without account — music works fully."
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
                            user?.let { upsertUserDoc(it.uid, it.displayName ?: "", it.email ?: email, isNew = false); restoreUserState(it.uid) }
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

    /** Firestore users/{uid} doc for owner analytics. Merge: createdAt only set on register. */
    private fun upsertUserDoc(uid: String, name: String, email: String, isNew: Boolean) {
        // MongoDB backend sync (no-op until MUZIK_API_BASE_URL configured).
        // Token provider: fresh Firebase ID token per API call.
        MuzikApiClient.tokenProvider = {
            suspendCancellableCoroutine<String?> { cont ->
                val u = firebaseAuth?.currentUser
                if (u == null) cont.resume(null)
                else u.getIdToken(false)
                    .addOnSuccessListener { cont.resume(it.token) }
                    .addOnFailureListener { cont.resume(null) }
            }
        }
        MuzikApiClient.syncUser(name, com.nishantkumar.muzik.BuildConfig.VERSION_NAME,
            android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
        val app = firebaseApp ?: return
        try {
            val now = System.currentTimeMillis()
            val doc = mutableMapOf<String, Any>(
                "uid" to uid, "email" to email, "lastActiveAt" to now,
                "appVersion" to com.nishantkumar.muzik.BuildConfig.VERSION_NAME,
                "deviceModel" to (android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL)
            )
            if (name.isNotBlank()) doc["name"] = name
            if (isNew) doc["createdAt"] = now
            FirebaseFirestore.getInstance(app).collection("users").document(uid)
                .set(doc, SetOptions.merge())
                .addOnFailureListener { e -> Log.e("Firebase", "User doc write failed (rules?)", e) }
        } catch (t: Throwable) { Log.e("Firebase", "User doc failed", t) }
    }

    fun sendPasswordReset(email: String) {
        val auth = firebaseAuth ?: run {
            _authError.value = "Accounts not set up yet."; return
        }
        if (email.isBlank()) { _authError.value = "Enter your email first."; return }
        auth.sendPasswordResetEmail(email.trim())
            .addOnSuccessListener { _authError.value = "Password reset email sent to $email" }
            .addOnFailureListener { e -> _authError.value = e.localizedMessage ?: "Reset failed" }
    }

    fun deleteAccount() {
        val user = firebaseAuth?.currentUser ?: return
        val app = firebaseApp
        if (app != null) {
            try { FirebaseFirestore.getInstance(app).collection("users").document(user.uid).delete() }
            catch (t: Throwable) { Log.e("Firebase", "Doc delete failed", t) }
        }
        user.delete()
            .addOnSuccessListener { _userEmail.value = null; _userName.value = null
                sharedPrefs.edit().remove("user_email").apply() }
            .addOnFailureListener { e -> _authError.value =
                "Delete failed: ${e.localizedMessage}. Sign in again, then delete." }
    }

    /** Owner only: registered + active today/7d from Firestore. Honest error if rules block. */
    fun loadAdminStats() {
        if (!isOwnerAccount) { _adminStats.value = "Owner account only."; return }
        val app = firebaseApp ?: run { _adminStats.value = "Firebase not configured."; return }
        _adminStats.value = "Loading..."
        if (MuzikApiClient.isConfigured) {
            viewModelScope.launch {
                val apiStats = MuzikApiClient.adminStats()
                if (apiStats != null) { _adminStats.value = apiStats; return@launch }
                loadFirestoreAdminStats(app)
            }
            return
        }
        loadFirestoreAdminStats(app)
    }

    private fun loadFirestoreAdminStats(app: FirebaseApp) {
        val now = System.currentTimeMillis(); val day = 24L*60*60*1000
        FirebaseFirestore.getInstance(app).collection("users").get()
            .addOnSuccessListener { snap ->
                val docs = snap.documents
                val today = docs.count { (it.getLong("lastActiveAt") ?: 0) > now - day }
                val week = docs.count { (it.getLong("lastActiveAt") ?: 0) > now - 7*day }
                _adminStats.value = "Registered: ${docs.size} · Active 24h: $today · Active 7d: $week"
            }
            .addOnFailureListener { e -> _adminStats.value =
                "Stats blocked: ${e.localizedMessage}. Check Firestore rules (docs/firestore.rules)." }
    }

    fun signOut() {
        try {
            firebaseAuth?.signOut()
        } catch (t: Throwable) {
            Log.e("Firebase", "Sign out failed", t)
        }
        sharedPrefs.edit().remove("user_email").apply()
        _userEmail.value = null
        _userName.value = null
        _adminStats.value = null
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

    // --- Modern queue / repeat / speed / context playback ---
    fun addToQueue(song: Song) = MusicPlayerManager.addToQueue(song)
    fun removeFromQueue(index: Int) = MusicPlayerManager.removeFromQueue(index)
    fun moveQueueItem(from: Int, to: Int) = MusicPlayerManager.moveQueueItem(from, to)
    fun clearQueue() = MusicPlayerManager.clearQueue()
    fun playQueueItem(index: Int) { MusicPlayerManager.playQueueItem(index); syncStateToCloud() }
    fun toggleRepeatMode() = MusicPlayerManager.toggleRepeatMode()
    fun setPlaybackSpeed(speed: Float) = MusicPlayerManager.setPlaybackSpeed(speed)

    /** Play a playlist/album/artist context: first track now, the rest become Up Next. */
    fun playContext(
        contextSongs: List<Song>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
        label: String = "MuZik"
    ) {
        if (contextSongs.isEmpty()) return
        MusicPlayerManager.setContextLabel(label)
        // Sequential by default: play the visible list in order from the
        // tapped track (track 3 -> next is track 4). Shuffle only when the
        // user explicitly tapped a shuffle control, and then the shuffle
        // icon state shows it. No wrap-around tail: after the last track,
        // playback stops unless repeat is on.
        MusicPlayerManager.setShuffle(shuffle)
        val ordered = if (shuffle) contextSongs.shuffled() else contextSongs
        val start = if (shuffle) 0 else startIndex.coerceIn(ordered.indices)
        val head = ordered[start]
        val tail = ordered.drop(start + 1)
        MusicPlayerManager.setQueue(tail)
        MusicPlayerManager.playSong(head)
        syncStateToCloud()
    }

    fun selectMoodFilter(recommendation: MoodRecommendation?) {
        _selectedMoodFilter.value = recommendation
    }
}
