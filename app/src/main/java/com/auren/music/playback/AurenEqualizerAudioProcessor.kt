package com.auren.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Built-in 5-band biquad PCM equalizer running directly inside ExoPlayer's audio pipeline.
 * Completely avoids Android's unstable hardware AudioEffect API so track transitions,
 * auto-advance, and rapid seeking/fast-forwarding never go silent or stall.
 */
@OptIn(UnstableApi::class)
class AurenEqualizerAudioProcessor(
    private val snapshotProvider: () -> EqualizerBridge.EqSnapshot,
) : BaseAudioProcessor() {

    private var lastAppliedSnapshot: EqualizerBridge.EqSnapshot? = null
    private var wetMix: Double = 0.0
    private var preampGain: Double = 1.0
    private var targetPreampGain: Double = 1.0

    // 5 bands x per-channel Direct Form II Transposed state (z1, z2)
    private var filters: Array<Biquad> = emptyArray()
    private var z1: Array<DoubleArray> = emptyArray()
    private var z2: Array<DoubleArray> = emptyArray()
    private var configuredSampleRate: Int = 0
    private var configuredChannels: Int = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val supportedEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        if (!supportedEncoding || inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return inputAudioFormat
    }

    override fun onReset() {
        filters = emptyArray()
        z1 = emptyArray()
        z2 = emptyArray()
        configuredSampleRate = 0
        configuredChannels = 0
        lastAppliedSnapshot = null
        wetMix = 0.0
        preampGain = 1.0
        targetPreampGain = 1.0
    }

    override fun onFlush() {
        // Zero filter delay lines on every seek/fast-forward/track boundary for instant pop-free audio.
        for (b in z1.indices) {
            z1[b].fill(0.0)
            z2[b].fill(0.0)
        }
        val snapshot = snapshotProvider()
        ensureFilterState(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        if (snapshot != lastAppliedSnapshot) {
            recomputeCoefficients(snapshot, inputAudioFormat.sampleRate)
        }
        wetMix = if (snapshot.enabled) 1.0 else 0.0
        preampGain = targetPreampGain
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val channels = inputAudioFormat.channelCount
        val sampleRate = inputAudioFormat.sampleRate
        val encoding = inputAudioFormat.encoding

        ensureFilterState(sampleRate, channels)
        val snapshot = snapshotProvider()
        if (snapshot != lastAppliedSnapshot) {
            recomputeCoefficients(snapshot, sampleRate)
        }

        val targetWet = if (snapshot.enabled) 1.0 else 0.0

        // Fast zero-overhead passthrough when EQ is fully bypassed and dry.
        if (!snapshot.enabled && wetMix <= 0.0005 && kotlin.math.abs(preampGain - 1.0) <= 0.0005) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val frameSize = if (encoding == C.ENCODING_PCM_FLOAT) channels * 4 else channels * 2
        val frames = remaining / frameSize
        if (frames <= 0) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining).order(ByteOrder.nativeOrder())
        val inBuf = inputBuffer.order(ByteOrder.nativeOrder())
        // Smooth ~10ms mix ramp so toggling EQ ON/OFF never pops or clicks.
        val rampStep = 1.0 / (sampleRate * 0.010).coerceAtLeast(1.0)

        for (f in 0 until frames) {
            wetMix = moveToward(wetMix, targetWet, rampStep)
            preampGain = moveToward(preampGain, targetPreampGain, rampStep * 0.5)
            val w = wetMix
            val dryW = 1.0 - w
            val pGain = preampGain

            for (ch in 0 until channels) {
                val raw = if (encoding == C.ENCODING_PCM_FLOAT) {
                    inBuf.float.toDouble()
                } else {
                    inBuf.short.toDouble() / 32768.0
                }
                val dry = if (raw.isFinite()) raw else 0.0

                var processed = dry * pGain
                for (b in filters.indices) {
                    val ftr = filters[b]
                    val s1 = z1[b][ch]
                    val s2 = z2[b][ch]
                    val y = ftr.b0 * processed + s1
                    val nextS1 = ftr.b1 * processed - ftr.a1 * y + s2
                    val nextS2 = ftr.b2 * processed - ftr.a2 * y
                    z1[b][ch] = if (nextS1.isFinite()) nextS1 else 0.0
                    z2[b][ch] = if (nextS2.isFinite()) nextS2 else 0.0
                    processed = if (y.isFinite()) y else 0.0
                }

                val mixed = dry * dryW + processed * w
                val limited = softLimit(mixed)

                if (encoding == C.ENCODING_PCM_FLOAT) {
                    out.putFloat(limited.toFloat())
                } else {
                    val pcm = (limited * 32767.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    out.putShort(pcm.toShort())
                }
            }
        }

        // Forward any trailing partial-frame bytes untouched if present.
        if (inBuf.hasRemaining()) {
            out.put(inBuf)
        }
        out.flip()
    }

    private fun ensureFilterState(sampleRate: Int, channels: Int) {
        if (filters.size == BAND_FREQUENCIES_HZ.size &&
            configuredSampleRate == sampleRate &&
            configuredChannels == channels
        ) {
            return
        }
        configuredSampleRate = sampleRate
        configuredChannels = channels
        filters = Array(BAND_FREQUENCIES_HZ.size) { Biquad.identity() }
        z1 = Array(BAND_FREQUENCIES_HZ.size) { DoubleArray(channels) }
        z2 = Array(BAND_FREQUENCIES_HZ.size) { DoubleArray(channels) }
        lastAppliedSnapshot = null
    }

    private fun recomputeCoefficients(snapshot: EqualizerBridge.EqSnapshot, sampleRate: Int) {
        lastAppliedSnapshot = snapshot
        val safeBands = EqualizerBridge.clampBands(snapshot.bands)
        if (!snapshot.enabled || sampleRate <= 0) {
            targetPreampGain = 1.0
            // Keep existing filter coefficients while wetMix ramps smoothly down to 0.
            if (filters.all { it.isIdentity }) {
                return
            }
            return
        }

        var maxBoostDb = 0.0
        val newFilters = Array(BAND_FREQUENCIES_HZ.size) { idx ->
            val gainDb = (safeBands[idx].toDouble() * MAX_DSP_GAIN_DB)
            maxBoostDb = max(maxBoostDb, gainDb)
            val freq = BAND_FREQUENCIES_HZ[idx].coerceAtMost(sampleRate * 0.44)
            when (idx) {
                0 -> Biquad.lowShelf(sampleRate.toDouble(), freq, SHELF_Q, gainDb)
                BAND_FREQUENCIES_HZ.lastIndex -> Biquad.highShelf(sampleRate.toDouble(), freq, SHELF_Q, gainDb)
                else -> Biquad.peaking(sampleRate.toDouble(), freq, PEAKING_Q, gainDb)
            }
        }
        filters = newFilters
        // Gentle headroom attenuation prevents bass-boost clipping while keeping perceived loudness strong.
        targetPreampGain = if (maxBoostDb > 0.5) {
            10.0.pow((-maxBoostDb * 0.45) / 20.0)
        } else {
            1.0
        }
    }

    private fun moveToward(current: Double, target: Double, step: Double): Double = when {
        current < target -> (current + step).coerceAtMost(target)
        current > target -> (current - step).coerceAtLeast(target)
        else -> target
    }

    private fun softLimit(x: Double): Double {
        if (!x.isFinite()) return 0.0
        val ax = kotlin.math.abs(x)
        if (ax <= LIMITER_KNEE) return x
        val sign = if (x >= 0.0) 1.0 else -1.0
        val excess = (ax - LIMITER_KNEE) / (1.0 - LIMITER_KNEE)
        return sign * (LIMITER_KNEE + (1.0 - LIMITER_KNEE) * tanh(excess))
    }

    private data class Biquad(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double,
        val isIdentity: Boolean = false,
    ) {
        companion object {
            fun identity() = Biquad(1.0, 0.0, 0.0, 0.0, 0.0, isIdentity = true)

            fun peaking(sampleRate: Double, freq: Double, q: Double, gainDb: Double): Biquad {
                if (kotlin.math.abs(gainDb) < 0.05) return identity()
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sampleRate
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alpha = sinW0 / (2.0 * q)

                val b0 = 1.0 + alpha * a
                val b1 = -2.0 * cosW0
                val b2 = 1.0 - alpha * a
                val a0 = 1.0 + alpha / a
                val a1 = -2.0 * cosW0
                val a2 = 1.0 - alpha / a
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun lowShelf(sampleRate: Double, freq: Double, q: Double, gainDb: Double): Biquad {
                if (kotlin.math.abs(gainDb) < 0.05) return identity()
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sampleRate
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alpha = sinW0 / (2.0 * q)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

                val b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                val b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                val a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }

            fun highShelf(sampleRate: Double, freq: Double, q: Double, gainDb: Double): Biquad {
                if (kotlin.math.abs(gainDb) < 0.05) return identity()
                val a = 10.0.pow(gainDb / 40.0)
                val w0 = 2.0 * PI * freq / sampleRate
                val cosW0 = cos(w0)
                val sinW0 = sin(w0)
                val alpha = sinW0 / (2.0 * q)
                val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

                val b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                val b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                val a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                return Biquad(b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0)
            }
        }
    }

    companion object {
        private val BAND_FREQUENCIES_HZ = doubleArrayOf(60.0, 230.0, 910.0, 3600.0, 14000.0)
        private const val MAX_DSP_GAIN_DB = 12.0
        private const val PEAKING_Q = 1.0
        private const val SHELF_Q = 0.7071
        private const val LIMITER_KNEE = 0.92
    }
}
