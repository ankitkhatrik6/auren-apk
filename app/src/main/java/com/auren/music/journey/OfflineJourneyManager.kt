package com.auren.music.journey

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.auren.music.data.local.db.JourneyDao
import com.auren.music.data.local.db.OfflineJourneyEntity
import com.auren.music.data.local.prefs.AurenSettingsStore
import com.auren.music.domain.model.DestinationPlace
import com.auren.music.domain.model.JourneyDetail
import com.auren.music.domain.model.JourneyGeoMath
import com.auren.music.domain.model.JourneyRoute
import com.auren.music.domain.model.OfflineJourney
import com.auren.music.domain.model.OfflineJourneyStatus
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.BatchEnqueueResult
import com.auren.music.domain.repository.DownloadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.modules.SqlTileWriter
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.MapTileIndex
import java.io.ByteArrayInputStream
import java.io.File

data class OfflineJourneySaveResult(
    val offlineJourneyId: Long,
    val status: OfflineJourneyStatus,
    val savedTiles: Int,
    val expectedTiles: Int,
    val batchSongs: BatchEnqueueResult,
    val notice: String,
)

/**
 * Coordinates saving a planned or past Journey for offline use:
 * 1) Persists road route geometry and soundtrack track keys in Room (`offline_journeys`).
 * 2) Prefetches OpenStreetMap Mapnik corridor tiles politely into persistent internal files storage
 *    via OSMDroid's native [SqlTileWriter] so offline maps survive cache clearing.
 * 3) Enqueues all soundtrack songs through [DownloadRepository] (respecting Wi-Fi-only rules,
 *    quality preferences, cover art, and synced lyrics).
 */
class OfflineJourneyManager(
    private val context: Context,
    private val journeyDao: JourneyDao,
    private val downloadRepository: DownloadRepository,
    private val settingsStore: AurenSettingsStore,
    private val httpClient: OkHttpClient,
) {
    private val userAgent: String by lazy {
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0" }
        "AUREN/$version (${context.packageName})"
    }

    val offlineJourneys: Flow<List<OfflineJourney>> =
        journeyDao.observeOfflineJourneys().map { rows -> rows.map { it.toDomain() } }

    suspend fun saveJourneyOffline(
        originName: String,
        originLat: Double,
        originLon: Double,
        destination: DestinationPlace,
        route: JourneyRoute,
        soundtrackTracks: List<Track>,
        linkedJourneyId: Long? = null,
        onProgress: ((savedTiles: Int, totalTiles: Int, statusText: String) -> Unit)? = null,
    ): Result<OfflineJourneySaveResult> = withContext(Dispatchers.IO) {
        runCatching {
            ensurePersistentOsmStorage(context)
            val distinctTracks = soundtrackTracks.distinctBy { it.compositeKey }
            val trackKeysJson = JSONArray().apply {
                distinctTracks.forEach { put(it.compositeKey) }
            }.toString()
            val plan = OfflineJourneyTilePlanner.planCorridor(route.points, route.distanceMeters)
            val now = System.currentTimeMillis()
            val entity = OfflineJourneyEntity(
                linkedJourneyId = linkedJourneyId,
                title = "To ${destination.name}",
                originName = originName.ifBlank { "Current location" },
                originLat = originLat,
                originLon = originLon,
                destinationName = destination.name,
                destinationAddress = destination.address,
                destinationLat = destination.lat,
                destinationLon = destination.lon,
                routeLabel = route.label,
                plannedPolyline = JourneyGeoMath.encodePoints(route.points),
                plannedDistanceMeters = route.distanceMeters,
                plannedDurationSeconds = route.durationSeconds,
                trackKeysJson = trackKeysJson,
                trackCount = distinctTracks.size,
                minZoom = plan.minZoom,
                maxZoom = plan.maxZoom,
                expectedTiles = plan.tiles.size,
                savedTiles = 0,
                tileBytes = 0L,
                status = OfflineJourneyStatus.SAVING.name,
                errorMessage = null,
                savedAtEpochMs = now,
            )
            val offlineId = journeyDao.upsertOfflineJourney(entity)
            val persisted = entity.copy(id = offlineId)

            // Queue soundtrack tracks immediately (DownloadRepository enforces Wi-Fi-only + cover + lyrics).
            onProgress?.invoke(0, plan.tiles.size, "Queuing ${distinctTracks.size} soundtrack song(s)…")
            val batchSongs = downloadRepository.enqueueBatchDownload(distinctTracks).getOrElse {
                BatchEnqueueResult(0, 0, 0)
            }

            // Download corridor map tiles politely into persistent OSMDroid SQLite store.
            val wifiOnly = settingsStore.settings.first().wifiOnlyDownloads
            if (wifiOnly && !isWifiConnected()) {
                val msg = "Route & ${distinctTracks.size} song(s) queued — connect to Wi-Fi to save map tiles"
                journeyDao.upsertOfflineJourney(
                    persisted.copy(
                        status = OfflineJourneyStatus.PARTIAL.name,
                        errorMessage = msg,
                    ),
                )
                return@runCatching OfflineJourneySaveResult(
                    offlineJourneyId = offlineId,
                    status = OfflineJourneyStatus.PARTIAL,
                    savedTiles = 0,
                    expectedTiles = plan.tiles.size,
                    batchSongs = batchSongs,
                    notice = msg,
                )
            }

            val tileWriter = SqlTileWriter()
            val expiration = now + OFFLINE_TILE_TTL_MS
            var savedCount = 0
            var totalBytes = 0L
            var failedCount = 0

            try {
                plan.tiles.forEachIndexed { idx, coord ->
                    val index = MapTileIndex.getTileIndex(coord.z, coord.x, coord.y)
                    val alreadyExists = runCatching {
                        tileWriter.exists(TileSourceFactory.MAPNIK, index)
                    }.getOrDefault(false)

                    if (alreadyExists) {
                        savedCount++
                    } else {
                        val req = Request.Builder()
                            .url(coord.tileUrl())
                            .header("User-Agent", userAgent)
                            .build()
                        val tileBytes = runCatching {
                            httpClient.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) return@use null
                                resp.body.bytes()
                            }
                        }.getOrNull()
                        if (tileBytes != null && tileBytes.isNotEmpty()) {
                            val ok = runCatching {
                                tileWriter.saveFile(
                                    TileSourceFactory.MAPNIK,
                                    index,
                                    ByteArrayInputStream(tileBytes),
                                    expiration,
                                )
                            }.getOrDefault(false)
                            if (ok) {
                                savedCount++
                                totalBytes += tileBytes.size.toLong()
                            } else {
                                failedCount++
                            }
                        } else {
                            failedCount++
                        }
                        // Polite pacing for key-free OpenStreetMap tile servers.
                        delay(45L)
                    }

                    if ((idx + 1) % 6 == 0 || idx == plan.tiles.lastIndex) {
                        journeyDao.upsertOfflineJourney(
                            persisted.copy(
                                savedTiles = savedCount,
                                tileBytes = totalBytes,
                                status = OfflineJourneyStatus.SAVING.name,
                            ),
                        )
                        onProgress?.invoke(
                            savedCount,
                            plan.tiles.size,
                            "Saving map tiles $savedCount/${plan.tiles.size}…",
                        )
                    }
                }
            } catch (ce: CancellationException) {
                journeyDao.upsertOfflineJourney(
                    persisted.copy(
                        savedTiles = savedCount,
                        tileBytes = totalBytes,
                        status = OfflineJourneyStatus.PARTIAL.name,
                        errorMessage = "Cancelled",
                    ),
                )
                throw ce
            }

            val finalStatus = when {
                plan.tiles.isEmpty() -> OfflineJourneyStatus.READY
                savedCount == plan.tiles.size -> OfflineJourneyStatus.READY
                savedCount > 0 -> OfflineJourneyStatus.PARTIAL
                else -> OfflineJourneyStatus.FAILED
            }
            val notice = buildString {
                when (finalStatus) {
                    OfflineJourneyStatus.READY -> append("Saved offline: $savedCount map tiles")
                    OfflineJourneyStatus.PARTIAL -> append("Saved $savedCount/${plan.tiles.size} tiles")
                    OfflineJourneyStatus.FAILED -> append("Could not download map tiles")
                    OfflineJourneyStatus.SAVING -> append("Saving…")
                }
                if (batchSongs.queuedCount > 0) append(" • ${batchSongs.queuedCount} song(s) downloading")
                if (batchSongs.alreadySavedCount > 0) append(" • ${batchSongs.alreadySavedCount} ready")
                if (batchSongs.waitingWifiCount > 0) append(" • ${batchSongs.waitingWifiCount} waiting for Wi-Fi")
            }

            journeyDao.upsertOfflineJourney(
                persisted.copy(
                    savedTiles = savedCount,
                    tileBytes = totalBytes,
                    status = finalStatus.name,
                    errorMessage = if (failedCount > 0) "$failedCount tile(s) unavailable" else null,
                    savedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            OfflineJourneySaveResult(
                offlineJourneyId = offlineId,
                status = finalStatus,
                savedTiles = savedCount,
                expectedTiles = plan.tiles.size,
                batchSongs = batchSongs,
                notice = notice,
            )
        }
    }

    suspend fun savePastJourneyOffline(
        detail: JourneyDetail,
        onProgress: ((savedTiles: Int, totalTiles: Int, statusText: String) -> Unit)? = null,
    ): Result<OfflineJourneySaveResult> {
        val rec = detail.record
        val route = JourneyRoute(
            id = "past_${rec.id}",
            label = rec.routeLabel,
            points = rec.plannedPoints,
            distanceMeters = rec.plannedDistanceMeters,
            durationSeconds = rec.plannedDurationSeconds,
        )
        val dest = DestinationPlace(
            id = "past_dest_${rec.id}",
            name = rec.destinationName,
            subtitle = rec.destinationAddress,
            address = rec.destinationAddress,
            lat = rec.destinationLat,
            lon = rec.destinationLon,
            isPinned = true,
        )
        val tracks = detail.tracks.map { it.toFallbackTrack() }
        return saveJourneyOffline(
            originName = rec.originName,
            originLat = rec.originLat,
            originLon = rec.originLon,
            destination = dest,
            route = route,
            soundtrackTracks = tracks,
            linkedJourneyId = rec.id,
            onProgress = onProgress,
        )
    }

    suspend fun deleteOfflineJourney(id: Long) = withContext(Dispatchers.IO) {
        journeyDao.deleteOfflineJourney(id)
    }

    suspend fun totalOfflineTileBytes(): Long = withContext(Dispatchers.IO) {
        val dbTotal = journeyDao.totalOfflineTileBytes()
        if (dbTotal > 0L) return@withContext dbTotal
        val cacheDb = File(File(context.filesDir, "osmdroid/tiles"), "cache.db")
        if (cacheDb.exists()) cacheDb.length() else 0L
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun OfflineJourneyEntity.toDomain(): OfflineJourney {
        val keys = runCatching {
            val arr = JSONArray(trackKeysJson)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
        return OfflineJourney(
            id = id,
            linkedJourneyId = linkedJourneyId,
            title = title,
            originName = originName,
            originLat = originLat,
            originLon = originLon,
            destinationName = destinationName,
            destinationAddress = destinationAddress,
            destinationLat = destinationLat,
            destinationLon = destinationLon,
            routeLabel = routeLabel,
            plannedPoints = JourneyGeoMath.decodePoints(plannedPolyline),
            plannedDistanceMeters = plannedDistanceMeters,
            plannedDurationSeconds = plannedDurationSeconds,
            trackKeys = keys,
            minZoom = minZoom,
            maxZoom = maxZoom,
            expectedTiles = expectedTiles,
            savedTiles = savedTiles,
            tileBytes = tileBytes,
            status = OfflineJourneyStatus.fromKey(status),
            errorMessage = errorMessage,
            savedAtEpochMs = savedAtEpochMs,
        )
    }

    companion object {
        private const val OFFLINE_TILE_TTL_MS = 1000L * 60L * 60L * 24L * 90L // 90 days

        fun ensurePersistentOsmStorage(context: Context) {
            val cfg = Configuration.getInstance()
            val version = runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }.getOrNull().orEmpty().ifBlank { "1.0" }
            cfg.userAgentValue = "AUREN/$version (${context.packageName})"
            val basePath = File(context.filesDir, "osmdroid").apply { mkdirs() }
            val tileCache = File(basePath, "tiles").apply { mkdirs() }
            // Clean up any legacy Carto watermark tiles in both persistent and cache directories.
            File(tileCache, "CartoDarkMatter").takeIf { it.exists() }?.deleteRecursively()
            File(File(context.cacheDir, "osmdroid/tiles"), "CartoDarkMatter").takeIf { it.exists() }?.deleteRecursively()
            cfg.osmdroidBasePath = basePath
            cfg.osmdroidTileCache = tileCache
            cfg.expirationOverrideDuration = OFFLINE_TILE_TTL_MS
        }
    }
}
