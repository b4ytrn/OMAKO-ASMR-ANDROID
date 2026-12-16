package com.omako.asmr.player

import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.EchoMode
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class AudioEngineSnapshot(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val sampleRateHz: Int = 44100,
    val errorMessage: String? = null
)

interface AudioEngine {
    val snapshot: StateFlow<AudioEngineSnapshot>
    fun initialize()
    fun load(uriOrUrl: String, headers: Map<String, String> = emptyMap(), startPositionMs: Long = 0L, playWhenReady: Boolean = true)
    fun play()
    fun pause()
    fun stop()
    fun seekTo(positionMs: Long)
    fun applyFx(state: AudioFxState)
    fun release()
}

object AudioFxChainBuilder {

    fun buildLavfiFilterString(state: AudioFxState, sampleRateHz: Int = 44100): String {
        val sr = if (sampleRateHz > 0) sampleRateHz else 44100
        val linearStages = mutableListOf<String>()

        // 2. 3-Band ASMR EQ
        if (abs(state.eqBassDb) >= 0.05f) {
            linearStages.add("lowshelf=f=140:g=${fmt(state.eqBassDb)}:t=q:w=0.7")
        }
        if (abs(state.eqMidDb) >= 0.05f) {
            linearStages.add("equalizer=f=2400:t=q:w=1.2:g=${fmt(state.eqMidDb)}")
        }
        if (abs(state.eqTrebleDb) >= 0.05f) {
            linearStages.add("treble=f=7500:g=${fmt(state.eqTrebleDb)}:t=q:w=0.7")
        }

        // 3. Whisper Compressor
        val comp = state.compAmount.coerceIn(0.0f, 1.0f)
        if (comp >= 0.05f) {
            val ratio = 1.5f + comp * 2.5f
            val makeup = 1.0f + comp * 3.0f
            linearStages.add(
                "acompressor=threshold=-24dB:ratio=${fmt(ratio)}:attack=15:release=180:makeup=${fmt(makeup)}"
            )
        }

        // 4. Volume Boost (placed BEFORE Night Limiter for ear safety)
        val boost = state.boostDb.coerceIn(0.0f, 25.0f)
        if (boost >= 0.5f) {
            linearStages.add("volume=${fmt(boost)}dB")
        }

        // 5. Night Limiter / Anti-Kaget
        if (state.limiterEnabled) {
            linearStages.add("alimiter=limit=0.85:attack=5:release=80")
        }

        // 6. 3D Binaural Width
        val width = state.spatialWidth.coerceIn(0.50f, 2.00f)
        if (abs(width - 1.0f) >= 0.02f) {
            linearStages.add("extrastereo=m=${fmt(width)}")
        }

        // 7. Independent Pitch + Formant Shift
        val st = state.pitchSemitones.coerceIn(-4.0f, 4.0f)
        if (abs(st) >= 0.1f) {
            val scale = 2.0.pow(st / 12.0)
            val newSr = (sr * scale).roundToInt().coerceAtLeast(8000)
            val invScale = (1.0 / scale).coerceIn(0.5, 2.0)
            linearStages.add("asetrate=$newSr,aresample=$sr:resampler=soxr,atempo=${fmt(invScale)}")
        }

        // 8. Echo / Reverb
        buildEchoFilter(state)?.let { linearStages.add(it) }

        // 1. Layered ASMR (must come FIRST in the signal chain)
        if (state.layeredEnabled) {
            val delay = state.layeredDelayMs.coerceIn(5, 350)
            val dry = state.layeredDry.coerceIn(0.50f, 1.00f)
            val gain = state.layeredGain.coerceIn(0.10f, 1.00f)
            val layeredGraph =
                "[asplit[a][b];[a]volume=${fmt(dry)}[a2];[b]adelay=$delay|$delay,volume=${fmt(gain)}[b2];[a2][b2]amix=inputs=2:normalize=0"
            return if (linearStages.isEmpty()) {
                "lavfi=$layeredGraph]"
            } else {
                "lavfi=$layeredGraph,${linearStages.joinToString(",")}]"
            }
        }

        if (linearStages.isEmpty()) return ""
        return "lavfi=[${linearStages.joinToString(",")}]"
    }

    private fun buildEchoFilter(state: AudioFxState): String? {
        return when (state.echoMode) {
            EchoMode.OFF -> null
            EchoMode.ROOM -> "aecho=0.85:0.88:35|70:0.25|0.12"
            EchoMode.HALL -> "aecho=0.80:0.88:75|155|240:0.38|0.25|0.14"
            EchoMode.DREAMY -> "aecho=0.80:0.92:95|190|295:0.45|0.32|0.18"
            EchoMode.CUSTOM -> {
                val inGain = state.echoInGain.coerceIn(0.50f, 1.00f)
                val outGain = state.echoOutGain.coerceIn(0.50f, 1.00f)
                val d = state.echoDelayMs.coerceIn(20, 400)
                val dec = state.echoDecay.coerceIn(0.05f, 0.80f)
                val tap2 = state.echoTap2Ratio.coerceIn(0.00f, 1.00f)
                if (tap2 >= 0.05f) {
                    val d2 = d * 2
                    val dec2 = dec * tap2
                    "aecho=${fmt(inGain)}:${fmt(outGain)}:$d|$d2:${fmt(dec)}|${fmt(dec2)}"
                } else {
                    "aecho=${fmt(inGain)}:${fmt(outGain)}:$d:${fmt(dec)}"
                }
            }
        }
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
    private fun fmt(v: Double): String = String.format(Locale.US, "%.4f", v)
}
