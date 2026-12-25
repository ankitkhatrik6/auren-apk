package com.auren.music.journey

import com.auren.music.domain.model.DestinationPlace
import com.auren.music.domain.model.GeoPointData
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.RouteStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

interface GeocodingRepository {
    suspend fun searchDestinations(
        query: String,
        nearLat: Double? = null,
        nearLon: Double? = null,
        limit: Int = 8,
    ): Result<List<DestinationPlace>>

    suspend fun reverseGeocode(lat: Double, lon: Double): Result<String>
}

interface RouteRepository {
    suspend fun fetchRoutes(
        origin: GeoPointData,
        destination: GeoPointData,
    ): Result<List<JourneyRoute>>
}

object JourneyApiParsers {
    fun parsePhotonResponse(jsonBody: String): List<DestinationPlace> {
        val root = JSONObject(jsonBody)
        val features = root.optJSONArray("features") ?: return emptyList()
        val out = ArrayList<DestinationPlace>(features.length())
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val geometry = feature.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (!GeoPointData(lat, lon).isValid()) continue

            val props = feature.optJSONObject("properties") ?: JSONObject()
            val name = props.optString("name").trim()
                .ifBlank { props.optString("street").trim() }
                .ifBlank { props.optString("city").trim() }
                .ifBlank { "Dropped pin" }
            val parts = listOfNotNull(
                props.optString("street").takeIf { it.isNotBlank() && it != name },
                props.optString("city").takeIf { it.isNotBlank() && it != name },
                props.optString("state").takeIf { it.isNotBlank() },
                props.optString("country").takeIf { it.isNotBlank() },
            ).distinct()
            val address = if (parts.isNotEmpty()) parts.joinToString(", ") else "$lat, $lon"
            val subtitle = parts.take(2).joinToString(", ").ifBlank {
                props.optString("osm_value").replace("_", " ").replaceFirstChar { it.uppercase() }.ifBlank { "Location" }
            }
            val osmId = props.optLong("osm_id", 0L)
            val osmType = props.optString("osm_type", "n")
            val stableId = if (osmId != 0L) {
                "osm_${osmType}_${osmId}"
            } else {
                String.format(Locale.US, "pin_%.5f_%.5f", lat, lon)
            }
            out.add(
                DestinationPlace(
                    id = stableId,
                    name = name,
                    subtitle = subtitle,
                    address = address,
                    lat = lat,
                    lon = lon,
                    category = props.optString("osm_value").takeIf { it.isNotBlank() },
                ),
            )
        }
        return out
    }

    fun parseNominatimResponse(jsonBody: String): List<DestinationPlace> {
        val array = org.json.JSONArray(jsonBody)
        val out = ArrayList<DestinationPlace>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val lat = item.optString("lat").toDoubleOrNull() ?: continue
            val lon = item.optString("lon").toDoubleOrNull() ?: continue
            if (!GeoPointData(lat, lon).isValid()) continue

            val displayName = item.optString("display_name").trim()
            val primaryName = item.optString("name").trim()
                .ifBlank { displayName.substringBefore(",").trim() }
                .ifBlank { "Destination" }
            val remainder = displayName.substringAfter(",", "").trim()
            val subtitle = remainder.split(",").take(2).joinToString(", ") { it.trim() }.trim()
                .ifBlank { item.optString("type").replace("_", " ").replaceFirstChar { it.uppercase() }.ifBlank { "Location" } }
            val osmId = item.optLong("osm_id", 0L)
            val osmType = item.optString("osm_type", "n")
            val stableId = if (osmId != 0L) "osm_${osmType}_$osmId" else String.format(Locale.US, "pin_%.5f_%.5f", lat, lon)
            out.add(
                DestinationPlace(
                    id = stableId,
                    name = primaryName,
                    subtitle = subtitle,
                    address = displayName.ifBlank { subtitle },
                    lat = lat,
                    lon = lon,
                    category = item.optString("type").takeIf { it.isNotBlank() },
                ),
            )
        }
        return out
    }

    fun parseOsrmRoutes(jsonBody: String): List<JourneyRoute> {
        val root = JSONObject(jsonBody)
        val code = root.optString("code")
        if (code.isNotBlank() && !code.equals("Ok", ignoreCase = true)) {
            throw IOException(root.optString("message").ifBlank { "No drivable route found." })
        }
        val routesJson = root.optJSONArray("routes") ?: return emptyList()
        val results = ArrayList<JourneyRoute>(routesJson.length())
        for (i in 0 until routesJson.length()) {
            val r = routesJson.optJSONObject(i) ?: continue
            val distance = r.optDouble("distance", 0.0)
            val duration = r.optDouble("duration", 0.0)
            val geometry = r.optJSONObject("geometry") ?: continue
            val coords = geometry.optJSONArray("coordinates") ?: continue
            val points = ArrayList<GeoPointData>(coords.length())
            for (c in 0 until coords.length()) {
                val pair = coords.optJSONArray(c) ?: continue
                if (pair.length() < 2) continue
                val lon = pair.optDouble(0, Double.NaN)
                val lat = pair.optDouble(1, Double.NaN)
                val pt = GeoPointData(lat, lon)
                if (pt.isValid()) points.add(pt)
            }
            if (points.size < 2) continue

            val steps = mutableListOf<RouteStep>()
            val legs = r.optJSONArray("legs")
            var summaryName: String? = null
            if (legs != null && legs.length() > 0) {
                val leg0 = legs.optJSONObject(0)
                summaryName = leg0?.optString("summary")?.trim()?.takeIf { it.isNotBlank() }
                val legSteps = leg0?.optJSONArray("steps")
                if (legSteps != null) {
                    for (s in 0 until legSteps.length()) {
                        val st = legSteps.optJSONObject(s) ?: continue
                        val maneuver = st.optJSONObject("maneuver")
                        val type = maneuver?.optString("type").orEmpty()
                        val modifier = maneuver?.optString("modifier").orEmpty()
                        val roadName = st.optString("name").trim().takeIf { it.isNotBlank() }
                        val dist = st.optDouble("distance", 0.0)
                        val locArr = maneuver?.optJSONArray("location")
                        val stepLoc = if (locArr != null && locArr.length() >= 2) {
                            GeoPointData(locArr.optDouble(1), locArr.optDouble(0)).takeIf { it.isValid() }
                        } else null
                        val instruction = buildStepInstruction(type, modifier, roadName)
                        steps.add(RouteStep(instruction = instruction, distanceMeters = dist, roadName = roadName, location = stepLoc))
                    }
                }
            }
            val label = when {
                i == 0 && summaryName != null -> "Fastest · $summaryName"
                i == 0 -> "Fastest route"
                summaryName != null -> "Via $summaryName"
                else -> "Alternative ${i + 1}"
            }
            results.add(
                JourneyRoute(
                    id = "osrm_route_$i",
                    label = label,
                    points = points,
                    distanceMeters = distance,
                    durationSeconds = duration,
                    steps = steps,
                ),
            )
        }
        return results
    }

    private fun buildStepInstruction(type: String, modifier: String, roadName: String?): String {
        val roadSuffix = if (!roadName.isNullOrBlank()) " onto $roadName" else ""
        return when (type.lowercase(Locale.US)) {
            "depart" -> if (!roadName.isNullOrBlank()) "Head out on $roadName" else "Start your journey"
            "arrive" -> "Arrive at destination"
            "turn" -> when (modifier.lowercase(Locale.US)) {
                "left" -> "Turn left$roadSuffix"
                "right" -> "Turn right$roadSuffix"
                "slight left" -> "Keep slight left$roadSuffix"
                "slight right" -> "Keep slight right$roadSuffix"
                "sharp left" -> "Sharp left$roadSuffix"
                "sharp right" -> "Sharp right$roadSuffix"
                "uturn" -> "Make a U-turn$roadSuffix"
                else -> "Turn$roadSuffix"
            }
            "roundabout", "rotary" -> if (!roadName.isNullOrBlank()) "Take roundabout onto $roadName" else "Enter roundabout"
            "fork" -> if (modifier.contains("left", true)) "Keep left$roadSuffix" else "Keep right$roadSuffix"
            "merge" -> "Merge$roadSuffix"
            "new name", "continue" -> if (!roadName.isNullOrBlank()) "Continue on $roadName" else "Continue straight"
            else -> if (!roadName.isNullOrBlank()) "Continue on $roadName" else "Follow route"
        }
    }
}

class PhotonNominatimGeocodingRepository(
    private val httpClient: OkHttpClient,
    private val userAgent: String = "AUREN-Music-Journey/1.0 (Android)",
) : GeocodingRepository {

    override suspend fun searchDestinations(
        query: String,
        nearLat: Double?,
        nearLon: Double?,
        limit: Int,
    ): Result<List<DestinationPlace>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext Result.success(emptyList())

        val photonResult = runCatching {
            val urlBuilder = "https://photon.komoot.io/api/".toHttpUrl().newBuilder()
                .addQueryParameter("q", trimmed)
                .addQueryParameter("limit", limit.coerceIn(1, 15).toString())
            if (nearLat != null && nearLon != null && GeoPointData(nearLat, nearLon).isValid()) {
                urlBuilder.addQueryParameter("lat", String.format(Locale.US, "%.5f", nearLat))
                urlBuilder.addQueryParameter("lon", String.format(Locale.US, "%.5f", nearLon))
            }
            val request = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Search HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                JourneyApiParsers.parsePhotonResponse(body)
            }
        }

        if (photonResult.isSuccess && photonResult.getOrNull()?.isNotEmpty() == true) {
            return@withContext photonResult
        }

        // Fallback to Nominatim when Photon fails or returns empty
        runCatching {
            val url = "https://nominatim.openstreetmap.org/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", trimmed)
                .addQueryParameter("format", "jsonv2")
                .addQueryParameter("limit", limit.coerceIn(1, 10).toString())
                .addQueryParameter("addressdetails", "1")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Destination search unavailable (HTTP ${resp.code})")
                val body = resp.body?.string().orEmpty()
                JourneyApiParsers.parseNominatimResponse(body)
            }
        }.recoverCatching { fallbackErr ->
            val firstErr = photonResult.exceptionOrNull()
            throw firstErr ?: fallbackErr
        }
    }

    override suspend fun reverseGeocode(lat: Double, lon: Double): Result<String> = withContext(Dispatchers.IO) {
        if (!GeoPointData(lat, lon).isValid()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid coordinates"))
        }
        runCatching {
            val url = "https://nominatim.openstreetmap.org/reverse".toHttpUrl().newBuilder()
                .addQueryParameter("format", "jsonv2")
                .addQueryParameter("lat", String.format(Locale.US, "%.6f", lat))
                .addQueryParameter("lon", String.format(Locale.US, "%.6f", lon))
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Reverse geocode HTTP ${resp.code}")
                val obj = JSONObject(resp.body?.string().orEmpty())
                obj.optString("name").trim()
                    .ifBlank { obj.optString("display_name").substringBefore(",").trim() }
                    .ifBlank { String.format(Locale.US, "%.4f, %.4f", lat, lon) }
            }
        }
    }
}

class OsrmRouteRepository(
    private val httpClient: OkHttpClient,
    private val userAgent: String = "AUREN-Music-Journey/1.0 (Android)",
) : RouteRepository {
    override suspend fun fetchRoutes(
        origin: GeoPointData,
        destination: GeoPointData,
    ): Result<List<JourneyRoute>> = withContext(Dispatchers.IO) {
        if (!origin.isValid() || !destination.isValid()) {
            return@withContext Result.failure(IllegalArgumentException("Invalid origin or destination coordinates."))
        }
        runCatching {
            val coords = String.format(
                Locale.US,
                "%.6f,%.6f;%.6f,%.6f",
                origin.lon,
                origin.lat,
                destination.lon,
                destination.lat,
            )
            val url = "https://router.project-osrm.org/route/v1/driving/$coords".toHttpUrl().newBuilder()
                .addQueryParameter("overview", "full")
                .addQueryParameter("geometries", "geojson")
                .addQueryParameter("alternatives", "true")
                .addQueryParameter("steps", "true")
                .build()
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept", "application/json")
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Routing service unavailable (HTTP ${resp.code}). Please try again.")
                }
                val body = resp.body?.string().orEmpty()
                val parsed = JourneyApiParsers.parseOsrmRoutes(body)
                if (parsed.isEmpty()) throw IOException("No road route found between these points.")
                parsed
            }
        }
    }
}
