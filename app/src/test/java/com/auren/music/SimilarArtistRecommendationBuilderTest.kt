package com.auren.music

import com.auren.music.data.repository.SimilarArtistRecommendationBuilder
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimilarArtistRecommendationBuilderTest {

    private fun track(
        id: String,
        title: String,
        artist: String,
        artistId: String? = null,
    ) = Track(
        id = id,
        providerId = ProviderId.INNERTUBE,
        externalId = id,
        title = title,
        artist = artist,
        artistId = artistId,
        durationMs = 180_000L,
    )

    private fun album(
        id: String,
        title: String,
        artistName: String,
    ) = AlbumRef(
        id = id,
        providerId = ProviderId.INNERTUBE,
        title = title,
        artistName = artistName,
    )

    private fun artist(id: String, name: String) = ArtistRef(
        id = id,
        providerId = ProviderId.INNERTUBE,
        name = name,
    )

    @Test
    fun buildBalancedMix_excludesSeedArtistFromAllCreditsAndFeatures() {
        val seedName = "Playboi Carti"
        val seedId = "UC_CARTI"

        val mixed = SimilarArtistRecommendationBuilder.buildBalancedMix(
            seedArtistName = seedName,
            seedArtistId = seedId,
            tracks = listOf(
                track("t_self_1", "Sky", "Playboi Carti", "UC_CARTI"),
                track("t_self_id", "Magnolia", "Jordan Carter", "UC_CARTI"),
                track("t_collab", "FE!N", "Travis Scott, Playboi Carti"),
                track("t_feat_title", "Carnival (feat. Playboi Carti)", "Ye"),
                track("t_ok_1", "Jennifer's Body", "Ken Carson", "UC_KEN"),
                track("t_ok_2", "If Looks Could Kill", "Destroy Lonely", "UC_LONE"),
                track("t_ok_3", "No Stylist", "Destroy Lonely", "UC_LONE"),
            ),
            albums = listOf(
                album("a_self", "Whole Lotta Red", "Playboi Carti"),
                album("a_ok_1", "A Great Chaos", "Ken Carson"),
                album("a_ok_2", "NS+ (ULTRA)", "Destroy Lonely"),
            ),
            artists = listOf(
                artist("UC_CARTI", "Playboi Carti"),
                artist("UC_CARTI_ALT", "playboi carti"),
                artist("UC_KEN", "Ken Carson"),
                artist("UC_LONE", "Destroy Lonely"),
            ),
        )

        val tracks = mixed.filterIsInstance<HomeCardItem.TrackItem>().map { it.track }
        val albums = mixed.filterIsInstance<HomeCardItem.AlbumItem>().map { it.album }
        val artists = mixed.filterIsInstance<HomeCardItem.ArtistItem>().map { it.artist }

        assertEquals(listOf("t_ok_1", "t_ok_2", "t_ok_3"), tracks.map { it.id })
        assertEquals(listOf("a_ok_1", "a_ok_2"), albums.map { it.id })
        assertEquals(listOf("UC_KEN", "UC_LONE"), artists.map { it.id })

        // Verify round-robin interleaving: Track, Album, Artist, Track, Album, Artist, Track
        assertTrue(mixed[0] is HomeCardItem.TrackItem)
        assertTrue(mixed[1] is HomeCardItem.AlbumItem)
        assertTrue(mixed[2] is HomeCardItem.ArtistItem)
        assertTrue(mixed[3] is HomeCardItem.TrackItem)
        assertTrue(mixed[4] is HomeCardItem.AlbumItem)
        assertTrue(mixed[5] is HomeCardItem.ArtistItem)
        assertTrue(mixed[6] is HomeCardItem.TrackItem)
    }

    @Test
    fun matchesArtistCredit_avoidsPartialUnrelatedFalsePositives() {
        assertTrue(SimilarArtistRecommendationBuilder.matchesArtistCredit("Ken Carson & Playboi Carti", "Playboi Carti"))
        assertFalse(SimilarArtistRecommendationBuilder.matchesArtistCredit("Playboy Bunny", "Playboi Carti"))
        assertFalse(SimilarArtistRecommendationBuilder.matchesArtistCredit("Cartier God", "Playboi Carti"))

        // Track title containing seed word without featuring marker should NOT be excluded
        val unrelated = track("t_dua", "Future Nostalgia", "Dua Lipa", "UC_DUA")
        assertFalse(SimilarArtistRecommendationBuilder.isSeedTrack(unrelated, "Future", "UC_FUTURE"))

        // Featuring marker MUST be excluded
        val featured = track("t_feat", "Mask (ft. Future)", "Metro Boomin", "UC_METRO")
        assertTrue(SimilarArtistRecommendationBuilder.isSeedTrack(featured, "Future", "UC_FUTURE"))
    }

    @Test
    fun extractSeedArtists_prefersPrimaryArtistWithValidIdAndDeduplicates() {
        val seeds = SimilarArtistRecommendationBuilder.extractSeedArtists(
            listOf(
                track("t1", "Song 1", "Playboi Carti, Travis Scott", null),
                track("t2", "Song 2", "playboi carti", "UC_CARTI"),
                track("t3", "Song 3", "Unknown Artist", null),
                track("t4", "Song 4", "Ken Carson", "UC_KEN"),
            )
        )

        assertEquals(2, seeds.size)
        assertEquals("Playboi Carti", seeds[0].name)
        assertEquals("UC_CARTI", seeds[0].artistId)
        assertEquals("Ken Carson", seeds[1].name)
        assertEquals("UC_KEN", seeds[1].artistId)
    }

    @Test
    fun sanitizeUpstreamSection_dropsArtistOnlyAndSupersededAndCleansMixed() {
        val artistOnly = HomeSection(
            id = "yt_more_carti",
            title = "More like Playboi Carti",
            items = listOf(
                HomeCardItem.ArtistItem(artist("UC_KEN", "Ken Carson")),
                HomeCardItem.ArtistItem(artist("UC_LONE", "Destroy Lonely")),
            ),
        )
        assertTrue(SimilarArtistRecommendationBuilder.isUpstreamArtistOnlySimilarShelf(artistOnly))
        assertNull(SimilarArtistRecommendationBuilder.sanitizeUpstreamSection(artistOnly, emptySet()))

        val superseded = HomeSection(
            id = "yt_sim_drake",
            title = "Similar to Drake",
            items = listOf(
                HomeCardItem.TrackItem(track("t1", "Song A", "PartyNextDoor")),
                HomeCardItem.AlbumItem(album("a1", "Album A", "The Weeknd")),
            ),
        )
        assertNull(SimilarArtistRecommendationBuilder.sanitizeUpstreamSection(superseded, setOf("drake")))

        val mixedWithSeed = HomeSection(
            id = "yt_sim_drake_2",
            title = "Similar to Drake",
            items = listOf(
                HomeCardItem.TrackItem(track("t_seed", "God's Plan", "Drake")),
                HomeCardItem.TrackItem(track("t_ok", "Recognize", "PARTYNEXTDOOR")),
                HomeCardItem.AlbumItem(album("a_ok", "After Hours", "The Weeknd")),
            ),
        )
        val sanitized = SimilarArtistRecommendationBuilder.sanitizeUpstreamSection(mixedWithSeed, emptySet())
        assertNotNull(sanitized)
        assertEquals(2, sanitized!!.items.size)
        assertFalse(sanitized.isListStyle)
    }
}
