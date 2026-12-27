package com.auren.music.data.repository

import android.content.Context
import android.net.Uri
import com.auren.music.domain.model.ProviderId
import com.auren.music.data.local.db.DownloadDao
import com.auren.music.data.local.db.DownloadEntity
import com.auren.music.data.local.toDomain
import com.auren.music.domain.model.DownloadItem
import com.auren.music.domain.model.DownloadState
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.DownloadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Authorized offline download manager.
 * Accepts ONLY explicitly authorized direct audio URLs (never protected streaming bypasses).
 * Supports queue, progress, pause, resume (HTTP Range), cancel, retry, and file verification.
 */
class AuthorizedDownloadRepository(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val httpClient: OkHttpClient,
) : DownloadRepository {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val downloadsDir: File by lazy {
        File(context.filesDir, "authorized_downloads").apply { mkdirs() }
    }

    override fun observeDownloads(): Flow<List<DownloadItem>> =
        downloadDao.observeDownloads().map { list -> list.map { it.toDomain() } }

    override suspend fun enqueueAuthorizedDownload(track: Track, authorizedUrl: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            if (!authorizedUrl.startsWith("https://") && !authorizedUrl.startsWith("http://")) {
                return@withContext Result.failure(
                    IllegalArgumentException("Only direct authorized HTTP(S) audio URLs can be downloaded.")
                )
            }
            val safeName = track.compositeKey.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".audio"
            val targetFile = File(downloadsDir, safeName)
            val entity = DownloadEntity(
                trackCompositeKey = track.compositeKey,
                title = track.title,
                artist = track.artist,
                artworkUrl = track.artworkUrl,
                sourceUrl = authorizedUrl,
                localFilePath = targetFile.absolutePath,
                bytesDownloaded = 0L,
                totalBytes = 0L,
                state = DownloadState.QUEUED.name,
                errorMessage = null,
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            downloadDao.upsert(entity)
            startDownloadJob(entity)
            Result.success(Unit)
        }

    override suspend fun saveLocalTrack(track: Track): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(track.providerId == ProviderId.LOCAL) { "Only local audio can be saved from this screen." }
            val source = track.localUri?.let(Uri::parse) ?: error("Audio file is no longer available.")
            val extension = source.lastPathSegment?.substringAfterLast('.', "audio")
                ?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "audio"
            val safeName = track.compositeKey.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".$extension"
            val target = File(downloadsDir, safeName)
            val input = if (source.scheme == "file") File(source.path!!).inputStream()
                else context.contentResolver.openInputStream(source) ?: error("Could not read audio file.")
            input.use { inStream -> target.outputStream().use { out -> inStream.copyTo(out) } }
            require(target.length() > 0L) { "Audio file is empty." }
            val savedArtwork = track.artworkUrl?.let { artworkUrl ->
                runCatching {
                    val parsed = Uri.parse(artworkUrl)
                    if (parsed.scheme != "https" && parsed.scheme != "http") return@runCatching artworkUrl
                    val artworkFile = File(downloadsDir, "${track.compositeKey.hashCode()}_cover.img")
                    httpClient.newCall(Request.Builder().url(artworkUrl).build()).execute().use { response ->
                        val body = response.body ?: return@use null
                        if (!response.isSuccessful) return@use null
                        body.byteStream().use { source -> artworkFile.outputStream().use { sink -> source.copyTo(sink) } }
                    }
                    if (artworkFile.exists() && artworkFile.length() > 0L) Uri.fromFile(artworkFile).toString() else artworkUrl
                }.getOrDefault(artworkUrl)
            }
            val entity = DownloadEntity(
                trackCompositeKey = track.compositeKey, title = track.title, artist = track.artist,
                artworkUrl = savedArtwork, sourceUrl = source.toString(), localFilePath = target.absolutePath,
                bytesDownloaded = target.length(), totalBytes = target.length(), state = DownloadState.COMPLETED.name,
                errorMessage = null, updatedAtEpochMs = System.currentTimeMillis(),
            )
            downloadDao.upsert(entity)
        }
    }

    override suspend fun pause(trackCompositeKey: String) {
        activeJobs.remove(trackCompositeKey)?.cancel()
        downloadDao.getDownload(trackCompositeKey)?.let { entity ->
            if (entity.state == DownloadState.DOWNLOADING.name || entity.state == DownloadState.QUEUED.name) {
                downloadDao.upsert(
                    entity.copy(
                        state = DownloadState.PAUSED.name,
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    override suspend fun resume(trackCompositeKey: String) {
        val entity = downloadDao.getDownload(trackCompositeKey) ?: return
        startDownloadJob(entity)
    }

    override suspend fun cancel(trackCompositeKey: String) {
        activeJobs.remove(trackCompositeKey)?.cancel()
        downloadDao.getDownload(trackCompositeKey)?.let { entity ->
            entity.localFilePath?.let { path -> File(path).delete() }
            downloadDao.upsert(
                entity.copy(
                    bytesDownloaded = 0L,
                    state = DownloadState.CANCELLED.name,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            )
        }
    }

    override suspend fun retry(trackCompositeKey: String) {
        val entity = downloadDao.getDownload(trackCompositeKey) ?: return
        startDownloadJob(entity.copy(errorMessage = null))
    }

    override suspend fun deleteDownloadedFile(trackCompositeKey: String) {
        activeJobs.remove(trackCompositeKey)?.cancel()
        downloadDao.getDownload(trackCompositeKey)?.let { entity ->
            entity.localFilePath?.let { path -> File(path).delete() }
        }
        downloadDao.delete(trackCompositeKey)
    }

    override suspend fun getTotalDownloadedBytes(): Long = downloadDao.totalCompletedBytes()

    private fun startDownloadJob(initial: DownloadEntity) {
        activeJobs.remove(initial.trackCompositeKey)?.cancel()
        val job = scope.launch {
            val file = initial.localFilePath?.let { File(it) }
                ?: File(downloadsDir, initial.trackCompositeKey.hashCode().toString() + ".audio")
            val existingBytes = if (file.exists()) file.length() else 0L
            downloadDao.upsert(
                initial.copy(
                    state = DownloadState.DOWNLOADING.name,
                    bytesDownloaded = existingBytes,
                    errorMessage = null,
                    updatedAtEpochMs = System.currentTimeMillis(),
                )
            )
            try {
                val reqBuilder = Request.Builder().url(initial.sourceUrl)
                if (existingBytes > 0L) {
                    reqBuilder.header("Range", "bytes=$existingBytes-")
                }
                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("Server returned HTTP ${resp.code}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Empty download response")
                    val append = resp.code == 206 && existingBytes > 0L
                    val totalBytes = if (append) existingBytes + body.contentLength().coerceAtLeast(0L)
                    else body.contentLength().coerceAtLeast(0L)

                    var written = if (append) existingBytes else 0L
                    var lastReport = 0L
                    FileOutputStream(file, append).use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                written += read
                                val now = System.currentTimeMillis()
                                if (now - lastReport > 250L) {
                                    lastReport = now
                                    downloadDao.upsert(
                                        initial.copy(
                                            localFilePath = file.absolutePath,
                                            bytesDownloaded = written,
                                            totalBytes = totalBytes,
                                            state = DownloadState.DOWNLOADING.name,
                                            updatedAtEpochMs = now,
                                        )
                                    )
                                }
                            }
                        }
                    }
                    if (!file.exists() || file.length() <= 0L) {
                        throw IllegalStateException("Downloaded file verification failed")
                    }
                    downloadDao.upsert(
                        initial.copy(
                            localFilePath = file.absolutePath,
                            bytesDownloaded = file.length(),
                            totalBytes = if (totalBytes > 0) totalBytes else file.length(),
                            state = DownloadState.COMPLETED.name,
                            errorMessage = null,
                            updatedAtEpochMs = System.currentTimeMillis(),
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                downloadDao.upsert(
                    initial.copy(
                        localFilePath = file.absolutePath,
                        bytesDownloaded = if (file.exists()) file.length() else 0L,
                        state = DownloadState.FAILED.name,
                        errorMessage = e.message ?: "Download failed",
                        updatedAtEpochMs = System.currentTimeMillis(),
                    )
                )
            } finally {
                activeJobs.remove(initial.trackCompositeKey)
            }
        }
        activeJobs[initial.trackCompositeKey] = job
    }
}
