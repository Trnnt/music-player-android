package com.example

import com.example.service.isCollectionEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionClassificationTest {
    @Test fun compilationEntitiesAreCollections() {
        // Live autocomplete payloads for "bollywood hits" (2027-01-01):
        // type=artist, default placeholder image, no artist URL.
        assertTrue(isCollectionEntity(
            "Popular Bollywood Hits",
            "https://www.jiosaavn.com/_i/3.0/artist-default-film.png", null))
        assertTrue(isCollectionEntity(
            "Bollywood HITS",
            "https://www.jiosaavn.com/_i/3.0/artist-default-film.png", null))
        assertTrue(isCollectionEntity("Bollywood Evergreen Hits", null, null))
    }

    @Test fun realArtistsStayArtists() {
        assertFalse(isCollectionEntity(
            "Arijit Singh", "https://c.saavncdn.com/artists/Arijit.jpg", "tok123"))
        assertFalse(isCollectionEntity("Shreya Ghoshal", null, "tok456"))
        assertFalse(isCollectionEntity("Vishal Mishra", null, null))
    }
}
