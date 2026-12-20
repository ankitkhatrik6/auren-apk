package com.auren.music.data.provider.local

import android.content.ContentUris
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.auren.music.data.local.db.LocalAudioDao
import com.auren.music.data.local.db.LocalAudioEntity
import com.auren.music.data.local.toTrack
import com.auren.music.domain.model.AlbumDetail
import com.auren.music.domain.model.AlbumRef
import com.auren.music.domain.model.ArtistDetail
import com.auren.music.domain.model.ArtistRef
import com.auren.music.domain.model.HomeCardItem
import com.auren.music.domain.model.HomeSection
import com.auren.music.domain.model.PlaylistDetail
import com.auren.music.domain.model.PlaylistSummary
import com.auren.music.domain.model.ProviderId
import com.auren.music.domain.model.ResolvedStream
import com.auren.music.domain.model.SearchFilter
import com.auren.music.domain.model.SearchResultPage
import com.auren.music.domain.model.Track
import com.auren.music.domain.repository.MusicProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Fully supported offline local audio provider backed by MediaStore and
 * Android Storage Access Framework (SAF). Extracts embedded tags and album art.
 */
class LocalAudioProvider(
    private val context: Context,
    private val localAudioDao: LocalAudioDao,
) : MusicProvider {

    override val id: ProviderId = ProviderId.LOCAL
    override val displayName: String = "Local Audio"
    override val supportsStreaming: Boolean = true
    override val supportsSearch: Boolean = true
    override val supportsDiscovery: Boolean = false

    fun observeLocalTracks(): Flow<List<Track>> =
        localAudioDao.observeAll().map { list -> list.map { it.toTrack() } }

    suspend fun scanMediaStore(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.IS_MUSIC,
            )
            val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
            val entities = mutableListOf<LocalAudioEntity>()
            val albumArtBase = Uri.parse("content://media/external/audio/albumart")

            context.contentResolver.query(
                collection,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val addedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(collection, mediaId)
                    val albumId = cursor.getLong(albumIdCol)
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    } else null
                    val rawArtist = cursor.getString(artistCol).orEmpty()
                    entities.add(
                        LocalAudioEntity(
                            mediaKey = "ms_$mediaId",
                            title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled",
                            artist = if (rawArtist == "<unknown>") "Unknown Artist" else rawArtist.ifBlank { "Unknown Artist" },
                            album = cursor.getString(albumCol)?.takeIf { it != "<unknown>" && it.isNotBlank() },
                            durationMs = cursor.getLong(durationCol),
                            contentUri = contentUri.toString(),
                            artworkUri = artUri,
                            folderLabel = "Device Library",
                            mimeType = cursor.getString(mimeCol),
                            sizeBytes = cursor.getLong(sizeCol),
                            dateAddedSec = cursor.getLong(addedCol),
                        )
                    )
                }
            }

            if (entities.isNotEmpty()) {
                localAudioDao.upsertAll(entities)
            }
            entities.size
        }
    }

    suspend fun importAudioUri(uri: Uri): Result<Track> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
                // Temporary read grant is still usable for this session if provider forbids persistable grants.
            }

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val fallbackName = uri.lastPathSegment?.substringAfterLast("/")?.substringBeforeLast(".") ?: "Audio Track"
                val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() } ?: fallbackName
                val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
                val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }
                val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                val key = "saf_${uri.toString().hashCode().toUInt().toString(16)}"

                val embeddedArtUri = retriever.embeddedPicture?.let { bytes ->
                    saveEmbeddedArtwork(key, bytes)
                }

                val entity = LocalAudioEntity(
                    mediaKey = key,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    contentUri = uri.toString(),
                    artworkUri = embeddedArtUri,
                    folderLabel = "Imported",
                    mimeType = mime,
                    sizeBytes = 0L,
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                )
                localAudioDao.upsert(entity)
                entity.toTrack()
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    suspend fun importAudioFolder(treeUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: SecurityException) {
            }

            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            var importedCount = 0
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeCol = cursor.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val mime = cursor.getString(mimeCol).orEmpty()
                    if (mime.startsWith("audio/")) {
                        val childId = cursor.getString(idCol)
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        if (importAudioUri(childUri).isSuccess) importedCount++
                    }
                }
            }
            importedCount
        }
    }

    private fun saveEmbeddedArtwork(key: String, bytes: ByteArray): String? {
        return runCatching {
            val dir = File(context.cacheDir, "local_artwork").apply { mkdirs() }
            val outFile = File(dir, "$key.jpg")
            if (!outFile.exists()) {
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, fos)
                }
                bmp.recycle()
            }
            Uri.fromFile(outFile).toString()
        }.getOrNull()
    }

    override suspend fun search(
        query: String,
        filter: SearchFilter,
        continuation: String?,
    ): Result<SearchResultPage> = withContext(Dispatchers.IO) {
        runCatching {
            val q = query.trim().lowercase()
            val tracks = localAudioDao.getAll()
                .map { it.toTrack() }
                .filter {
                    q.isEmpty() ||
                        it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        (it.album?.lowercase()?.contains(q) == true)
                }
            val artists = tracks.groupBy { it.artist }.keys.map { name ->
                ArtistRef(id = "local_artist_${name.hashCode()}", name = name, providerId = ProviderId.LOCAL)
            }
            val albums = tracks.mapNotNull { t ->
                t.album?.let { alb ->
                    AlbumRef(
                        id = "local_album_${alb.hashCode()}",
                        title = alb,
                        artistName = t.artist,
                        providerId = ProviderId.LOCAL,
                        artworkUrl = t.artworkUrl,
                    )
                }
            }.distinctBy { it.id }

            SearchResultPage(
                tracks = if (filter == SearchFilter.ALL || filter == SearchFilter.SONGS) tracks else emptyList(),
                artists = if (filter == SearchFilter.ALL || filter == SearchFilter.ARTISTS) artists else emptyList(),
                albums = if (filter == SearchFilter.ALL || filter == SearchFilter.ALBUMS) albums else emptyList(),
            )
        }
    }

    override suspend fun getSearchSuggestions(query: String): Result<List<String>> =
        runCatching {
            val q = query.trim().lowercase()
            localAudioDao.getAll()
                .map { it.title }
                .filter { it.lowercase().contains(q) }
                .distinct()
                .take(5)
        }

    override suspend fun getHomeSections(): Result<List<HomeSection>> = runCatching {
        val all = localAudioDao.getAll().map { it.toTrack() }
        if (all.isEmpty()) emptyList()
        else listOf(
            HomeSection(
                id = "local_library",
                title = "On this device",
                subtitle = "${all.size} offline tracks",
                items = all.take(12).map { HomeCardItem.TrackItem(it) },
                isListStyle = true,
            )
        )
    }

    override suspend fun getArtist(artistId: String): Result<ArtistDetail> = runCatching {
        val tracks = localAudioDao.getAll().map { it.toTrack() }
            .filter { "local_artist_${it.artist.hashCode()}" == artistId || it.artist == artistId }
        val name = tracks.firstOrNull()?.artist ?: "Local Artist"
        ArtistDetail(
            id = artistId,
            providerId = ProviderId.LOCAL,
            name = name,
            artworkUrl = tracks.firstOrNull { it.artworkUrl != null }?.artworkUrl,
            topTracks = tracks,
        )
    }

    override suspend fun getAlbum(albumId: String): Result<AlbumDetail> = runCatching {
        val tracks = localAudioDao.getAll().map { it.toTrack() }
            .filter { "local_album_${it.album?.hashCode()}" == albumId || it.album == albumId }
        AlbumDetail(
            id = albumId,
            providerId = ProviderId.LOCAL,
            title = tracks.firstOrNull()?.album ?: "Local Album",
            artistName = tracks.firstOrNull()?.artist ?: "Unknown Artist",
            artworkUrl = tracks.firstOrNull { it.artworkUrl != null }?.artworkUrl,
            totalDurationMs = tracks.sumOf { it.durationMs },
            tracks = tracks,
        )
    }

    override suspend fun getPlaylist(playlistId: String): Result<PlaylistDetail> =
        Result.failure(UnsupportedOperationException("Local user playlists are managed by PlaylistRepository"))

    override suspend fun getRelatedTracks(track: Track): Result<List<Track>> = runCatching {
        localAudioDao.getAll().map { it.toTrack() }
            .filter { it.compositeKey != track.compositeKey && it.artist.equals(track.artist, ignoreCase = true) }
            .take(15)
    }

    override suspend fun resolveStream(track: Track, preferHighQuality: Boolean): ResolvedStream {
        val uri = track.localUri
            ?: return ResolvedStream.Unavailable("Local audio file URI is missing.")
        return ResolvedStream.Direct(uri = uri)
    }
}
