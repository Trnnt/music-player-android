package com.example.data

import android.content.Context
import android.util.Log
import com.example.ui.viewmodel.MusicPlayerViewModel

sealed class VoiceCommandResult {
    data class Success(val message: String, val actionType: String) : VoiceCommandResult()
    data class SearchOnly(val query: String, val message: String) : VoiceCommandResult()
    data class Error(val message: String) : VoiceCommandResult()
}

object VoiceCommandManager {
    private const val TAG = "VoiceCommandManager"

    fun processCommand(
        text: String,
        viewModel: MusicPlayerViewModel,
        context: Context
    ): VoiceCommandResult {
        val rawCommand = text.trim()
        val speech = rawCommand.lowercase()
        Log.d(TAG, "Processing spoken text: '$speech'")

        if (speech.isBlank()) {
            return VoiceCommandResult.Error("Speak clearly. Try saying 'Play Synthwave Sunset'.")
        }

        // 1. Playback commands
        when {
            speech == "pause" || speech == "stop" || speech.contains("pause music") || speech.contains("stop music") -> {
                viewModel.setPlaying(false)
                return VoiceCommandResult.Success("Pausing playback.", "playback_control")
            }
            speech == "play" || speech == "resume" || speech == "start" || speech.contains("play music") || speech.contains("resume music") -> {
                viewModel.setPlaying(true)
                return VoiceCommandResult.Success("Resuming music.", "playback_control")
            }
            speech == "next" || speech.contains("next song") || speech.contains("play next") || speech == "skip" || speech.contains("skip track") -> {
                viewModel.playNextSong()
                val currentSong = MusicPlayerManager.getActiveSong()
                val songName = currentSong?.title ?: ""
                return VoiceCommandResult.Success(if (songName.isNotEmpty()) "Skipped! Now playing '$songName'." else "Playing next song.", "playback_control")
            }
            speech == "previous" || speech.contains("previous song") || speech.contains("play previous") || speech == "prev" -> {
                viewModel.playPrevSong()
                val currentSong = MusicPlayerManager.getActiveSong()
                val songName = currentSong?.title ?: ""
                return VoiceCommandResult.Success(if (songName.isNotEmpty()) "Playing previous song '$songName'." else "Playing previous song.", "playback_control")
            }
            speech.contains("favorite") || speech.contains("favourite") || speech.contains("like this") || speech.contains("like song") -> {
                val currentSong = MusicPlayerManager.getActiveSong()
                if (currentSong != null) {
                    viewModel.toggleFavorite(currentSong.id)
                    val isFav = MusicPlayerManager.favorites.value.contains(currentSong.id)
                    // Note: setFavorite was toggled, meaning state has changed.
                    return VoiceCommandResult.Success("Toggled favorite for '${currentSong.title}'.", "favorite")
                }
                return VoiceCommandResult.Error("No song is currently active to favorite.")
            }
            speech.contains("shuffle") || speech.contains("randomize") || speech.contains("mix of songs") -> {
                viewModel.triggerIntelligentShuffle()
                val currentSong = MusicPlayerManager.getActiveSong()
                return VoiceCommandResult.Success(
                    if (currentSong != null) "Intelligent shuffle enabled! Now playing '${currentSong.title}'." else "Intelligent shuffle enabled.",
                    "shuffle"
                )
            }
        }

        // 2. Play songs / artists / albums directives
        var musicQuery = speech
        val prefixes = listOf(
            "play song named", "play song", "play track named", "play track",
            "play music by", "play songs by", "play artist", "play album", "play", "search for"
        )
        for (prefix in prefixes) {
            if (speech.startsWith(prefix)) {
                musicQuery = speech.substring(prefix.length).trim()
                break
            }
        }

        if (musicQuery.isEmpty()) {
            return VoiceCommandResult.Error("You said '$rawCommand' but no song name was detected.")
        }

        // Combine local songs and online songs to match
        val localSongs = MusicPlayerManager.songs.value
        val onlineSongs = MusicPlayerManager.onlineDatabase
        val allSongs = localSongs + onlineSongs

        // Target matching strategy:
        // A. Look for exact title match
        var matchedSong = allSongs.find { it.title.equals(musicQuery, ignoreCase = true) }

        // B. Look for substring match in title
        if (matchedSong == null) {
            matchedSong = allSongs.find { it.title.contains(musicQuery, ignoreCase = true) }
        }

        // C. Look for artist match
        if (matchedSong == null) {
            val matchingArtistSongs = allSongs.filter { it.artist.contains(musicQuery, ignoreCase = true) }
            if (matchingArtistSongs.isNotEmpty()) {
                // Play first matching song from this artist
                val selected = matchingArtistSongs.first()
                if (onlineSongs.any { it.id == selected.id }) {
                    viewModel.playOnlineSong(selected)
                } else {
                    val index = localSongs.indexOfFirst { it.id == selected.id }
                    if (index != -1) {
                        viewModel.setActiveIndex(index)
                        viewModel.setPlaying(true)
                    }
                }
                return VoiceCommandResult.Success("Starting sound stream for artist '${selected.artist}': Playing '${selected.title}'.", "play_artist")
            }
        }

        // D. Let's do a direct song play if matched
        if (matchedSong != null) {
            if (onlineSongs.any { it.id == matchedSong.id }) {
                viewModel.playOnlineSong(matchedSong)
            } else {
                val index = localSongs.indexOfFirst { it.id == matchedSong.id }
                if (index != -1) {
                    viewModel.setActiveIndex(index)
                    viewModel.setPlaying(true)
                }
            }
            return VoiceCommandResult.Success("Now streaming '${matchedSong.title}' by ${matchedSong.artist}.", "play_song")
        }

        // E. Fallback: update search query to show typing results
        viewModel.setSearchQuery(rawCommand)
        return VoiceCommandResult.SearchOnly(
            query = rawCommand,
            message = "No specific match found. Displaying search results for '$rawCommand'."
        )
    }
}
