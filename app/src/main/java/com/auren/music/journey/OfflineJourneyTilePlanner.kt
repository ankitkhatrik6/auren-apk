package com.auren.music.journey

import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyGeoMath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

data class OsmTileCoord(
    val z: Int,
    val x: Int,
    val y: Int,
) {
    fun tileUrl(): String = "https://tile.openstreetmap.org/$z/$x/$y.png"
}

data class TilePlan(
    val minZoom: Int,
    val maxZoom: Int,
    val tiles: List<OsmTileCoord>,
)

/**
 * Pure, unit-testable Web Mercator corridor tile planner for Offline Saved Journeys.
 * Caps total tile count responsibly to respect OpenStreetMap tile-usage guidelines.
 */
object OfflineJourneyTilePlanner {
    const val MAX_OFFLINE_TILES = 240

    fun latLonToTile(lat: Double, lon: Double, zoom: Int): OsmTileCoord {
        val safeZoom = zoom.coerceIn(0, 19)
        val n = 1 shl safeZoom
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val latRad = Math.toRadians(clampedLat)
        val rawX = ((lon + 180.0) / 360.0) * n
        val rawY = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
        val x = floor(rawX).toInt().coerceIn(0, n - 1)
        val y = floor(rawY).toInt().coerceIn(0, n - 1)
        return OsmTileCoord(safeZoom, x, y)
    }

    fun planCorridor(
        points: List<GeoPointData>,
        distanceMeters: Double = 0.0,
        maxTiles: Int = MAX_OFFLINE_TILES,
    ): TilePlan {
        val valid = points.filter { it.isValid() }
        if (valid.isEmpty()) return TilePlan(minZoom = 12, maxZoom = 12, tiles = emptyList())

        val candidates: List<IntRange> = when {
            distanceMeters in 1.0..12_000.0 -> listOf(12..15, 12..14, 11..13, 10..12, 9..11)
            distanceMeters in 12_001.0..45_000.0 -> listOf(12..14, 11..13, 10..12, 9..11)
            else -> listOf(11..13, 10..12, 9..11, 8..10)
        }

        val effectiveMax = maxTiles.coerceAtLeast(16)
        for (range in candidates) {
            val tiles = collectTilesForZoomRange(valid, range, effectiveMax)
            if (tiles.size <= effectiveMax) {
                return TilePlan(minZoom = range.first, maxZoom = range.last, tiles = tiles)
            }
        }

        // Guaranteed bounded fallback for ultra-long cross-continental trips.
        val fallbackRange = 8..10
        val capped = collectTilesForZoomRange(valid, fallbackRange, effectiveMax).take(effectiveMax)
        return TilePlan(minZoom = fallbackRange.first, maxZoom = fallbackRange.last, tiles = capped)
    }

    private fun collectTilesForZoomRange(
        points: List<GeoPointData>,
        zoomRange: IntRange,
        cap: Int,
    ): List<OsmTileCoord> {
        val result = LinkedHashSet<OsmTileCoord>()
        val sampled = interpolateAlongPolyline(points, maxSamples = 96)
        for (z in zoomRange) {
            val n = 1 shl z
            val radius = if (z == zoomRange.first) 1 else 0
            for (pt in sampled) {
                val center = latLonToTile(pt.lat, pt.lon, z)
                for (dx in -radius..radius) {
                    for (dy in -radius..radius) {
                        val tx = (center.x + dx).coerceIn(0, n - 1)
                        val ty = (center.y + dy).coerceIn(0, n - 1)
                        result.add(OsmTileCoord(z, tx, ty))
                        if (result.size > cap) return result.toList()
                    }
                }
            }
            // Extra 1-tile ring around origin & destination at the highest zoom so endpoints look crisp.
            if (z == zoomRange.last) {
                listOf(points.first(), points.last()).forEach { endpoint ->
                    val c = latLonToTile(endpoint.lat, endpoint.lon, z)
                    for (dx in -1..1) {
                        for (dy in -1..1) {
                            result.add(OsmTileCoord(z, (c.x + dx).coerceIn(0, n - 1), (c.y + dy).coerceIn(0, n - 1)))
                            if (result.size > cap) return result.toList()
                        }
                    }
                }
            }
        }
        return result.toList()
    }

    internal fun interpolateAlongPolyline(
        points: List<GeoPointData>,
        maxSamples: Int = 96,
    ): List<GeoPointData> {
        if (points.size <= 1) return points
        val stepCount = min(maxSamples, max(points.size, 24))
        val cumulative = DoubleArray(points.size)
        var total = 0.0
        for (i in 1 until points.size) {
            total += JourneyGeoMath.distanceMeters(
                points[i - 1].lat,
                points[i - 1].lon,
                points[i].lat,
                points[i].lon,
            )
            cumulative[i] = total
        }
        if (total <= 1.0) return listOf(points.first(), points.last())

        val sampled = ArrayList<GeoPointData>(stepCount + 1)
        sampled.add(points.first())
        var segIdx = 0
        for (s in 1 until stepCount) {
            val targetDist = (total * s) / stepCount
            while (segIdx < points.lastIndex - 1 && cumulative[segIdx + 1] < targetDist) {
                segIdx++
            }
            val segStart = cumulative[segIdx]
            val segEnd = cumulative[segIdx + 1]
            val segLen = (segEnd - segStart).coerceAtLeast(0.0001)
            val t = ((targetDist - segStart) / segLen).coerceIn(0.0, 1.0)
            val a = points[segIdx]
            val b = points[segIdx + 1]
            sampled.add(GeoPointData(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t))
        }
        sampled.add(points.last())
        return sampled
    }
}
