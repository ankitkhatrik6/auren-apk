package com.auren.music.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

@OptIn(UnstableApi::class)
class AurenEqualizerAudioProcessorTest {

    @Test
    fun disabledPassthrough_preservesPcm16SamplesExactly() {
        val processor = AurenEqualizerAudioProcessor {
            EqualizerBridge.EqSnapshot(enabled = false, bands = listOf(0.5f, 0.2f, 0f, -0.2f, 0.4f))
        }
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        val configured = processor.configure(format)
        assertEquals(format, configured)
        processor.flush()

        val inputSamples = ShortArray(512) { idx ->
            (sin(2.0 * PI * 440.0 * (idx / 2) / 44_100.0) * 16_000.0).toInt().toShort()
        }
        val inputBuffer = pcm16Buffer(inputSamples)
        processor.queueInput(inputBuffer)
        val outputSamples = readPcm16(processor.output)

        assertEquals(inputSamples.size, outputSamples.size)
        assertTrue(inputSamples.contentEquals(outputSamples))
    }

    @Test
    fun enabledBassBoost_outputsFiniteNonSilentModifiedAudio() {
        val processor = AurenEqualizerAudioProcessor {
            EqualizerBridge.EqSnapshot(enabled = true, bands = listOf(1.0f, 0.7f, 0.0f, 0.2f, 0.4f))
        }
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val frames = 2048
        val inputSamples = ShortArray(frames * 2) { idx ->
            val frame = idx / 2
            (sin(2.0 * PI * 60.0 * frame / 48_000.0) * 12_000.0).toInt().toShort()
        }
        processor.queueInput(pcm16Buffer(inputSamples))
        val outputSamples = readPcm16(processor.output)

        assertEquals(inputSamples.size, outputSamples.size)
        val outRms = rmsPcm16(outputSamples)
        assertTrue("Expected audible non-silent output, got RMS=$outRms", outRms > 1_000.0)
        val changed = inputSamples.indices.any { inputSamples[it] != outputSamples[it] }
        assertTrue("Expected EQ processing to alter signal", changed)
    }

    @Test
    fun repeatedFlushOnSeekOrTrackChange_neverGoesSilent() {
        var snapshot = EqualizerBridge.EqSnapshot(enabled = true, bands = listOf(0.8f, 0.3f, -0.2f, 0.4f, 0.6f))
        val processor = AurenEqualizerAudioProcessor { snapshot }
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val inputSamples = ShortArray(1024) { idx ->
            val frame = idx / 2
            (sin(2.0 * PI * 320.0 * frame / 44_100.0) * 14_000.0).toInt().toShort()
        }

        // Simulate rapid fast-forwarding / skipping across multiple track boundaries.
        repeat(6) { step ->
            if (step == 3) {
                snapshot = EqualizerBridge.EqSnapshot(enabled = true, bands = listOf(-0.4f, 0.1f, 0.5f, 0.8f, 0.9f))
            }
            processor.flush()
            processor.queueInput(pcm16Buffer(inputSamples))
            val out = readPcm16(processor.output)
            assertEquals(inputSamples.size, out.size)
            val rms = rmsPcm16(out)
            assertTrue("Segment $step went silent unexpectedly (RMS=$rms)", rms > 1_000.0)
        }
    }

    @Test
    fun floatEncodingHeavyBoost_softLimitsWithoutOverflowOrNaN() {
        val processor = AurenEqualizerAudioProcessor {
            EqualizerBridge.EqSnapshot(enabled = true, bands = listOf(1.0f, 1.0f, 1.0f, 1.0f, 1.0f))
        }
        val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_FLOAT)
        processor.configure(format)
        processor.flush()

        val frames = 1024
        val inputFloats = FloatArray(frames * 2) { idx ->
            val frame = idx / 2
            (sin(2.0 * PI * 220.0 * frame / 44_100.0) * 1.25).toFloat()
        }
        val inBuf = ByteBuffer.allocateDirect(inputFloats.size * 4).order(ByteOrder.nativeOrder())
        inputFloats.forEach { inBuf.putFloat(it) }
        inBuf.flip()

        processor.queueInput(inBuf)
        val outBuf = processor.output.order(ByteOrder.nativeOrder())
        val outCount = outBuf.remaining() / 4
        assertEquals(inputFloats.size, outCount)

        var sumSq = 0.0
        repeat(outCount) {
            val v = outBuf.float
            assertTrue("Output sample must be finite, got $v", v.isFinite())
            assertTrue("Output sample must stay within [-1, 1], got $v", abs(v) <= 1.0001f)
            sumSq += v.toDouble() * v.toDouble()
        }
        val rms = sqrt(sumSq / outCount)
        assertTrue("Expected audible soft-limited output, got RMS=$rms", rms > 0.2)
    }

    private fun pcm16Buffer(samples: ShortArray): ByteBuffer =
        ByteBuffer.allocateDirect(samples.size * 2)
            .order(ByteOrder.nativeOrder())
            .apply {
                samples.forEach { putShort(it) }
                flip()
            }

    private fun readPcm16(buffer: ByteBuffer): ShortArray {
        val ordered = buffer.order(ByteOrder.nativeOrder())
        val count = ordered.remaining() / 2
        return ShortArray(count) { ordered.short }
    }

    private fun rmsPcm16(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        var sumSq = 0.0
        for (s in samples) {
            val d = s.toDouble()
            sumSq += d * d
        }
        return sqrt(sumSq / samples.size)
    }
}
