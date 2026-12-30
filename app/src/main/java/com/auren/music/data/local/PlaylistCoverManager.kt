package com.auren.music.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32

/**
 * Pure decision model for Spotify-style automatic playlist cover selection.
 */
sealed interface AutoCoverAction {
    data object KeepCustom : AutoCoverAction
    data object UseDefaultAuren : AutoCoverAction
    data class UseSingleTrackCover(val url: String) : AutoCoverAction
    data class UseFourTrackCollage(val firstFourUrls: List<String>, val signature: String) : AutoCoverAction
}

/**
 * Manages custom local playlist cover images:
 * - Copies user-picked gallery images (via zero-permission Photo Picker) to app-private files.
 * - Generates crisp 2x2 square JPEG collages from the first 4 distinct track artworks added.
 */
class PlaylistCoverManager(
    private val context: Context,
    private val imageLoader: ImageLoader,
) {
    private val coversDir: File by lazy {
        File(context.filesDir, "playlist_covers").apply { mkdirs() }
    }

    suspend fun saveGalleryCover(playlistId: Long, sourceUri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outFile = File(coversDir, "pl_${playlistId}_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    val decoded = BitmapFactory.decodeStream(input)
                        ?: error("Could not decode selected image")
                    val cropped = centerCropSquare(decoded, 640)
                    FileOutputStream(outFile).use { fos ->
                        cropped.compress(Bitmap.CompressFormat.JPEG, 90, fos)
                    }
                    if (cropped !== decoded) cropped.recycle()
                    decoded.recycle()
                } ?: error("Could not open selected image")
                // Remove obsolete auto-collages when user picks a custom photo.
                cleanupOldCollages(playlistId, keepFileName = null)
                Uri.fromFile(outFile).toString()
            }
        }

    suspend fun generateFourCoverCollage(
        playlistId: Long,
        artworkUrls: List<String>,
        signatureOverride: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val distinctUrls = artworkUrls.filter { it.isNotBlank() }.distinct().take(4)
            if (distinctUrls.isEmpty()) error("Add tracks with album covers first.")

            val signature = signatureOverride ?: computeCollageSignature(distinctUrls)
            val cachedFile = File(coversDir, "pl_collage_${playlistId}_${signature}.jpg")
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                return@runCatching Uri.fromFile(cachedFile).toString()
            }

            val bitmaps = mutableListOf<Bitmap>()
            for (url in distinctUrls) {
                val req = ImageRequest.Builder(context)
                    .data(url)
                    .allowHardware(false)
                    .size(400)
                    .build()
                val res = imageLoader.execute(req)
                val bmp = ((res as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
                if (bmp != null) bitmaps.add(bmp)
            }
            if (bitmaps.isEmpty()) error("Could not load album covers for collage.")

            val size = 640
            val half = size / 2
            val output = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            canvas.drawColor(0xFF171216.toInt())
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

            val slots = listOf(
                Rect(0, 0, half, half),
                Rect(half, 0, size, half),
                Rect(0, half, half, size),
                Rect(half, half, size, size),
            )
            // Fill quadrants in exact first-added order; repeat cyclically only if manual caller passed < 4.
            slots.forEachIndexed { idx, rect ->
                val srcBmp = bitmaps[idx % bitmaps.size]
                val sq = centerCropSquare(srcBmp, half)
                canvas.drawBitmap(sq, null, rect, paint)
                if (sq !== srcBmp) sq.recycle()
            }

            // Subtle dark divider cross for crisp editorial collage separation.
            val linePaint = Paint().apply {
                color = 0xFF100D10.toInt()
                strokeWidth = 4f
            }
            canvas.drawLine(half.toFloat(), 0f, half.toFloat(), size.toFloat(), linePaint)
            canvas.drawLine(0f, half.toFloat(), size.toFloat(), half.toFloat(), linePaint)

            FileOutputStream(cachedFile).use { fos ->
                output.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            output.recycle()
            cleanupOldCollages(playlistId, keepFileName = cachedFile.name)
            Uri.fromFile(cachedFile).toString()
        }
    }

    fun cleanupAutoCollages(playlistId: Long) {
        runCatching { cleanupOldCollages(playlistId, keepFileName = null) }
    }

    fun hasExistingCollageFile(playlistId: Long, signature: String): String? {
        val file = File(coversDir, "pl_collage_${playlistId}_${signature}.jpg")
        return if (file.exists() && file.length() > 0L) Uri.fromFile(file).toString() else null
    }

    private fun cleanupOldCollages(playlistId: Long, keepFileName: String?) {
        val prefix = "pl_collage_${playlistId}_"
        coversDir.listFiles()?.forEach { file ->
            if (file.name.startsWith(prefix) && file.name != keepFileName) {
                runCatching { file.delete() }
            }
        }
    }

    private fun centerCropSquare(src: Bitmap, targetSize: Int): Bitmap {
        val side = minOf(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val squared = if (src.width == src.height) src
        else Bitmap.createBitmap(src, x, y, side, side)
        val scaled = if (squared.width == targetSize) squared
        else Bitmap.createScaledBitmap(squared, targetSize, targetSize, true)
        if (squared !== src && squared !== scaled) squared.recycle()
        return scaled
    }

    companion object {
        private const val COLLAGE_MARKER = "/playlist_covers/pl_collage_"
        private const val CUSTOM_PREFIX = "/playlist_covers/pl_"

        fun isAutoCollageCover(artworkUrl: String?): Boolean {
            if (artworkUrl.isNullOrBlank()) return false
            return artworkUrl.contains(COLLAGE_MARKER)
        }

        fun isCustomGalleryCover(artworkUrl: String?): Boolean {
            if (artworkUrl.isNullOrBlank()) return false
            if (isAutoCollageCover(artworkUrl)) return false
            return artworkUrl.startsWith("file://") && artworkUrl.contains(CUSTOM_PREFIX)
        }

        fun computeCollageSignature(urls: List<String>): String {
            val crc = CRC32()
            urls.forEach { url ->
                crc.update(url.toByteArray(Charsets.UTF_8))
                crc.update('|'.code)
            }
            return crc.value.toString(16)
        }

        fun resolveAutoCoverAction(
            currentArtworkUrl: String?,
            orderedAddedArtworkUrls: List<String>,
        ): AutoCoverAction {
            if (isCustomGalleryCover(currentArtworkUrl)) {
                return AutoCoverAction.KeepCustom
            }
            val distinct = orderedAddedArtworkUrls.filter { it.isNotBlank() }.distinct()
            return when {
                distinct.isEmpty() -> AutoCoverAction.UseDefaultAuren
                distinct.size < 4 -> AutoCoverAction.UseSingleTrackCover(distinct.first())
                else -> {
                    val firstFour = distinct.take(4)
                    AutoCoverAction.UseFourTrackCollage(
                        firstFourUrls = firstFour,
                        signature = computeCollageSignature(firstFour),
                    )
                }
            }
        }
    }
}
