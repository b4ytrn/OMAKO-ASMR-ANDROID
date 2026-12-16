package com.omako.asmr.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class EchoMode(val key: String, val label: String) {
    OFF("off", "Off"),
    ROOM("room", "Room"),
    HALL("hall", "Hall"),
    DREAMY("dreamy", "Dreamy"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromKey(key: String): EchoMode = entries.firstOrNull { it.key == key } ?: OFF
    }
}

@Serializable
data class AudioFxState(
    val presetKey: String = "off",
    val layeredEnabled: Boolean = false,
    val layeredDelayMs: Int = 45,
    val layeredDry: Float = 1.0f,
    val layeredGain: Float = 0.55f,
    val eqBassDb: Float = 0.0f,
    val eqMidDb: Float = 0.0f,
    val eqTrebleDb: Float = 0.0f,
    val compAmount: Float = 0.0f,
    val boostDb: Float = 0.0f,
    val limiterEnabled: Boolean = false,
    val spatialWidth: Float = 1.0f,
    val pitchSemitones: Float = 0.0f,
    val echoMode: EchoMode = EchoMode.OFF,
    val echoInGain: Float = 0.85f,
    val echoOutGain: Float = 0.88f,
    val echoDelayMs: Int = 85,
    val echoDecay: Float = 0.35f,
    val echoTap2Ratio: Float = 0.50f,
    val speed: Float = 1.0f
)

data class AudioFxPreset(
    val key: String,
    val displayName: String,
    val isBuiltIn: Boolean,
    val state: AudioFxState
)

object BuiltInAudioFxPresets {
    val off = AudioFxPreset(
        key = "off",
        displayName = "Off (Reset)",
        isBuiltIn = true,
        state = AudioFxState(
            presetKey = "off",
            layeredEnabled = false,
            layeredDelayMs = 45,
            layeredDry = 1.0f,
            layeredGain = 0.55f,
            eqBassDb = 0.0f,
            eqMidDb = 0.0f,
            eqTrebleDb = 0.0f,
            compAmount = 0.0f,
            boostDb = 0.0f,
            limiterEnabled = false,
            spatialWidth = 1.0f,
            pitchSemitones = 0.0f,
            echoMode = EchoMode.OFF,
            echoInGain = 0.85f,
            echoOutGain = 0.88f,
            echoDelayMs = 85,
            echoDecay = 0.35f,
            echoTap2Ratio = 0.50f,
            speed = 1.0f
        )
    )

    val earWhisper = AudioFxPreset(
        key = "ear_whisper",
        displayName = "Ear Whisper",
        isBuiltIn = true,
        state = AudioFxState(
            presetKey = "ear_whisper",
            layeredEnabled = false,
            eqBassDb = 2.0f,
            eqMidDb = 2.5f,
            eqTrebleDb = -3.0f,
            compAmount = 0.45f,
            limiterEnabled = true,
            spatialWidth = 1.25f,
            speed = 1.0f,
            pitchSemitones = 0.0f,
            echoMode = EchoMode.OFF
        )
    )

    val succubus = AudioFxPreset(
        key = "succubus",
        displayName = "Succubus",
        isBuiltIn = true,
        state = AudioFxState(
            presetKey = "succubus",
            layeredEnabled = true,
            layeredDelayMs = 28,
            layeredGain = 0.35f,
            layeredDry = 0.95f,
            echoMode = EchoMode.CUSTOM,
            echoDelayMs = 55,
            echoDecay = 0.22f,
            echoInGain = 0.88f,
            echoOutGain = 0.90f,
            echoTap2Ratio = 0.45f,
            eqBassDb = 3.0f,
            eqMidDb = 1.0f,
            eqTrebleDb = -2.5f,
            compAmount = 0.35f,
            limiterEnabled = true,
            spatialWidth = 1.35f,
            speed = 0.95f,
            pitchSemitones = 0.0f
        )
    )

    val softBed = AudioFxPreset(
        key = "soft_bed",
        displayName = "Soft Bed",
        isBuiltIn = true,
        state = AudioFxState(
            presetKey = "soft_bed",
            eqBassDb = 3.5f,
            eqMidDb = 0.5f,
            eqTrebleDb = -4.0f,
            compAmount = 0.55f,
            limiterEnabled = true,
            spatialWidth = 1.10f,
            speed = 0.96f,
            pitchSemitones = 0.0f,
            layeredEnabled = false,
            echoMode = EchoMode.OFF
        )
    )

    val wetWide = AudioFxPreset(
        key = "wet_wide",
        displayName = "Wet & Wide",
        isBuiltIn = true,
        state = AudioFxState(
            presetKey = "wet_wide",
            eqBassDb = 1.5f,
            eqMidDb = 2.0f,
            eqTrebleDb = -1.0f,
            compAmount = 0.30f,
            limiterEnabled = true,
            spatialWidth = 1.45f,
            speed = 1.0f,
            pitchSemitones = 0.0f,
            layeredEnabled = false,
            echoMode = EchoMode.OFF
        )
    )

    val all: List<AudioFxPreset> = listOf(off, earWhisper, succubus, softBed, wetWide)
}
