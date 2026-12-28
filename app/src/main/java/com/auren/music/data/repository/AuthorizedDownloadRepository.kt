package com.auren.music.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.auren.music.data.local.db.DownloadDao
import com.auren.music.data.local.db.DownloadEntity
import com.auren.music.data.local.prefs.AurenSettingsStore
import com.auren.music.data.local.toDomain
import com.auren.music.data.lyrics.LyricsEngine
import com.auren.music.data.provider.ProviderRegistry
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadQualityPreference
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.ResolvedStream
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.BatchEnqueueResult
import com.auren.music.domain.repository.DownloadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Unified app-private offline download manager for AUREN.
 *
 * Supports:
 * - Local audio tracks copied into app-private storage.
 * - InnerTubeX streaming tracks resolved at download time with session-matched HTTP headers,
 *   quality selection, automatic expired-URL re-resolution on resume/retry, and HTTP Range resume.
 * - Bundled offline cover art (stored beside audio inside internal filesDir) and synced lyrics
 *   persisted into Room's lyrics cache.
 * - Strict Wi-Fi-only enforcement using ConnectivityManager (queues items in WAITING_WIFI state).
 * - Concurrency cap (max 2 simultaneous transfers) so bulk album, playlist, and journey downloads
 *   stay smooth and battery-friendly.
 */
class AuthorizedDownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val httpClient: OkHttpClient,
    private val providerRegistry: ProviderRegistry? = null,
    private val lyricsEngine: LyricsEngine? = null,
    private val settingsStore: AurenSettingsStore? = null,
) : DownloadRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val concurrencySemaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)

    private val downloadsDir: File by lazy {
        File(context.filesDir, "offline_audio").apply { mkdirs() }
    }

    override fun observeDownloads(): Flow<List<DownloadItem>> =
        downloadDao.observeDownloads().map { list -> list.map { it.toDomain() } }

    override suspend fun getCompletedDownload(trackCompositeKey: String): DownloadItem? =
        withContext(Dispatchers.IO) {
            val entity = downloadDao.getCompletedDownload(trackCompositeKey) ?: return@withContext null
            val path = entity.localFilePath ?: return@withContext null
            val file = File(path)
            if (!file.exists() || file.length() <= 0L) return@withContext null
            entity.toDomain()
        }

    override suspend fun getDownloadsForKeys(keys: List<String>): List<DownloadItem> =
        withContext(Dispatchers.IO) {
            if (keys.isEmpty()) return@withContext emptyList()
            downloadDao.getCompletedDownloadsForKeys(keys).map { it.toDomain() }
        }

    override suspend fun enqueueDownload(track: Track): Result<DownloadState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val existing = downloadDao.getDownload(track.compositeKey)
                if (existing?.state == DownloadState.COMPLETED.name) {
                    val file = existing.localFilePath?.let(::File)
                    if (file != null && file.exists() && file.length() > 0L) {
                        return@runCatching DownloadState.COMPLETED
                    }
                }

                if (track.providerId == ProviderId.LOCAL) {
                    saveLocalTrack(track).getOrThrow()
                    return@runCatching DownloadState.COMPLETED
                }

                val settings = settingsStore?.settings?.first()
                val waitingForWifi = settings?.wifiOnlyDownloads == true && !isWifiConnected()
                val initialState = if (waitingForWifi) DownloadState.WAITING_WIFI else DownloadState.QUEUED

                val targetFile = File(downloadsDir, "${safeFileKey(track.compositeKey)}.audio")
                val entity = DownloadEntity(
                    trackCompositeKey = track.compositeKey,
                    title = track.title,
                    artist = track.artist,
                    artworkUrl = existing?.artworkUrl?.takeIf { it.startsWith("file://") } ?: track.artworkUrl,
                    sourceUrl = existing?.sourceUrl.orEmpty(),
                    localFilePath = targetFile.absolutePath,
                    bytesDownloaded = if (targetFile.exists()) targetFile.length() else 0L,
                    totalBytes = existing?.totalBytes ?: 0L,
                    state = initialState.name,
                    errorMessage = if (waitingForWifi) "Waiting for Wi-Fi connection" else null,
                    updatedAtEpochMs = System.currentTimeMillis(),
                    providerId = track.providerId.key,
                    externalId = track.externalId,
                    album = track.album,
                    durationMs = track.durationMs,
                    mimeType = existing?.mimeType,
                    hasLyrics = existing?.hasLyrics ?: false,
                    remoteArtworkUrl = track.artworkUrl ?: existing?.remoteArtworkUrl,
                )
                downloadDao.upsert(entity)
                if (!waitingForWifi) {
                    startProviderDownloadJob(entity)
                }
                initialState
            }
        }

    override suspend fun enqueueBatchDownload(tracks: List<Track>): Result<BatchEnqueueResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                var queued = 0
                var waitingWifi = 0
                var alreadySaved = 0
                tracks.distinctBy { it.compositeKey }.forEach { track ->
                    when (enqueueDownload(track).getOrNull()) {
                        DownloadState.COMPLETED -> alreadySaved++
                        DownloadState.WAITING_WIFI -> waitingWifi++
                        DownloadState.QUEUED, DownloadState.DOWNLOADING -> queued++
                        else -> Unit
                    }
                }
                BatchEnqueueResult(
                    queuedCount = queued,
                    waitingWifiCount = waitingWifi,
                    alreadySavedCount = alreadySaved,
                )
            }
        }

    override suspend fun enqueueAuthorizedDownload(track: Track, authorizedUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!authorizedUrl.startsWith("https://") && !authorizedUrl.startsWith("http://")) {
                return@withContext Result.failure(
                    IllegalArgumentException("Only direct HTTP(S) audio URLs can be downloaded."),
                )
            }
            val settings = settingsStore?.settings?.first()
            val waitingForWifi = settings?.wifiOnlyDownloads == true && !isWifiConnected()
            val targetFile = File(downloadsDir, "${safeFileKey(track.compositeKey)}.audio")
            val entity = DownloadEntity(
                trackCompositeKey = track.compositeKey,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                sourceUrl = authorizedUrl,
                localFilePath = targetFile.absolutePath,
                bytesDownloaded = 0L,
                totalBytes = 0L,
                state = if (waitingForWifi) DownloadState.WAITING_WIFI.name else DownloadState.QUEUED.name,
                errorMessage = if (waitingForWifi) "Waiting for Wi-Fi connection" else null,
                updatedAtEpochMs = System.currentTimeMillis(),
                providerId = track.providerId.key,
                externalId = track.externalId,
                album = track.album,
                durationMs = track.durationMs,
                remoteArtworkUrl = track.artworkUrl,
            )
            downloadDao.upsert(entity)
            if (!waitingForWifi) {
                startDirectUrlDownloadJob(entity, headers = emptyMap(), allowRefresh = false)
            }
            Result.success(Unit)
        }

    override suspend fun saveLocalTrack(track: Track): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(track.providerId == ProviderId.LOCAL) { "Only local audio can be saved directly." }
            val source = track.localUri?.let(Uri::parse) ?: error("Audio file is no longer available.")
            val extension = source.lastPathSegment?.substringAfterLast('.', "audio")
                ?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "audio"
            val target = File(downloadsDir, "${safeFileKey(track.compositeKey)}.$extension")
            val input = if (source.scheme == "file") File(source.path!!).inputStream()
            else context.contentResolver.openInputStream(source) ?: error("Could not read audio file.")
            input.use { inStream -> target.outputStream().use { out -> inStream.copyTo(out) } }
            require(target.length() > 0L) { "Audio file is empty." }

            val entity = DownloadEntity(
                trackCompositeKey = track.compositeKey,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                sourceUrl = source.toString(),
                localFilePath = target.absolutePath,
                bytesDownloaded = target.length(),
                totalBytes = target.length(),
                state = DownloadState.COMPLETED.name,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
                providerId = track.providerId.key,
                externalId = track.externalId,
                album = track.album,
                durationMs = track.durationMs,
                hasLyrics = false,
                remoteArtworkUrl = track.artworkUrl,
            )
            downloadDao.upsert(entity)
            enrichArtworkAndLyricsAsync(track, track.compositeKey, track.artworkUrl)
        }
    }

    override suspend fun pause(trackCompositeKey: String) {
        activeJobs.remove(trackCompositeKey)?.cancel()
        downloadDao.getDownload(trackCompositeKey)?.let { entity ->
            if (entity.state == DownloadState.DOWNLOADING.name ||
                entity.state == DownloadState.QUEUED.name ||
                entity.state == DownloadState.WAITING_WIFI.name
            ) {
                downloadDao.upsert(
                    entity.copy(
                        state = DownloadState.PAUSED.name,
                        errorMessage = null,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
    }

    override suspend fun resume(trackCompositeKey: String) {
        val entity = downloadDao.getDownload(trackCompositeKey) ?: return
        val settings = settingsStore?.settings?.first()
        if (settings?.wifiOnlyDownloads == true && !isWifiConnected()) {
            downloadDao.upsert(
                entity.copy(
                    state = DownloadState.WAITING_WIFI.name,
                    errorMessage = "Waiting for Wi-Fi connection",
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            return
        }
        if (entity.providerId != ProviderId.LOCAL.key && entity.externalId.isNotBlank() && providerRegistry != null) {
            startProviderDownloadJob(entity.copy(errorMessage = null))
        } else if (entity.sourceUrl.startsWith("http")) {
            startDirectUrlDownloadJob(entity.copy(errorMessage = null), headers = emptyMap(), allowRefresh = false)
        }
    }

    override suspend fun cancel(trackCompositeKey: String) {
        activeJobs.remove(trackCompositeKey)?.cancel()
        downloadDao.getDownload(trackCompositeKey)?.let { entity ->
            entity.localFilePath?.let { path -> File(path).delete() }
            deleteCoverFile(entity.trackCompositeKey)
            downloadDao.upsert(
                entity.copy(
                    bytesDownloaded = 0L,
                    state = DownloadState.CANCELLED.name,
                    errorMessage = null,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    override suspend fun retry(trackCompositeKey: String) {
        resume(trackCompositeKey)
    }

    override suspend fun retryWaitingForWifi(): Int = withContext(Dispatchers.IO) {
        val waiting = downloadDao.getDownloadsByState(DownloadState.WAITING_WIFI.name)
        if (waiting.isEmpty()) return@withContext 0
        val settings = settingsStore?.settings?.first()
        if (settings?.wifiOnlyDownloads == true && !isWifiConnected()) return@withContext 0
        var started = 0
        waiting.forEach { entity ->
            if (entity.providerId != ProviderId.LOCAL.key && entity.externalId.isNotBlank() && providerRegistry != null) {
                startProviderDownloadJob(entity.copy(errorMessage = null))
                started++
            } else if (entity.sourceUrl.startsWith("http")) {
                startDirectUrlDownloadJob(entity.copy(errorMessage = null), headers = emptyMap(), allowRefresh = false)
                started++
            }
        }
        started
    }

    override suspend fun deleteDownloadedFile(trackCompositeKey: String) {
        activeJobs.remove(trackCompositeKey)?.cancel()
        downloadDao.getDownload(trackCompositeKey)?.let { entity ->
            entity.localFilePath?.let { path ->
                File(path).delete()
                File("$path.part").takeIf { it.exists() }?.delete()
            }
            deleteCoverFile(entity.trackCompositeKey)
        }
        downloadDao.delete(trackCompositeKey)
    }

    override suspend fun getTotalDownloadedBytes(): Long = withContext(Dispatchers.IO) {
        val audioBytes = downloadDao.totalCompletedBytes()
        val coverBytes = downloadsDir.listFiles()
            ?.filter { it.name.endsWith("_cover.img") }
            ?.sumOf { it.length() }
            ?: 0L
        audioBytes + coverBytes
    }

    private fun startProviderDownloadJob(initial: DownloadEntity) {
        activeJobs.remove(initial.trackCompositeKey)?.cancel()
        val job = scope.launch {
            downloadDao.upsert(
                initial.copy(
                    state = DownloadState.QUEUED.name,
                    errorMessage = null,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ),
            )
            concurrencySemaphore.withPermit {
                val track = initial.toDomain().toTrack()
                try {
                    val settings = settingsStore?.settings?.first()
                    if (settings?.wifiOnlyDownloads == true && !isWifiConnected()) {
                        downloadDao.upsert(
                            initial.copy(
                                state = DownloadState.WAITING_WIFI.name,
                                errorMessage = "Waiting for Wi-Fi connection",
                                updatedAtEpochMs = System.currentTimeMillis(),
                            ),
                        )
                        return@withPermit
                    }

                    val registry = providerRegistry
                        ?: throw IllegalStateException("Streaming resolver unavailable")
                    val provider = registry.require(track.providerId)
                    val preferHigh = settings?.downloadQuality != DownloadQualityPreference.STANDARD

                    downloadDao.upsert(
                        initial.copy(
                            state = DownloadState.DOWNLOADING.name,
                            errorMessage = null,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )

                    val resolved = resolvePlayableDirectStream(provider, track, preferHigh, forceRefresh = false)
                    val updatedInitial = initial.copy(
                        sourceUrl = resolved.uri,
                        mimeType = resolved.mimeType ?: initial.mimeType,
                    )
                    val targetFile = resolvedTargetFile(updatedInitial)
                    downloadWithOptionalRefresh(
                        entity = updatedInitial,
                        file = targetFile,
                        initialStream = resolved,
                        preferHigh = preferHigh,
                        track = track,
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    val file = initial.localFilePath?.let(::File)
                    downloadDao.upsert(
                        initial.copy(
                            bytesDownloaded = if (file != null && file.exists()) file.length() else 0L,
                            state = DownloadState.FAILED.name,
                            errorMessage = e.message ?: "Download failed",
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                } finally {
                    activeJobs.remove(initial.trackCompositeKey)
                }
            }
        }
        activeJobs[initial.trackCompositeKey] = job
    }

    private suspend fun downloadWithOptionalRefresh(
        entity: DownloadEntity,
        file: File,
        initialStream: ResolvedStream.Direct,
        preferHigh: Boolean,
        track: Track,
    ) {
        val attemptResult = runCatching {
            executeHttpDownload(
                entity = entity,
                file = file,
                url = initialStream.uri,
                headers = initialStream.headers,
                track = track,
            )
        }
        if (attemptResult.isSuccess) return

        val err = attemptResult.exceptionOrNull()
        if (err is CancellationException) throw err
        val shouldRefresh = err is ExpiredStreamException || err is RangeNotSatisfiableException
        if (!shouldRefresh || providerRegistry == null) {
            throw err ?: IllegalStateException("Download failed")
        }

        // URL expired or range stale: invalidate stream cache, remove incompatible partial file, re-resolve once.
        if (err is RangeNotSatisfiableException && file.exists()) file.delete()
        if (err is ExpiredStreamException && file.exists()) file.delete()
        val provider = providerRegistry.require(track.providerId)
        val refreshed = resolvePlayableDirectStream(provider, track, preferHigh, forceRefresh = true)
        executeHttpDownload(
            entity = entity.copy(
                sourceUrl = refreshed.uri,
                mimeType = refreshed.mimeType ?: entity.mimeType,
            ),
            file = resolvedTargetFile(entity.copy(mimeType = refreshed.mimeType ?: entity.mimeType)),
            url = refreshed.uri,
            headers = refreshed.headers,
            track = track,
        )
    }

    private suspend fun resolvePlayableDirectStream(
        provider: com.auren.music.domain.repository.MusicProvider,
        track: Track,
        preferHigh: Boolean,
        forceRefresh: Boolean,
    ): ResolvedStream.Direct {
        if (forceRefresh) {
            provider.invalidateStream(track)
        }
        return when (val resolved = provider.resolveStream(track, preferHigh)) {
            is ResolvedStream.Direct -> {
                val isHls = resolved.mimeType?.contains("mpegurl", ignoreCase = true) == true ||
                    resolved.uri.contains(".m3u8", ignoreCase = true)
                if (isHls) {
                    throw IllegalStateException("This track only provides an HLS stream and cannot be saved offline yet.")
                }
                resolved
            }
            is ResolvedStream.Unavailable -> {
                throw IllegalStateException(resolved.reason.ifBlank { "Track stream is unavailable." })
            }
        }
    }

    private fun startDirectUrlDownloadJob(
        initial: DownloadEntity,
        headers: Map<String, String>,
        allowRefresh: Boolean,
    ) {
        activeJobs.remove(initial.trackCompositeKey)?.cancel()
        val job = scope.launch {
            concurrencySemaphore.withPermit {
                val file = resolvedTargetFile(initial)
                try {
                    executeHttpDownload(
                        entity = initial,
                        file = file,
                        url = initial.sourceUrl,
                        headers = headers,
                        track = initial.toDomain().toTrack(),
                    )
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    if (allowRefresh) {
                        throw e
                    }
                    downloadDao.upsert(
                        initial.copy(
                            localFilePath = file.absolutePath,
                            bytesDownloaded = if (file.exists()) file.length() else 0L,
                            state = DownloadState.FAILED.name,
                            errorMessage = e.message ?: "Download failed",
                            updatedAtEpochMs = System.currentTimeMillis(),
                        ),
                    )
                } finally {
                    activeJobs.remove(initial.trackCompositeKey)
                }
            }
        }
        activeJobs[initial.trackCompositeKey] = job
    }

    private suspend fun executeHttpDownload(
        entity: DownloadEntity,
        file: File,
        url: String,
        headers: Map<String, String>,
        track: Track,
    ) {
        downloadDao.upsert(
            entity.copy(
                localFilePath = file.absolutePath,
                state = DownloadState.DOWNLOADING.name,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )

        val probe = probeRangeSupport(url, headers)
        val finalMime = entity.mimeType ?: probe.mimeType
        val totalBytes: Long = if (probe.supportsRanges && probe.totalBytes >= MIN_RANGE_FILE_BYTES) {
            executeParallelChunkedDownload(
                entity = entity.copy(mimeType = finalMime),
                file = file,
                url = url,
                headers = headers,
                totalBytes = probe.totalBytes,
            )
            probe.totalBytes
        } else {
            executeSingleStreamDownload(
                entity = entity.copy(mimeType = finalMime),
                file = file,
                url = url,
                headers = headers,
            )
        }

        if (!file.exists() || file.length() <= 0L) {
            throw IllegalStateException("Downloaded audio file verification failed")
        }

        // Mark audio COMPLETED immediately so offline playback is ready right away.
        val verifiedSize = file.length()
        downloadDao.upsert(
            entity.copy(
                localFilePath = file.absolutePath,
                bytesDownloaded = verifiedSize,
                totalBytes = if (totalBytes > 0L) totalBytes else verifiedSize,
                mimeType = finalMime,
                state = DownloadState.COMPLETED.name,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )

        // Cover art & synced lyrics attach concurrently without stalling song completion.
        enrichArtworkAndLyricsAsync(
            track = track,
            trackCompositeKey = entity.trackCompositeKey,
            remoteArtworkUrl = entity.remoteArtworkUrl ?: entity.artworkUrl,
        )
    }

    private data class RangeProbe(
        val supportsRanges: Boolean,
        val totalBytes: Long,
        val mimeType: String?,
    )

    private fun probeRangeSupport(url: String, headers: Map<String, String>): RangeProbe {
        val reqBuilder = buildBaseRequest(url, headers).header("Range", "bytes=0-0")
        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            when (resp.code) {
                403, 410 -> throw ExpiredStreamException("Stream link expired (HTTP ${resp.code})")
            }
            val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
            if (resp.code == 206) {
                val contentRange = resp.header("Content-Range")
                val total = contentRange?.substringAfter('/')?.trim()?.toLongOrNull() ?: 0L
                if (total > 0L) {
                    return RangeProbe(supportsRanges = true, totalBytes = total, mimeType = mime)
                }
            }
            val contentLen = resp.body.contentLength().coerceAtLeast(0L)
            return RangeProbe(supportsRanges = false, totalBytes = contentLen, mimeType = mime)
        }
    }

    private suspend fun executeParallelChunkedDownload(
        entity: DownloadEntity,
        file: File,
        url: String,
        headers: Map<String, String>,
        totalBytes: Long,
    ) {
        val partFile = File("${file.absolutePath}.part")
        if (partFile.exists()) partFile.delete()
        partFile.parentFile?.mkdirs()

        val ranges = ArrayList<LongRange>()
        var offset = 0L
        while (offset < totalBytes) {
            val end = (offset + CHUNK_SIZE_BYTES - 1L).coerceAtMost(totalBytes - 1L)
            ranges.add(offset..end)
            offset = end + 1L
        }

        val downloadedCounter = AtomicLong(0L)
        val lastReportMs = AtomicLong(0L)
        val channel = Channel<LongRange>(Channel.UNLIMITED)
        ranges.forEach { channel.trySend(it) }
        channel.close()

        val raf = RandomAccessFile(partFile, "rw")
        try {
            raf.setLength(totalBytes)
            val fileChannel = raf.channel
            val workerCount = PARALLEL_CHUNKS.coerceAtMost(ranges.size)
            coroutineScope {
                val workers = (0 until workerCount).map {
                    async(Dispatchers.IO) {
                        val readBuf = ByteArray(BUFFER_SIZE_BYTES)
                        for (range in channel) {
                            var writePos = range.first
                            var attempt = 0
                            while (true) {
                                try {
                                    val req = buildBaseRequest(url, headers)
                                        .header("Range", "bytes=$writePos-${range.last}")
                                        .build()
                                    httpClient.newCall(req).execute().use { resp ->
                                        when (resp.code) {
                                            403, 410 -> throw ExpiredStreamException("Stream link expired (HTTP ${resp.code})")
                                            416 -> throw RangeNotSatisfiableException("Partial range no longer valid")
                                        }
                                        if (resp.code != 206 && resp.code != 200) {
                                            throw IllegalStateException("Chunk HTTP ${resp.code}")
                                        }
                                        val input = resp.body.byteStream()
                                        while (true) {
                                            val read = input.read(readBuf)
                                            if (read <= 0) break
                                            val bb = ByteBuffer.wrap(readBuf, 0, read)
                                            var writtenFromChunk = 0
                                            while (bb.hasRemaining()) {
                                                writtenFromChunk += fileChannel.write(bb, writePos + writtenFromChunk)
                                            }
                                            writePos += read
                                            val totalDone = downloadedCounter.addAndGet(read.toLong())
                                            val now = System.currentTimeMillis()
                                            val prev = lastReportMs.get()
                                            if (now - prev > PROGRESS_THROTTLE_MS && lastReportMs.compareAndSet(prev, now)) {
                                                downloadDao.upsert(
                                                    entity.copy(
                                                        localFilePath = file.absolutePath,
                                                        bytesDownloaded = totalDone.coerceAtMost(totalBytes),
                                                        totalBytes = totalBytes,
                                                        state = DownloadState.DOWNLOADING.name,
                                                        errorMessage = null,
                                                        updatedAtEpochMs = now,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                    break
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (ex: ExpiredStreamException) {
                                    throw ex
                                } catch (ex: RangeNotSatisfiableException) {
                                    throw ex
                                } catch (ex: Exception) {
                                    attempt++
                                    if (attempt >= 2) throw ex
                                }
                            }
                        }
                    }
                }
                workers.awaitAll()
            }
            fileChannel.force(true)
        } catch (t: Throwable) {
            runCatching { raf.close() }
            if (partFile.exists()) partFile.delete()
            throw t
        }
        raf.close()

        if (!partFile.exists() || partFile.length() != totalBytes) {
            partFile.delete()
            throw IllegalStateException("Downloaded audio size mismatch")
        }
        if (file.exists()) file.delete()
        if (!partFile.renameTo(file)) {
            partFile.copyTo(file, overwrite = true)
            partFile.delete()
        }
    }

    private suspend fun executeSingleStreamDownload(
        entity: DownloadEntity,
        file: File,
        url: String,
        headers: Map<String, String>,
    ): Long {
        val existingBytes = if (file.exists()) file.length() else 0L
        val reqBuilder = buildBaseRequest(url, headers)
        if (existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            when (resp.code) {
                403, 410 -> throw ExpiredStreamException("Stream link expired (HTTP ${resp.code})")
                416 -> throw RangeNotSatisfiableException("Partial file range no longer valid")
            }
            if (!resp.isSuccessful && resp.code != 206) {
                throw IllegalStateException("Server returned HTTP ${resp.code}")
            }
            val body = resp.body
            val resolvedMime = entity.mimeType
                ?: resp.header("Content-Type")?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
            val append = resp.code == 206 && existingBytes > 0L
            val contentLen = body.contentLength().coerceAtLeast(0L)
            val totalBytes = if (append) existingBytes + contentLen else contentLen

            var written = if (append) existingBytes else 0L
            var lastReport = 0L
            FileOutputStream(file, append).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(BUFFER_SIZE_BYTES)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        written += read
                        val now = System.currentTimeMillis()
                        if (now - lastReport > PROGRESS_THROTTLE_MS) {
                            lastReport = now
                            downloadDao.upsert(
                                entity.copy(
                                    localFilePath = file.absolutePath,
                                    bytesDownloaded = written,
                                    totalBytes = totalBytes,
                                    mimeType = resolvedMime,
                                    state = DownloadState.DOWNLOADING.name,
                                    errorMessage = null,
                                    updatedAtEpochMs = now,
                                ),
                            )
                        }
                    }
                }
            }
            return totalBytes
        }
    }

    private fun buildBaseRequest(url: String, headers: Map<String, String>): Request.Builder {
        val reqBuilder = Request.Builder().url(url)
        headers.forEach { (k, v) ->
            if (!k.equals("Range", ignoreCase = true) && !k.equals("Host", ignoreCase = true)) {
                reqBuilder.header(k, v)
            }
        }
        return reqBuilder
    }

    private fun enrichArtworkAndLyricsAsync(
        track: Track,
        trackCompositeKey: String,
        remoteArtworkUrl: String?,
    ) {
        scope.launch {
            val artDeferred = async(Dispatchers.IO) {
                saveArtworkLocally(trackCompositeKey, remoteArtworkUrl)
            }
            val lyricsDeferred = async(Dispatchers.IO) {
                fetchAndCacheLyrics(track)
            }
            val savedArtwork = artDeferred.await()
            val hasLyrics = lyricsDeferred.await()
            // Re-read row so deleted downloads are never resurrected.
            val current = downloadDao.getDownload(trackCompositeKey) ?: return@launch
            if (savedArtwork != null || hasLyrics) {
                downloadDao.upsert(
                    current.copy(
                        artworkUrl = savedArtwork ?: current.artworkUrl,
                        hasLyrics = current.hasLyrics || hasLyrics,
                    ),
                )
            }
        }
    }

    private fun saveArtworkLocally(trackCompositeKey: String, artworkUrl: String?): String? {
        if (artworkUrl.isNullOrBlank()) return null
        if (artworkUrl.startsWith("file://")) {
            val f = runCatching { File(Uri.parse(artworkUrl).path.orEmpty()) }.getOrNull()
            if (f != null && f.exists() && f.length() > 0L) return artworkUrl
        }
        if (!artworkUrl.startsWith("https://") && !artworkUrl.startsWith("http://")) return artworkUrl
        return runCatching {
            val artworkFile = coverFile(trackCompositeKey)
            httpClient.newCall(Request.Builder().url(artworkUrl).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                resp.body.byteStream().use { input ->
                    artworkFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
            if (artworkFile.exists() && artworkFile.length() > 0L) {
                Uri.fromFile(artworkFile).toString()
            } else {
                artworkUrl
            }
        }.getOrDefault(artworkUrl)
    }

    private suspend fun fetchAndCacheLyrics(track: Track): Boolean {
        val engine = lyricsEngine ?: return false
        return runCatching {
            val primary = settingsStore?.settings?.first()?.lyricsPrimarySource
                ?: com.auren.music.domain.model.LyricsSourceId.LRCLIB
            val doc = engine.getLyrics(track = track, primarySource = primary, forceRefresh = false)
            doc != null && (doc.isSynced || doc.lines.isNotEmpty() || doc.isInstrumental)
        }.getOrDefault(false)
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun resolvedTargetFile(entity: DownloadEntity): File {
        val ext = when {
            entity.mimeType?.contains("webm", ignoreCase = true) == true -> "webm"
            entity.mimeType?.contains("mp4", ignoreCase = true) == true ||
                entity.mimeType?.contains("m4a", ignoreCase = true) == true -> "m4a"
            entity.mimeType?.contains("mpeg", ignoreCase = true) == true -> "mp3"
            entity.mimeType?.contains("ogg", ignoreCase = true) == true -> "ogg"
            else -> "audio"
        }
        val existingPath = entity.localFilePath
        if (!existingPath.isNullOrBlank()) {
            val existingFile = File(existingPath)
            if (existingFile.exists() && existingFile.length() > 0L) return existingFile
        }
        return File(downloadsDir, "${safeFileKey(entity.trackCompositeKey)}.$ext")
    }

    private fun coverFile(trackCompositeKey: String): File =
        File(downloadsDir, "${safeFileKey(trackCompositeKey)}_cover.img")

    private fun deleteCoverFile(trackCompositeKey: String) {
        coverFile(trackCompositeKey).takeIf { it.exists() }?.delete()
    }

    private fun safeFileKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private class ExpiredStreamException(message: String) : IllegalStateException(message)
    private class RangeNotSatisfiableException(message: String) : IllegalStateException(message)

    companion object {
        private const val MAX_CONCURRENT_DOWNLOADS = 2
        private const val PARALLEL_CHUNKS = 4
        private const val CHUNK_SIZE_BYTES = 512L * 1024L
        private const val MIN_RANGE_FILE_BYTES = 768L * 1024L
        private const val BUFFER_SIZE_BYTES = 64 * 1024
        private const val PROGRESS_THROTTLE_MS = 220L
    }
}
