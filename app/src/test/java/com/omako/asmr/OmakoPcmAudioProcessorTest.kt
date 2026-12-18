package com.omako.asmr

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.EchoMode
import com.omako.asmr.player.OmakoPcmAudioProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class OmakoPcmAudioProcessorTest {

    private fun createConfiguredProcessor(sampleRate: Int = 44100, channels: Int = 2): OmakoPcmAudioProcessor {
        val processor = OmakoPcmAudioProcessor()
        val format = AudioProcessor.AudioFormat(sampleRate, channels, C.ENCODING_PCM_16BIT)
        val outFormat = processor.configure(format)
        assertEquals(format.sampleRate, outFormat.sampleRate)
        assertEquals(format.channelCount, outFormat.channelCount)
        assertEquals(format.encoding, outFormat.encoding)
        processor.flush()
        assertTrue(processor.isActive())
        return processor
    }

    private fun encodeStereo(samples: ShortArray): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        for (s in samples) buf.putShort(s)
        buf.flip()
        return buf
    }

    private fun decodeShorts(buf: ByteBuffer): ShortArray {
        val count = buf.remaining() / 2
        return ShortArray(count) { buf.short }
    }

    private fun rms(samples: ShortArray): Double {
        if (samples.isEmpty()) return 0.0
        var sumSq = 0.0
        for (s in samples) {
            val f = s.toDouble()
            sumSq += f * f
        }
        return sqrt(sumSq / samples.size)
    }

    @Test
    fun passthroughMatchesInputWhenFxDisabled() {
        val processor = createConfiguredProcessor()
        processor.updateFxState(AudioFxState())

        val inputSamples = ShortArray(200) { idx ->
            (sin(idx * 0.1) * 8000.0).toInt().toShort()
        }
        processor.queueInput(encodeStereo(inputSamples))
        val output = decodeShorts(processor.getOutput())

        assertEquals(inputSamples.size, output.size)
        for (i in inputSamples.indices) {
            assertEquals("Mismatch at index $i", inputSamples[i], output[i])
        }
    }

    @Test
    fun boostIncreasesOutputAmplitudeAndLimiterCapsPeaks() {
        val processor = createConfiguredProcessor()
        val frameCount = 512
        val inputSamples = ShortArray(frameCount * 2) { idx ->
            (sin((idx / 2) * 2.0 * PI * 440.0 / 44100.0) * 6000.0).toInt().toShort()
        }

        processor.updateFxState(AudioFxState(boostDb = 12f, limiterEnabled = false))
        processor.queueInput(encodeStereo(inputSamples))
        val boosted = decodeShorts(processor.getOutput())
        assertTrue("Expected boosted RMS (${rms(boosted)}) > dry RMS (${rms(inputSamples)})", rms(boosted) > rms(inputSamples) * 2.5)

        processor.flush()
        processor.updateFxState(AudioFxState(boostDb = 24f, limiterEnabled = true))
        processor.queueInput(encodeStereo(inputSamples))
        val limited = decodeShorts(processor.getOutput())
        val maxAbs = limited.maxOf { abs(it.toInt()) }
        assertTrue("Limiter should keep output bounded below full-scale wrap, got max=$maxAbs", maxAbs <= 32767)
        assertTrue("Limited signal should still be much louder than quiet dry input", rms(limited) > rms(inputSamples) * 2.0)
    }

    @Test
    fun spatialWidthWidensStereoSeparation() {
        val processor = createConfiguredProcessor()
        processor.updateFxState(AudioFxState(spatialWidth = 1.8f))

        val frames = 128
        val inputSamples = ShortArray(frames * 2) { idx ->
            if (idx % 2 == 0) 6000 else 2000 // L = 6000, R = 2000 -> M = 4000, S = 2000
        }
        processor.queueInput(encodeStereo(inputSamples))
        val output = decodeShorts(processor.getOutput())

        val outL = output[output.size - 2].toInt()
        val outR = output[output.size - 1].toInt()
        val inDiff = 6000 - 2000
        val outDiff = outL - outR
        assertTrue("Expected widened L-R diff ($outDiff) > input diff ($inDiff)", outDiff > inDiff)
    }

    @Test
    fun whisperCompressorRaisesQuietSignal() {
        val processor = createConfiguredProcessor()
        processor.updateFxState(AudioFxState(compAmount = 0.8f))

        val frames = 1024
        val quietInput = ShortArray(frames * 2) { idx ->
            (sin((idx / 2) * 0.08) * 1200.0).toInt().toShort()
        }
        processor.queueInput(encodeStereo(quietInput))
        val output = decodeShorts(processor.getOutput())

        assertTrue("Expected whisper compressor makeup to boost quiet signal", rms(output) > rms(quietInput) * 1.35)
    }

    @Test
    fun layeredAsmrAndEchoProduceDelayedTail() {
        val processor = createConfiguredProcessor(sampleRate = 10000, channels = 2)
        processor.updateFxState(
            AudioFxState(
                layeredEnabled = true,
                layeredDelayMs = 20,
                layeredDry = 1.0f,
                layeredGain = 0.6f,
                echoMode = EchoMode.ROOM
            )
        )

        // Send a 10ms burst followed by 100ms silence (at 10kHz, 1100 frames)
        val frames = 1100
        val samples = ShortArray(frames * 2) { idx ->
            val f = idx / 2
            if (f < 100) 8000 else 0
        }
        processor.queueInput(encodeStereo(samples))
        val output = decodeShorts(processor.getOutput())

        // After dry signal stops (frame 150..900), layered/echo delayed energy should appear
        val tailSlice = output.sliceArray(300 until 1600)
        assertTrue("Expected non-zero delayed ASMR/echo tail", rms(tailSlice) > 100.0)
    }

    @Test
    fun effectDetectionDistinguishesSpeedFromDspEffects() {
        assertFalse(OmakoPcmAudioProcessor.hasActivePcmEffects(AudioFxState()))
        assertFalse(OmakoPcmAudioProcessor.requiresFullDspChain(AudioFxState(speed = 1.15f)))
        assertTrue(OmakoPcmAudioProcessor.requiresFullDspChain(AudioFxState(pitchSemitones = 2.0f)))
        assertFalse(OmakoPcmAudioProcessor.hasActivePcmEffects(AudioFxState(pitchSemitones = 2.0f)))
        assertTrue(OmakoPcmAudioProcessor.hasActivePcmEffects(AudioFxState(eqBassDb = 3.0f)))
        assertTrue(OmakoPcmAudioProcessor.hasActivePcmEffects(AudioFxState(echoMode = EchoMode.DREAMY)))
    }
}
