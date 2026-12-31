package com.example

import com.example.data.ArtworkPolicy
import com.example.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkPolicyTest {

    @Test fun listArtworkUsesSmallVariant() {
        val url = "http://c.saavncdn.com/257/Album-Hindi-2016-500x500.jpg"
        assertEquals(
            "https://c.saavncdn.com/257/Album-Hindi-2016-150x150.jpg",
            ArtworkPolicy.normalize(url, 150)
        )
        assertEquals(
            "https://c.saavncdn.com/257/Album-Hindi-2016-500x500.jpg",
            ArtworkPolicy.normalize(url, 500)
        )
        assertEquals(
            "https://c.saavncdn.com/257/Album-Hindi-2016-50x50.jpg",
            ArtworkPolicy.normalize(url, 50)
        )
    }

    @Test fun genericArtistPlaceholderIsNotRealArtwork() {
        assertNull(ArtworkPolicy.normalize("https://www.jiosaavn.com/_i/3.0/artist-default-film.png"))
        assertNull(ArtworkPolicy.normalize(""))
        assertNull(ArtworkPolicy.normalize("null"))
    }

    @Test fun cacheKeysAreUniquePerSongAndSize() {
        val a = ArtworkPolicy.cacheKey("https://c.saavncdn.com/1/A-150x150.jpg", 150)
        val b = ArtworkPolicy.cacheKey("https://c.saavncdn.com/2/B-150x150.jpg", 150)
        val aBig = ArtworkPolicy.cacheKey("https://c.saavncdn.com/1/A-150x150.jpg", 500)
        assertNotEquals(a, b)
        assertNotEquals(a, aBig)
    }

    @Test fun sharedBannerRepeatsAreFlagged() {
        val banner = "https://c.saavncdn.com/533/Workout-150x150.jpg"
        val indexes = ArtworkPolicy.sharedBannerIndexes(
            listOf(banner, banner, "https://c.saavncdn.com/1/Other-150x150.jpg", banner, null)
        )
        assertEquals(setOf(1, 3), indexes)
    }

    @Test fun artistFallbacksAreDistinct() {
        assertEquals("P", ArtworkPolicy.initialsFor("Pritam"))
        assertEquals("YH", ArtworkPolicy.initialsFor("Yo Yo Honey Singh"))
        val indexes = listOf("Pritam", "Yo Yo Honey Singh", "Mithoon", "Shashwat Sachdev")
            .map { ArtworkPolicy.paletteIndex(it, 12) }
        assertTrue(indexes.distinct().size >= 3)
    }

    private fun song(title: String, artist: String, album: String, img: String, explicit: Boolean = false) =
        Song(id = title.hashCode(), title = title, artist = artist, colorHex = "#222222",
            contentUri = "jiosaavn://x$title", imageUrl = img, album = album, explicit = explicit)

    @Test fun curateCapsAlbumAndBannerRepetition() {
        val banner = "https://c.saavncdn.com/533/Workout-150x150.jpg"
        val songs = (1..8).map { song("Track $it", "Artist $it", "Workout Songs", banner) } +
            song("Real Hit", "Pritam", "Dunki", "https://c.saavncdn.com/139/Dunki-150x150.jpg")
        val curated = ArtworkPolicy.curate(songs, "trending songs")
        assertTrue(curated.count { it.album == "Workout Songs" } <= 3)
        assertTrue(curated.any { it.title == "Real Hit" })
    }

    @Test fun curateRanksExactArtistFirstAndFiltersExplicit() {
        val songs = listOf(
            song("Some Song", "Cover Artist", "Karaoke Hits", "https://x/1-150x150.jpg"),
            song("O Maahi", "Pritam", "Dunki", "https://x/2-150x150.jpg"),
            song("Explicit One", "Pritam", "Album", "https://x/3-150x150.jpg", explicit = true)
        )
        val curated = ArtworkPolicy.curate(songs, "Pritam", hideExplicit = true)
        assertEquals("O Maahi", curated.first().title)
        assertTrue(curated.none { it.explicit })
    }

    @Test fun entitiesDecode() {
        assertEquals("A & B \"Live\"", ArtworkPolicy.decodeEntities("A &amp; B &quot;Live&quot;"))
    }
}
