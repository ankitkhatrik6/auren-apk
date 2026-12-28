package com.auren.music

import com.auren.music.domain.model.GeoPointData
import com.auren.music.journey.OfflineJourneyTilePlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineJourneyTilePlannerTest {

    @Test
    fun latLonToTile_originAndBounds() {
        val z0 = OfflineJourneyTilePlanner.latLonToTile(0.0, 0.0, 0)
        assertEquals(0, z0.z)
        assertEquals(0, z0.x)
        assertEquals(0, z0.y)

        // London approx (51.5074, -0.1278) at zoom 10 -> x=511, y=340
        val london = OfflineJourneyTilePlanner.latLonToTile(51.5074, -0.1278, 10)
        assertEquals(10, london.z)
        assertEquals(511, london.x)
        assertEquals(340, london.y)
        assertEquals("https://tile.openstreetmap.org/10/511/340.png", london.tileUrl())

        // Polar extremes clamp safely within [0, 2^z - 1]
        val north = OfflineJourneyTilePlanner.latLonToTile(90.0, 180.0, 12)
        val south = OfflineJourneyTilePlanner.latLonToTile(-90.0, -180.0, 12)
        val maxCoord = (1 shl 12) - 1
        assertTrue(north.x in 0..maxCoord && north.y in 0..maxCoord)
        assertTrue(south.x in 0..maxCoord && south.y in 0..maxCoord)
    }

    @Test
    fun planCorridor_emptyOrInvalidPoints_returnsEmpty() {
        val plan = OfflineJourneyTilePlanner.planCorridor(emptyList(), distanceMeters = 5_000.0)
        assertTrue(plan.tiles.isEmpty())
    }

    @Test
    fun planCorridor_shortRoute_deduplicatesAndRespectsCap() {
        val points = listOf(
            GeoPointData(37.7749, -122.4194),
            GeoPointData(37.7810, -122.4110),
            GeoPointData(37.7897, -122.4014),
        )
        val plan = OfflineJourneyTilePlanner.planCorridor(points, distanceMeters = 2_400.0)
        assertTrue(plan.tiles.isNotEmpty())
        assertTrue(plan.tiles.size <= OfflineJourneyTilePlanner.MAX_OFFLINE_TILES)
        assertEquals(plan.tiles.size, plan.tiles.distinct().size)
        assertTrue(plan.minZoom <= plan.maxZoom)
    }

    @Test
    fun planCorridor_longRoute_staysWithinTileCap() {
        val points = listOf(
            GeoPointData(37.7749, -122.4194), // SF
            GeoPointData(36.7783, -119.4179), // Central Valley
            GeoPointData(34.0522, -118.2437), // LA
        )
        val plan = OfflineJourneyTilePlanner.planCorridor(points, distanceMeters = 615_000.0)
        assertTrue(plan.tiles.isNotEmpty())
        assertTrue(plan.tiles.size <= OfflineJourneyTilePlanner.MAX_OFFLINE_TILES)
        assertEquals(plan.tiles.size, plan.tiles.distinct().size)
    }
}
