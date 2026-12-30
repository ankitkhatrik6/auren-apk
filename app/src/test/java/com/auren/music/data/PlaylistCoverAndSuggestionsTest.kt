package com.auren.music.data

import com.auren.music.data.local.AutoCoverAction
import com.auren.music.data.local.PlaylistCoverManager
import com.auren.music.data.local.prefs.AurenSettings
import com.auren.music.domain.model.MiniPlayerStyle
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.ui.viewmodel.PlaylistSuggestionsHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistCoverAndSuggestionsTest {

    @Test
    fun resolveAutoCoverAction_emptyReturnsDefaultAuren() {
        val action = PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = null,
            orderedAddedArtworkUrls = emptyList(),
        )
        assertEquals(AutoCoverAction.UseDefaultAuren, action)
    }

    @Test
    fun resolveAutoCoverAction_oneToThreeSongsReturnsFirstAddedCover() {
        val one = PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = null,
            orderedAddedArtworkUrls = listOf("https://art/1.jpg"),
        )
        assertEquals(AutoCoverAction.UseSingleTrackCover("https://art/1.jpg"), one)

        val three = PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = "https://art/old.jpg",
            orderedAddedArtworkUrls = listOf("https://art/1.jpg", "https://art/2.jpg", "https://art/3.jpg"),
        )
        assertEquals(AutoCoverAction.UseSingleTrackCover("https://art/1.jpg"), three)
    }

    @Test
    fun resolveAutoCoverAction_fourOrMoreSongsUsesFirstFourDistinctCovers() {
        val action = PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = "https://art/1.jpg",
            orderedAddedArtworkUrls = listOf(
                "https://art/1.jpg",
                "https://art/1.jpg", // duplicate ignored
                "https://art/2.jpg",
                "https://art/3.jpg",
                "https://art/4.jpg",
                "https://art/5.jpg", // 5th distinct cover must NOT alter first-4 collage
            ),
        )
        assertTrue(action is AutoCoverAction.UseFourTrackCollage)
        val collage = action as AutoCoverAction.UseFourTrackCollage
        assertEquals(
            listOf("https://art/1.jpg", "https://art/2.jpg", "https://art/3.jpg", "https://art/4.jpg"),
            collage.firstFourUrls,
        )
        assertEquals(
            PlaylistCoverManager.computeCollageSignature(collage.firstFourUrls),
            collage.signature,
        )
    }

    @Test
    fun resolveAutoCoverAction_customGalleryCoverIsLocked() {
        val customUri = "file:///data/user/0/com.auren.music/files/playlist_covers/pl_7_1700000000.jpg"
        assertTrue(PlaylistCoverManager.isCustomGalleryCover(customUri))
        assertFalse(PlaylistCoverManager.isAutoCollageCover(customUri))

        val action = PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = customUri,
            orderedAddedArtworkUrls = listOf("https://art/1.jpg", "https://art/2.jpg", "https://art/3.jpg", "https://art/4.jpg"),
        )
        assertEquals(AutoCoverAction.KeepCustom, action)
    }

    @Test
    fun resolveAutoCoverAction_autoCollageUpdatesWhenSongsRemovedBelowFour() {
        val collageUri = "file:///data/user/0/com.auren.music/files/playlist_covers/pl_collage_7_abc123.jpg"
        assertFalse(PlaylistCoverManager.isCustomGalleryCover(collageUri))
        assertTrue(PlaylistCoverManager.isAutoCollageCover(collageUri))

        val action = PlaylistCoverManager.resolveAutoCoverAction(
            currentArtworkUrl = collageUri,
            orderedAddedArtworkUrls = listOf("https://art/1.jpg", "https://art/2.jpg"),
        )
        assertEquals(AutoCoverAction.UseSingleTrackCover("https://art/1.jpg"), action)
    }

    @Test
    fun miniPlayerStyle_defaultsToRoundedAndPreservesExplicitPrefs() {
        assertEquals(MiniPlayerStyle.ROUNDED, AurenSettings().miniPlayerStyle)
        assertEquals(MiniPlayerStyle.ROUNDED, MiniPlayerStyle.fromKey(null))
        assertEquals(MiniPlayerStyle.ROUNDED, MiniPlayerStyle.fromKey(""))
        assertEquals(MiniPlayerStyle.ROUNDED, MiniPlayerStyle.fromKey("UNKNOWN_VALUE"))
        assertEquals(MiniPlayerStyle.MODERN, MiniPlayerStyle.fromKey("MODERN"))
        assertEquals(MiniPlayerStyle.FLAT, MiniPlayerStyle.fromKey("FLAT"))
        assertEquals(MiniPlayerStyle.FLOATING, MiniPlayerStyle.fromKey("FLOATING"))
    }

    @Test
    fun blendSuggestions_interleavesSearchAndFavoritesAndFiltersExisting() {
        val existing = fakeTrack("s1")
        val search = listOf(existing, fakeTrack("s2"), fakeTrack("s3"), fakeTrack("s4"), fakeTrack("s5"))
        val favorites = listOf(fakeTrack("s2"), fakeTrack("f1"), fakeTrack("f2"))

        val blended = PlaylistSuggestionsHelper.blendSuggestions(
            searchTracks = search,
            favoriteTracks = favorites,
            existingKeys = setOf(existing.compositeKey),
            refreshCount = 0,
            limit = 6,
        )
        assertEquals(
            listOf("s2", "s3", "f1", "s4", "s5", "f2"),
            blended.map { it.id },
        )
    }

    @Test
    fun buildSuggestionQuery_adaptsToPlaylistTitleAndRotatesOnRefresh() {
        val q0 = PlaylistSuggestionsHelper.buildSuggestionQuery("Late Night Drive", 0)
        val q1 = PlaylistSuggestionsHelper.buildSuggestionQuery("Late Night Drive", 1)
        assertNotEquals(q0, q1)
        assertTrue(PlaylistSuggestionsHelper.buildSuggestionQuery("Gym Pump", 0).contains("workout", ignoreCase = true))
    }

    private fun fakeTrack(id: String) = Track(
        id = id,
        providerId = ProviderId.INNERTUBE,
        externalId = id,
        title = "Track $id",
        artist = "Artist $id",
        durationMs = 180_000L,
        artworkUrl = "https://art/$id.jpg",
    )
}
