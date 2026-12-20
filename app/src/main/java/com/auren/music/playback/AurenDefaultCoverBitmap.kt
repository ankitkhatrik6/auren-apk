package com.auren.music.playback

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import java.io.ByteArrayOutputStream

/**
 * Generates and caches the obsidian & silver AUREN default cover art as a 512x512 Bitmap
 * and PNG ByteArray so Media3 notifications, lockscreen controls, and Bluetooth displays
 * match the in-app vector cover art identically.
 */
object AurenDefaultCoverBitmap {
    const val SIZE_PX = 512

    @Volatile
    private var cachedBitmap: Bitmap? = null

    @Volatile
    private var cachedPngBytes: ByteArray? = null

    fun getBitmap(): Bitmap {
        cachedBitmap?.let { if (!it.isRecycled) return it }
        return synchronized(this) {
            cachedBitmap?.let { if (!it.isRecycled) return it }
            val created = renderBitmap(SIZE_PX)
            cachedBitmap = created
            created
        }
    }

    fun getPngBytes(): ByteArray {
        cachedPngBytes?.let { return it }
        return synchronized(this) {
            cachedPngBytes?.let { return it }
            val stream = ByteArrayOutputStream()
            getBitmap().compress(Bitmap.CompressFormat.PNG, 95, stream)
            val bytes = stream.toByteArray()
            cachedPngBytes = bytes
            bytes
        }
    }

    internal fun renderBitmap(sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawDefaultCover(canvas, sizePx.toFloat(), sizePx.toFloat())
        return bmp
    }

    private fun drawDefaultCover(canvas: Canvas, w: Float, h: Float) {
        val cx = w / 2f
        val cy = h / 2f
        val minDim = minOf(w, h)
        val r = minDim * 0.28f
        val sw = (minDim * 0.036f).coerceAtLeast(1.2f)

        // Obsidian diagonal backdrop gradient (#1A1A22 -> #0A0A0E -> #050507)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                w,
                h,
                intArrayOf(0xFF1A1A22.toInt(), 0xFF0A0A0E.toInt(), 0xFF050507.toInt()),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Subtle platinum ambient halo
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx,
                cy,
                minDim * 0.48f,
                intArrayOf(0x17FFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, minDim * 0.48f, haloPaint)

        // Outer subtle concentric ring
        val outerR = r * 0.94f
        val outerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            color = 0x42E5E2DC // 26% alpha
        }
        canvas.drawCircle(cx, cy, outerR, outerRingPaint)

        // Outer luminous rounded arc (-52 deg, sweep 212 deg — matching launcher & vector cover)
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            strokeCap = Paint.Cap.ROUND
            color = 0xD9F5F3F0.toInt() // 85% alpha
        }
        val arcBounds = RectF(cx - outerR, cy - outerR, cx + outerR, cy + outerR)
        canvas.drawArc(arcBounds, -52f, 212f, false, arcPaint)

        // Inner concentric ring
        val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw * 0.85f
            color = 0x7AE5E2DC // 48% alpha
        }
        canvas.drawCircle(cx, cy, r * 0.56f, innerRingPaint)

        // Center acoustic focal dot
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFFF5F3F0.toInt()
        }
        canvas.drawCircle(cx, cy, r * 0.15f, dotPaint)
    }
}

/**
 * Media3 BitmapLoader wrapper that guarantees the obsidian AUREN default cover bitmap
 * is returned whenever artwork bytes are invalid or a remote/local artwork URI fails to load.
 */
@OptIn(UnstableApi::class)
class FallbackArtworkBitmapLoader(
    private val delegate: BitmapLoader,
) : BitmapLoader {

    override fun supportsMimeType(mimeType: String): Boolean = delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val future = runCatching { delegate.decodeBitmap(data) }.getOrElse {
            return Futures.immediateFuture(AurenDefaultCoverBitmap.getBitmap())
        }
        return Futures.catchingAsync(
            future,
            Throwable::class.java,
            {
                val decoded = BitmapFactory.decodeByteArray(data, 0, data.size)
                Futures.immediateFuture(decoded ?: AurenDefaultCoverBitmap.getBitmap())
            },
            MoreExecutors.directExecutor(),
        )
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val future = runCatching { delegate.loadBitmap(uri) }.getOrElse {
            return Futures.immediateFuture(AurenDefaultCoverBitmap.getBitmap())
        }
        return Futures.catchingAsync(
            future,
            Throwable::class.java,
            { Futures.immediateFuture(AurenDefaultCoverBitmap.getBitmap()) },
            MoreExecutors.directExecutor(),
        )
    }
}
