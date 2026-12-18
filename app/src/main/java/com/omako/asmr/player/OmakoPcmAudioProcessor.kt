package com.omako.asmr.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.EchoMode
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure-Kotlin real-time 16-bit PCM DSP processor for Media3 ExoPlayer.
 *
 * Delivers sample-accurate Layered ASMR, 3-band Biquad EQ, Whisper Compressor,
 * linear Volume Boost (0..25 dB), Night Safety Limiter, 3D Mid-Side Spatial Width,
 * and multi-tap Echo/Reverb directly inside ExoPlayer's AudioSink pipeline.
 */
@OptIn(UnstableApi::class)
class OmakoPcmAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var fxState: AudioFxState = AudioFxState()

    // Cached EQ coefficients so sliders update smoothly without allocating during queueInput
    private var cachedSampleRate = 44100
    private var cachedBassDb = Float.NaN
    private var cachedMidDb = Float.NaN
    private var cachedTrebleDb = Float.NaN

    private val bassL = BiquadFilter()
    private val bassR = BiquadFilter()
    private val midL = BiquadFilter()
    private val midR = BiquadFilter()
    private val trebleL = BiquadFilter()
    private val trebleR = BiquadFilter()

    // Delay ring buffers (interleaved per-channel float samples)
    private var layeredBufferL = FloatArray(0)
    private var layeredBufferR = FloatArray(0)
    private var layeredWritePos = 0

    private var echoBufferL = FloatArray(0)
    private var echoBufferR = FloatArray(0)
    private var echoWritePos = 0

    // Compressor and limiter envelopes
    private var compEnvelope = 0f
    private var limiterGain = 1f
    private var wasLayeredActive = false
    private var wasEchoActive = false

    fun updateFxState(state: AudioFxState) {
        fxState = state
    }

    fun getFxState(): AudioFxState = fxState

    override fun onConfigure(format: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (format.encoding != C.ENCODING_PCM_16BIT || format.channelCount !in 1..2 || format.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        allocateBuffers(format.sampleRate)
        return format
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val state = fxState
        if (!hasActivePcmEffects(state)) {
            if (wasLayeredActive || wasEchoActive) {
                clearDspState()
                wasLayeredActive = false
                wasEchoActive = false
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceIn(1, 2)
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        ensureBuffersForSampleRate(sampleRate)
        updateEqCoefficientsIfNeeded(sampleRate, state)

        val frameCount = remaining / (2 * channels)
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val out = replaceOutputBuffer(frameCount * 2 * channels)
        val useEqBass = abs(state.eqBassDb) >= 0.05f
        val useEqMid = abs(state.eqMidDb) >= 0.05f
        val useEqTreble = abs(state.eqTrebleDb) >= 0.05f

        val useLayered = state.layeredEnabled && layeredBufferL.isNotEmpty()
        if (useLayered && !wasLayeredActive) {
            layeredBufferL.fill(0f)
            layeredBufferR.fill(0f)
            layeredWritePos = 0
        }
        wasLayeredActive = useLayered
        val layeredDelayFrames = if (useLayered) {
            ((state.layeredDelayMs.coerceIn(5, MAX_LAYERED_MS) * sampleRate) / 1000)
                .coerceIn(1, layeredBufferL.size - 1)
        } else 0
        val layeredDry = state.layeredDry.coerceIn(0.50f, 1.00f)
        val layeredGain = state.layeredGain.coerceIn(0.10f, 1.00f)

        val compAmt = state.compAmount.coerceIn(0f, 1f)
        val useComp = compAmt > 0.01f
        val compThreshold = 0.55f - 0.39f * compAmt // ~ -5.2 dB to -16 dB linear amplitude
        val compRatio = 1.5f + compAmt * 4.5f
        val compSlope = (1.0f / compRatio) - 1.0f
        val compMakeup = 1.0f + compAmt * 0.65f
        val compAttack = 1f - exp(-1f / (0.015f * sampleRate))
        val compRelease = 1f - exp(-1f / (0.120f * sampleRate))

        val boostGain = if (state.boostDb > 0.05f) {
            10f.pow(state.boostDb.coerceIn(0f, 25f) / 20f)
        } else 1f

        val useLimiter = state.limiterEnabled
        val limiterRelease = 1f - exp(-1f / (0.060f * sampleRate))

        val useSpatial = channels == 2 && abs(state.spatialWidth - 1.0f) >= 0.01f
        val spatialWidth = state.spatialWidth.coerceIn(0.50f, 2.00f)

        val echoParams = resolveEchoParams(state, sampleRate, echoBufferL.size)
        val echoActive = echoParams != null
        if (echoActive && !wasEchoActive) {
            echoBufferL.fill(0f)
            echoBufferR.fill(0f)
            echoWritePos = 0
        }
        wasEchoActive = echoActive

        for (i in 0 until frameCount) {
            var left = inputBuffer.short.toFloat() / 32768f
            var right = if (channels == 2) inputBuffer.short.toFloat() / 32768f else left

            // 1. Layered ASMR (feed-forward copy delay mix)
            if (useLayered) {
                val len = layeredBufferL.size
                val readIdx = (layeredWritePos - layeredDelayFrames + len) % len
                val delL = layeredBufferL[readIdx]
                val delR = layeredBufferR[readIdx]
                layeredBufferL[layeredWritePos] = left
                layeredBufferR[layeredWritePos] = right
                layeredWritePos = (layeredWritePos + 1) % len
                left = left * layeredDry + delL * layeredGain
                if (channels == 2) {
                    right = right * layeredDry + delR * layeredGain
                }
            }

            // 2. 3-Band EQ (RBJ Biquads)
            if (useEqBass) {
                left = bassL.process(left)
                if (channels == 2) right = bassR.process(right)
            }
            if (useEqMid) {
                left = midL.process(left)
                if (channels == 2) right = midR.process(right)
            }
            if (useEqTreble) {
                left = trebleL.process(left)
                if (channels == 2) right = trebleR.process(right)
            }

            // 3. Whisper Compressor (linked stereo envelope)
            if (useComp) {
                val peak = if (channels == 2) max(abs(left), abs(right)) else abs(left)
                val coeff = if (peak > compEnvelope) compAttack else compRelease
                compEnvelope += coeff * (peak - compEnvelope)
                val compGain = if (compEnvelope > compThreshold && compEnvelope > 1e-6f) {
                    val over = compEnvelope / compThreshold
                    over.pow(compSlope) * compMakeup
                } else {
                    compMakeup
                }
                left *= compGain
                if (channels == 2) right *= compGain
            }

            // 4. Volume Boost (0..+25 dB)
            if (boostGain != 1f) {
                left *= boostGain
                if (channels == 2) right *= boostGain
            }

            // 5. Night Safety Limiter (0.85 soft knee + peak envelope)
            if (useLimiter) {
                val peak = if (channels == 2) max(abs(left), abs(right)) else abs(left)
                val targetGain = if (peak > LIMITER_THRESHOLD) LIMITER_THRESHOLD / peak else 1f
                limiterGain = if (targetGain < limiterGain) {
                    targetGain // instant attack to protect ears
                } else {
                    limiterGain + limiterRelease * (targetGain - limiterGain)
                }
                left = softKneeClip(left * limiterGain)
                if (channels == 2) right = softKneeClip(right * limiterGain)
            }

            // 6. 3D Stereo Width (Mid-Side widening / narrowing)
            if (useSpatial) {
                val mid = 0.5f * (left + right)
                val side = 0.5f * (left - right) * spatialWidth
                left = mid + side
                right = mid - side
            }

            // 7. Multi-tap Echo / Reverb
            if (echoParams != null) {
                val len = echoBufferL.size
                val r1 = (echoWritePos - echoParams.delay1Frames + len) % len
                var wetL = echoBufferL[r1] * echoParams.decay1
                var wetR = echoBufferR[r1] * echoParams.decay1
                if (echoParams.delay2Frames > 0) {
                    val r2 = (echoWritePos - echoParams.delay2Frames + len) % len
                    wetL += echoBufferL[r2] * echoParams.decay2
                    wetR += echoBufferR[r2] * echoParams.decay2
                }
                echoBufferL[echoWritePos] = left
                echoBufferR[echoWritePos] = right
                echoWritePos = (echoWritePos + 1) % len
                left = (left * echoParams.inGain + wetL) * echoParams.outGain
                if (channels == 2) {
                    right = (right * echoParams.inGain + wetR) * echoParams.outGain
                }
            }

            out.putShort(floatToPcm16(left))
            if (channels == 2) {
                out.putShort(floatToPcm16(right))
            }
        }

        // Discard any trailing odd byte if input wasn't frame-aligned
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        out.flip()
    }

    override fun onFlush() {
        clearDspState()
    }

    override fun onReset() {
        clearDspState()
        layeredBufferL = FloatArray(0)
        layeredBufferR = FloatArray(0)
        echoBufferL = FloatArray(0)
        echoBufferR = FloatArray(0)
        cachedBassDb = Float.NaN
        cachedMidDb = Float.NaN
        cachedTrebleDb = Float.NaN
    }

    private fun clearDspState() {
        layeredBufferL.fill(0f)
        layeredBufferR.fill(0f)
        echoBufferL.fill(0f)
        echoBufferR.fill(0f)
        layeredWritePos = 0
        echoWritePos = 0
        compEnvelope = 0f
        limiterGain = 1f
        bassL.reset()
        bassR.reset()
        midL.reset()
        midR.reset()
        trebleL.reset()
        trebleR.reset()
    }

    private fun allocateBuffers(sampleRate: Int) {
        val sr = sampleRate.coerceAtLeast(8000)
        val layeredLen = ((MAX_LAYERED_MS + 20) * sr) / 1000
        val echoLen = ((MAX_ECHO_MS + 20) * sr) / 1000
        if (layeredBufferL.size != layeredLen) {
            layeredBufferL = FloatArray(layeredLen)
            layeredBufferR = FloatArray(layeredLen)
            layeredWritePos = 0
        }
        if (echoBufferL.size != echoLen) {
            echoBufferL = FloatArray(echoLen)
            echoBufferR = FloatArray(echoLen)
            echoWritePos = 0
        }
        cachedSampleRate = sr
        cachedBassDb = Float.NaN
        cachedMidDb = Float.NaN
        cachedTrebleDb = Float.NaN
    }

    private fun ensureBuffersForSampleRate(sampleRate: Int) {
        if (layeredBufferL.isEmpty() || echoBufferL.isEmpty() || cachedSampleRate != sampleRate) {
            allocateBuffers(sampleRate)
        }
    }

    private fun updateEqCoefficientsIfNeeded(sampleRate: Int, state: AudioFxState) {
        if (cachedSampleRate != sampleRate || cachedBassDb != state.eqBassDb) {
            bassL.configureLowShelf(sampleRate, freq = 140.0, q = 0.707, gainDb = state.eqBassDb.toDouble())
            bassR.copyCoefficientsFrom(bassL)
            cachedBassDb = state.eqBassDb
        }
        if (cachedSampleRate != sampleRate || cachedMidDb != state.eqMidDb) {
            midL.configurePeaking(sampleRate, freq = 2400.0, q = 0.85, gainDb = state.eqMidDb.toDouble())
            midR.copyCoefficientsFrom(midL)
            cachedMidDb = state.eqMidDb
        }
        if (cachedSampleRate != sampleRate || cachedTrebleDb != state.eqTrebleDb) {
            trebleL.configureHighShelf(sampleRate, freq = 7500.0, q = 0.707, gainDb = state.eqTrebleDb.toDouble())
            trebleR.copyCoefficientsFrom(trebleL)
            cachedTrebleDb = state.eqTrebleDb
        }
        cachedSampleRate = sampleRate
    }

    private data class ResolvedEcho(
        val inGain: Float,
        val outGain: Float,
        val delay1Frames: Int,
        val decay1: Float,
        val delay2Frames: Int,
        val decay2: Float
    )

    private fun resolveEchoParams(state: AudioFxState, sampleRate: Int, bufferLen: Int): ResolvedEcho? {
        if (bufferLen <= 1) return null
        val maxFrame = bufferLen - 1
        return when (state.echoMode) {
            EchoMode.OFF -> null
            EchoMode.ROOM -> ResolvedEcho(
                inGain = 0.85f,
                outGain = 0.88f,
                delay1Frames = ((60 * sampleRate) / 1000).coerceIn(1, maxFrame),
                decay1 = 0.30f,
                delay2Frames = ((30 * sampleRate) / 1000).coerceIn(1, maxFrame),
                decay2 = 0.15f
            )
            EchoMode.HALL -> ResolvedEcho(
                inGain = 0.80f,
                outGain = 0.85f,
                delay1Frames = ((140 * sampleRate) / 1000).coerceIn(1, maxFrame),
                decay1 = 0.45f,
                delay2Frames = ((280 * sampleRate) / 1000).coerceIn(1, maxFrame),
                decay2 = 0.25f
            )
            EchoMode.DREAMY -> ResolvedEcho(
                inGain = 0.78f,
                outGain = 0.82f,
                delay1Frames = ((90 * sampleRate) / 1000).coerceIn(1, maxFrame),
                decay1 = 0.55f,
                delay2Frames = ((180 * sampleRate) / 1000).coerceIn(1, maxFrame),
                decay2 = 0.30f
            )
            EchoMode.CUSTOM -> {
                val d1Ms = state.echoDelayMs.coerceIn(20, 400)
                val dec1 = state.echoDecay.coerceIn(0.05f, 0.80f)
                val tap2Ratio = state.echoTap2Ratio.coerceIn(0f, 1f)
                val d2Ms = if (tap2Ratio >= 0.05f) (d1Ms * 1.8).roundToInt().coerceIn(20, MAX_ECHO_MS) else 0
                ResolvedEcho(
                    inGain = state.echoInGain.coerceIn(0.50f, 1.00f),
                    outGain = state.echoOutGain.coerceIn(0.50f, 1.00f),
                    delay1Frames = ((d1Ms * sampleRate) / 1000).coerceIn(1, maxFrame),
                    decay1 = dec1,
                    delay2Frames = if (d2Ms > 0) ((d2Ms * sampleRate) / 1000).coerceIn(1, maxFrame) else 0,
                    decay2 = dec1 * tap2Ratio
                )
            }
        }
    }

    private fun softKneeClip(x: Float): Float {
        val ax = abs(x)
        if (ax <= LIMITER_THRESHOLD) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = ax - LIMITER_THRESHOLD
        val shaped = LIMITER_THRESHOLD + 0.14f * tanh(excess / 0.14f)
        return sign * min(0.999f, shaped)
    }

    private fun floatToPcm16(sample: Float): Short {
        val clamped = sample.coerceIn(-1.0f, 1.0f)
        return (clamped * 32767.0f).roundToInt().coerceIn(-32768, 32767).toShort()
    }

    /**
     * RBJ Audio EQ Cookbook biquad filter using Direct Form I floats.
     */
    private class BiquadFilter {
        private var b0 = 1f
        private var b1 = 0f
        private var b2 = 0f
        private var a1 = 0f
        private var a2 = 0f

        private var x1 = 0f
        private var x2 = 0f
        private var y1 = 0f
        private var y2 = 0f

        fun reset() {
            x1 = 0f
            x2 = 0f
            y1 = 0f
            y2 = 0f
        }

        fun copyCoefficientsFrom(other: BiquadFilter) {
            b0 = other.b0
            b1 = other.b1
            b2 = other.b2
            a1 = other.a1
            a2 = other.a2
        }

        fun process(x: Float): Float {
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1
            x1 = x
            y2 = y1
            y1 = if (y.isFinite()) y else 0f
            return y1
        }

        fun configurePeaking(sampleRate: Int, freq: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.05) {
                setIdentity()
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * (freq.coerceAtMost(sampleRate * 0.45) / sampleRate)
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val a0 = 1.0 + alpha / a
            b0 = ((1.0 + alpha * a) / a0).toFloat()
            b1 = ((-2.0 * cosW0) / a0).toFloat()
            b2 = ((1.0 - alpha * a) / a0).toFloat()
            a1 = ((-2.0 * cosW0) / a0).toFloat()
            a2 = ((1.0 - alpha / a) / a0).toFloat()
        }

        fun configureLowShelf(sampleRate: Int, freq: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.05) {
                setIdentity()
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * (freq.coerceAtMost(sampleRate * 0.45) / sampleRate)
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha

            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = ((a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0).toFloat()
            b1 = ((2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0).toFloat()
            b2 = ((a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0).toFloat()
            a1 = ((-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0).toFloat()
            a2 = (((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
        }

        fun configureHighShelf(sampleRate: Int, freq: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.05) {
                setIdentity()
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * (freq.coerceAtMost(sampleRate * 0.45) / sampleRate)
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * kotlin.math.sqrt(a) * alpha

            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = ((a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0).toFloat()
            b1 = ((-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0).toFloat()
            b2 = ((a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0).toFloat()
            a1 = ((2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0).toFloat()
            a2 = (((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0).toFloat()
        }

        private fun setIdentity() {
            b0 = 1f; b1 = 0f; b2 = 0f; a1 = 0f; a2 = 0f
        }
    }

    companion object {
        private const val MAX_LAYERED_MS = 350
        private const val MAX_ECHO_MS = 800
        private const val LIMITER_THRESHOLD = 0.85f

        /**
         * Returns true when any PCM DSP stage (everything except playback speed/pitch)
         * is active and needs sample processing.
         */
        fun hasActivePcmEffects(state: AudioFxState): Boolean {
            return state.layeredEnabled ||
                abs(state.eqBassDb) >= 0.05f ||
                abs(state.eqMidDb) >= 0.05f ||
                abs(state.eqTrebleDb) >= 0.05f ||
                state.compAmount > 0.01f ||
                state.boostDb > 0.05f ||
                state.limiterEnabled ||
                abs(state.spatialWidth - 1.0f) >= 0.01f ||
                state.echoMode != EchoMode.OFF
        }

        /**
         * Returns true when any non-trivial Audio FX effect (including pitch) is enabled
         * beyond simple playback speed.
         */
        fun requiresFullDspChain(state: AudioFxState): Boolean {
            return hasActivePcmEffects(state) || abs(state.pitchSemitones) >= 0.05f
        }
    }
}
