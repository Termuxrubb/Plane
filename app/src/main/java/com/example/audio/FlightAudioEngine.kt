package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.core.GameSettings
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.*

/**
 * Procedural real-time aviation audio synthesizer using Android AudioTrack + TextToSpeech
 * for English & Hindi simulated ATC / cabin announcements.
 * Never crashes or loops errors if audio hardware is unavailable.
 */
class FlightAudioEngine(context: Context) {

    private val appContext = context.applicationContext
    private var audioThread: Thread? = null
    private var track: AudioTrack? = null
    @Volatile private var running = false
    @Volatile private var rpm = 0f
    @Volatile private var airspeedMps = 0f
    @Volatile private var rainIntensity = 0f
    @Volatile private var settings = GameSettings()
    @Volatile private var mutedForPause = false
    @Volatile private var beepTimer = 0f
    @Volatile private var beepFreq = 880f
    @Volatile private var thumpTimer = 0f
    @Volatile private var thunderTimer = 0f
    @Volatile private var stepTimer = 0f

    private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
            }
        } catch (e: Exception) {
            Log.w("FlightAudio", "TTS unavailable", e)
        }
    }

    fun start() {
        if (running) return
        running = true
        val sampleRate = 22050
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        audioThread = thread(isDaemon = true, name = "AeroAudioSynth") {
            try {
                val t = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = t
                t.play()

                val buf = ShortArray(512)
                var phaseJet = 0.0
                var phaseSub = 0.0
                var phaseBeep = 0.0
                var lfsr = 0x5A3C9F12
                var lpNoise = 0f

                while (running) {
                    val s = settings
                    val master = if (mutedForPause) 0f else s.masterVolume
                    val engVol = master * s.engineVolume
                    val envVol = master * s.environmentVolume
                    val alertVol = master * s.alertVolume
                    val curRpm = rpm
                    val windLvl = ((airspeedMps / 160f).coerceIn(0f, 1f) * 0.45f + rainIntensity * 0.25f) * envVol

                    val turbineFreq = 180.0 + curRpm * 520.0
                    val roarFreq = 58.0 + curRpm * 92.0
                    val dt = 1.0 / sampleRate

                    for (i in buf.indices) {
                        // Fast deterministic noise generator for jet exhaust & rushing wind
                        lfsr = lfsr xor (lfsr shl 13)
                        lfsr = lfsr xor (lfsr ushr 17)
                        lfsr = lfsr xor (lfsr shl 5)
                        val white = ((lfsr and 0xFFFF) / 32767.5f) - 1f
                        lpNoise += (white - lpNoise) * 0.08f

                        phaseJet = (phaseJet + turbineFreq * dt) % 1.0
                        phaseSub = (phaseSub + roarFreq * dt) % 1.0

                        val turbine = sin(phaseJet * 2.0 * Math.PI).toFloat() * 0.09f * curRpm * engVol
                        val rumble = (sin(phaseSub * 2.0 * Math.PI).toFloat() * 0.14f + lpNoise * 0.42f) * curRpm * engVol
                        val wind = lpNoise * windLvl * 0.52f

                        var fx = 0f
                        if (beepTimer > 0f) {
                            beepTimer -= dt.toFloat()
                            phaseBeep = (phaseBeep + beepFreq * dt) % 1.0
                            fx += sin(phaseBeep * 2.0 * Math.PI).toFloat() * 0.28f * alertVol
                        }
                        if (thumpTimer > 0f) {
                            thumpTimer -= dt.toFloat()
                            fx += lpNoise * 0.55f * (thumpTimer / 0.22f) * master
                        }
                        if (thunderTimer > 0f) {
                            thunderTimer -= dt.toFloat()
                            val env = (thunderTimer / 1.8f).coerceIn(0f, 1f)
                            fx += (lpNoise * 0.75f + sin(phaseSub * 2.0 * Math.PI).toFloat() * 0.25f) * env * env * envVol * 0.85f
                        }
                        if (stepTimer > 0f) {
                            stepTimer -= dt.toFloat()
                            fx += lpNoise * 0.35f * (stepTimer / 0.06f) * envVol
                        }

                        val sample = (turbine + rumble + wind + fx).coerceIn(-0.95f, 0.95f)
                        buf[i] = (sample * 32767f).toInt().toShort()
                    }
                    t.write(buf, 0, buf.size)
                }
            } catch (e: Exception) {
                Log.w("FlightAudio", "Audio synth stopped safely: ${e.message}")
            }
        }
    }

    fun updateTelemetry(engineRpm: Float, speedMps: Float, rain: Float, paused: Boolean, cfg: GameSettings) {
        rpm = engineRpm.coerceIn(0f, 1f)
        airspeedMps = speedMps.coerceAtLeast(0f)
        rainIntensity = rain.coerceIn(0f, 1f)
        mutedForPause = paused
        settings = cfg
    }

    fun triggerWarningBeep(critical: Boolean) {
        beepFreq = if (critical) 980f else 660f
        beepTimer = if (critical) 0.22f else 0.12f
    }

    fun triggerTouchdown() {
        thumpTimer = 0.22f
    }

    fun triggerMechanicalClick() {
        beepFreq = 520f
        beepTimer = 0.055f
    }

    fun triggerMissionComplete() {
        beepFreq = 1175f
        beepTimer = 0.28f
    }

    fun triggerThunder() {
        thunderTimer = 1.8f
    }

    fun triggerFootstep() {
        if (stepTimer <= 0f) stepTimer = 0.06f
    }

    fun speak(text: String, lang: String) {
        if (!ttsReady || mutedForPause || settings.masterVolume < 0.05f || settings.voiceVolume < 0.05f) return
        try {
            val locale = if (lang == "HI") Locale.forLanguageTag("hi-IN") else Locale.US
            tts?.language = locale
            tts?.setSpeechRate(1.02f)
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "atc_${System.currentTimeMillis()}")
        } catch (_: Exception) {
            // Silently ignore TTS issues on devices lacking voice packs
        }
    }

    fun stopAndRelease() {
        running = false
        runCatching { audioThread?.join(250) }
        audioThread = null
        runCatching { track?.stop(); track?.release() }
        track = null
        runCatching { tts?.stop(); tts?.shutdown() }
        tts = null
        ttsReady = false
    }
}
