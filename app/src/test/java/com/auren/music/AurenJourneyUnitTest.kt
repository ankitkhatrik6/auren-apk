package com.auren.music

import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyLocationSample
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.Track
import com.auren.music.journey.ArrivalDetector
import com.auren.music.journey.JourneyApiParsers
import com.auren.music.journey.SmartSoundtrackGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AurenJourneyUnitTest {

    @Test
    fun parsePhotonResponse_extractsValidDestinationsAndSkipsInvalid() {
        val json = """
            {
              "features": [
                {
                  "geometry": {"coordinates": [-122.4194, 37.7749]},
                  "properties": {
                    "osm_id": 12345,
                    "osm_type": "N",
                    "name": "Civic Center",
                    "city": "San Francisco",
                    "state": "CA",
                    "country": "USA",
                    "osm_value": "attraction"
                  }
                },
                {
                  "geometry": {"coordinates": [999.0, 200.0]},
                  "properties": {"name": "Invalid Place"}
                }
              ]
            }
        """.trimIndent()

        val places = JourneyApiParsers.parsePhotonResponse(json)
        assertEquals(1, places.size)
        assertEquals("Civic Center", places.first().name)
        assertEquals("osm_N_12345", places.first().id)
        assertEquals(37.7749, places.first().lat, 0.0001)
        assertEquals(-122.4194, places.first().lon, 0.0001)
    }

    @Test
    fun parseNominatimResponse_extractsPlaceDetails() {
        val json = """
            [
              {
                "osm_id": 55,
                "osm_type": "way",
                "lat": "51.5074",
                "lon": "-0.1278",
                "name": "Trafalgar Square",
                "display_name": "Trafalgar Square, Westminster, London, UK",
                "type": "square"
              }
            ]
        """.trimIndent()

        val places = JourneyApiParsers.parseNominatimResponse(json)
        assertEquals(1, places.size)
        assertEquals("Trafalgar Square", places.first().name)
        assertEquals("Westminster, London", places.first().subtitle)
    }

    @Test
    fun parseOsrmRoutes_parsesPrimaryAlternativeAndSteps() {
        val json = """
            {
              "code": "Ok",
              "routes": [
                {
                  "distance": 4200.0,
                  "duration": 600.0,
                  "geometry": {
                    "coordinates": [[-122.4194, 37.7749], [-122.4089, 37.7833], [-122.4000, 37.7900]]
                  },
                  "legs": [
                    {
                      "summary": "Market St",
                      "steps": [
                        {
                          "name": "Market St",
                          "distance": 1200.0,
                          "maneuver": {"type": "depart", "modifier": "", "location": [-122.4194, 37.7749]}
                        },
                        {
                          "name": "3rd St",
                          "distance": 800.0,
                          "maneuver": {"type": "turn", "modifier": "left", "location": [-122.4089, 37.7833]}
                        }
                      ]
                    }
                  ]
                },
                {
                  "distance": 5100.0,
                  "duration": 720.0,
                  "geometry": {
                    "coordinates": [[-122.4194, 37.7749], [-122.4000, 37.7900]]
                  },
                  "legs": [{"summary": "Mission St", "steps": []}]
                }
              ]
            }
        """.trimIndent()

        val routes = JourneyApiParsers.parseOsrmRoutes(json)
        assertEquals(2, routes.size)
        assertEquals(3, routes[0].points.size)
        assertEquals(4200.0, routes[0].distanceMeters, 0.1)
        assertEquals("Fastest · Market St", routes[0].label)
        assertEquals("Turn left onto 3rd St", routes[0].steps[1].instruction)
        assertEquals("Via Mission St", routes[1].label)
    }

    @Test
    fun geoMath_roundTripsPolylineAndFormatsCorrectly() {
        val points = listOf(
            GeoPointData(37.7749, -122.4194),
            GeoPointData(37.7849, -122.4094),
            GeoPointData(37.7949, -122.3994),
        )
        val encoded = JourneyGeoMath.encodePoints(points)
        val decoded = JourneyGeoMath.decodePoints(encoded)
        assertEquals(3, decoded.size)
        assertEquals(37.7749, decoded[0].lat, 0.0001)
        assertEquals("850 m", JourneyGeoMath.formatDistance(850.0))
        assertEquals("2.4 km", JourneyGeoMath.formatDistance(2400.0))
        assertEquals("1 hr 15 min", JourneyGeoMath.formatDurationSeconds(4500.0))
    }

    @Test
    fun arrivalDetector_requiresConsecutiveAccurateHits() {
        val detector = ArrivalDetector(destinationLat = 37.7749, destinationLon = -122.4194)

        // Poor accuracy fix inside radius must be ignored
        val noisy = detector.evaluate(JourneyLocationSample(37.7749, -122.4194, accuracyMeters = 180f))
        assertFalse(noisy.isReliableFix)
        assertFalse(noisy.arrivalTriggeredNow)

        // First accurate hit inside radius does not trigger immediately
        val hit1 = detector.evaluate(JourneyLocationSample(37.7750, -122.4194, accuracyMeters = 20f))
        assertTrue(hit1.isReliableFix)
        assertFalse(hit1.arrivalTriggeredNow)
        assertEquals(1, hit1.consecutiveHits)

        // Second consecutive accurate hit confirms arrival
        val hit2 = detector.evaluate(JourneyLocationSample(37.77495, -122.4194, accuracyMeters = 18f))
        assertTrue(hit2.arrivalTriggeredNow)

        // Third reading does not spam duplicate trigger
        val hit3 = detector.evaluate(JourneyLocationSample(37.77495, -122.4194, accuracyMeters = 18f))
        assertFalse(hit3.arrivalTriggeredNow)
    }

    @Test
    fun smartSoundtrackGenerator_deduplicatesAndFlagsShortfallHonestly() {
        val trackA = testTrack("a", "Midnight Drive", 200_000L)
        val trackB = testTrack("b", "Obsidian", 180_000L)

        // 20-minute trip (1200s) with only ~6.3 min of real music -> must warn shortfall
        val preview = SmartSoundtrackGenerator.buildPreview(
            routeDurationSeconds = 1200.0,
            favorites = listOf(trackA),
            recentHistory = listOf(trackA, trackB),
            currentQueue = listOf(trackB),
            playlistTracks = emptyList(),
        )
        assertEquals(2, preview.candidates.size)
        assertTrue(preview.isShorterThanTrip)
        assertEquals(820_000L, preview.shortfallMs)

        // Removing one track updates duration and shortfall properly
        val reduced = SmartSoundtrackGenerator.recomputePreview(
            candidates = listOf(preview.candidates.first()),
            routeDurationMs = preview.routeDurationMs,
        )
        assertEquals(200_000L, reduced.totalMusicDurationMs)
        assertEquals(1_000_000L, reduced.shortfallMs)

        // Empty library produces empty soundtrack without inventing fake tracks
        val emptyPreview = SmartSoundtrackGenerator.buildPreview(
            routeDurationSeconds = 600.0,
            favorites = emptyList(),
            recentHistory = emptyList(),
            currentQueue = emptyList(),
            playlistTracks = emptyList(),
        )
        assertTrue(emptyPreview.candidates.isEmpty())
        assertTrue(emptyPreview.isShorterThanTrip)
    }

    private fun testTrack(id: String, title: String, durationMs: Long): Track = Track(
        id = id,
        providerId = ProviderId.INNERTUBE,
        externalId = id,
        title = title,
        artist = "AUREN Artist",
        durationMs = durationMs,
    )
}
