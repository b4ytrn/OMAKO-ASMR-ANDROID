package com.omako.asmr

import com.omako.asmr.domain.model.AudioFxState
import com.omako.asmr.domain.model.BuiltInAudioFxPresets
import com.omako.asmr.domain.model.EchoMode
import com.omako.asmr.player.AudioFxChainBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFxChainBuilderTest {

    @Test
    fun offPresetProducesEmptyChain() {
        val af = AudioFxChainBuilder.buildLavfiFilterString(BuiltInAudioFxPresets.off.state)
        assertEquals("", af)
    }

    @Test
    fun boostIsPlacedBeforeLimiterAndOrderIsExact() {
        val state = AudioFxState(
            layeredEnabled = true,
            layeredDelayMs = 28,
            layeredDry = 0.95f,
            layeredGain = 0.35f,
            eqBassDb = 3.0f,
            eqMidDb = 1.0f,
            eqTrebleDb = -2.5f,
            compAmount = 0.40f,
            boostDb = 6.0f,
            limiterEnabled = true,
            spatialWidth = 1.35f,
            pitchSemitones = 2.0f,
            echoMode = EchoMode.DREAMY
        )

        val af = AudioFxChainBuilder.buildLavfiFilterString(state, sampleRateHz = 48000)
        assertTrue(af.startsWith("lavfi=[asplit[a][b];[a]volume=0.95[a2];[b]adelay=28|28,volume=0.35[b2];[a2][b2]amix=inputs=2:normalize=0,"))

        val idxLow = af.indexOf("lowshelf=f=140:g=3.00:t=q:w=0.7")
        val idxEq = af.indexOf("equalizer=f=2400:t=q:w=1.2:g=1.00")
        val idxTreb = af.indexOf("treble=f=7500:g=-2.50:t=q:w=0.7")
        val idxComp = af.indexOf("acompressor=threshold=-24dB:ratio=2.50:attack=15:release=180:makeup=2.20")
        val idxVol = af.indexOf("volume=6.00dB")
        val idxLim = af.indexOf("alimiter=limit=0.85:attack=5:release=80")
        val idxExt = af.indexOf("extrastereo=m=1.35")
        val idxPitch = af.indexOf("asetrate=")
        val idxEcho = af.indexOf("aecho=0.80:0.92:95|190|295:0.45|0.32|0.18")

        assertTrue(idxLow in 1 until idxEq)
        assertTrue(idxEq < idxTreb)
        assertTrue(idxTreb < idxComp)
        assertTrue(idxComp < idxVol)
        assertTrue(idxVol < idxLim)
        assertTrue(idxLim < idxExt)
        assertTrue(idxExt < idxPitch)
        assertTrue(idxPitch < idxEcho)
    }

    @Test
    fun customEchoFormatsTwoTapsAndSingleTap() {
        val twoTap = AudioFxState(
            echoMode = EchoMode.CUSTOM,
            echoInGain = 0.88f,
            echoOutGain = 0.90f,
            echoDelayMs = 55,
            echoDecay = 0.22f,
            echoTap2Ratio = 0.45f
        )
        val af2 = AudioFxChainBuilder.buildLavfiFilterString(twoTap)
        assertTrue(af2.contains("aecho=0.88:0.90:55|110:0.22|0.10") || af2.contains("aecho=0.88:0.90:55|110:0.22|0.099"))

        val singleTap = twoTap.copy(echoTap2Ratio = 0.0f)
        val af1 = AudioFxChainBuilder.buildLavfiFilterString(singleTap)
        assertEquals("lavfi=[aecho=0.88:0.90:55:0.22]", af1)
    }

    @Test
    fun builtInPresetsBuildCleanly() {
        BuiltInAudioFxPresets.all.forEach { preset ->
            val af = AudioFxChainBuilder.buildLavfiFilterString(preset.state)
            if (preset.key == "off") {
                assertEquals("", af)
            } else {
                assertTrue("Preset ${preset.key} should produce lavfi chain", af.startsWith("lavfi=["))
                assertTrue("Preset ${preset.key} should end with ]", af.endsWith("]"))
            }
        }
    }
}
