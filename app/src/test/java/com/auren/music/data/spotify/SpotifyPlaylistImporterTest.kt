package com.auren.music.data.spotify

import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.domain.model.TrackAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SpotifyPlaylistImporterTest {

    @Test
    fun parsePlaylistId_acceptsValidLinksAndRejectsSpoofedHosts() {
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc123")
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/intl-en/playlist/37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            "37i9dQZF1DXcBWIGoYBM5M",
            SpotifyPlaylistImporter.parsePlaylistId("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M")
        )
        assertNull(SpotifyPlaylistImporter.parsePlaylistId("https://evil.example/playlist/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SpotifyPlaylistImporter.parsePlaylistId("https://open.spotify.com/track/37i9dQZF1DXcBWIGoYBM5M"))
        assertNull(SpotifyPlaylistImporter.parsePlaylistId("not a link"))
    }

    @Test
    fun parseEmbedHtml_parsesTitleArtworkAndBothTrackSchemas() {
        val html = """
            <html><head></head><body>
            <script id="__NEXT_DATA__" type="application/json">
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Late Night Drive",
                        "subtitle": "AUREN Mix",
                        "coverArt": {
                          "sources": [
                            {"url": "https://i.scdn.co/small.jpg", "width": 300},
                            {"url": "https://i.scdn.co/large.jpg", "width": 640}
                          ]
                        },
                        "trackList": [
                          {"title": "Midnight City", "subtitle": "M83", "duration": 243000},
                          {"name": "Nightcall", "artists": [{"name": "Kavinsky"}], "duration": 258000}
                        ]
                      }
                    }
                  }
                }
              }
            }
            </script>
            </body></html>
        """.trimIndent()

        val payload = SpotifyPlaylistImporter.parseEmbedHtml(html, "37i9dQZF1DXcBWIGoYBM5M")
        assertEquals("Late Night Drive", payload.title)
        assertEquals("https://i.scdn.co/large.jpg", payload.artworkUrl)
        assertEquals(2, payload.tracks.size)
        assertEquals("Midnight City", payload.tracks[0].title)
        assertEquals("M83", payload.tracks[0].artist)
        assertEquals("Nightcall", payload.tracks[1].title)
        assertEquals("Kavinsky", payload.tracks[1].artist)
    }

    @Test
    fun pickBestMatch_prefersOriginalTrackOverSlowedOrKaraoke() {
        val source = SpotifySourceTrack(title = "Blinding Lights", artist = "The Weeknd", durationMs = 200_000L)
        val karaoke = Track(
            id = "k1",
            providerId = ProviderId.INNERTUBE,
            externalId = "k1",
            title = "Blinding Lights (Karaoke Version)",
            artist = "Sing Along",
            durationMs = 200_000L,
            availability = TrackAvailability.PLAYABLE,
        )
        val original = Track(
            id = "o1",
            providerId = ProviderId.INNERTUBE,
            externalId = "o1",
            title = "Blinding Lights",
            artist = "The Weeknd",
            durationMs = 201_000L,
            availability = TrackAvailability.PLAYABLE,
        )

        val picked = SpotifyPlaylistImporter.pickBestMatch(source, listOf(karaoke, original))
        assertNotNull(picked)
        assertEquals("o1", picked?.id)
    }
}
