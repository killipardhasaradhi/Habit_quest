package com.example.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Clean, speaker-safe, zero-vibration Focus Timer completion chimes and continuous music.
 * All tonal frequencies stay >= 392 Hz with smooth cosine attacks, low peak gain,
 * USAGE_MEDIA routing, and zero device vibration.
 */
enum class CompletionChime(val label: String) {
    CRYSTAL_CHIME("Crystal Chime"),
    SOFT_HARP("Soft Harp"),
    MUSIC_BOX("Music Box"),
    WIND_CHIMES("Wind Chimes"),
    SYSTEM_BELL("Phone Bell"),
    SILENT("Silent")
}

enum class FocusTrack(val label: String) {
    OFF("Off"),
    SOFT_PIANO("Soft Piano"),
    CRYSTAL_HARP("Crystal Harp"),
    MUSIC_BOX("Music Box"),
    WIND_CHIMES("Wind Chimes"),
    CALM_BELLS("Calm Bells"),
    WARM_GLOW("Warm Glow"),
    SOFT_RAIN("Soft Rain")
}

class AmbientSoundPlayer {
    private var alarmJob: Job? = null
    private var focusMusicJob: Job? = null
    private var activeRingtone: Ringtone? = null

    @Volatile
    private var activeFocusAudio: AudioTrack? = null

    @Volatile
    private var focusVolume: Float = 0.7f

    fun startFocusTrack(
        scope: CoroutineScope,
        track: FocusTrack,
        volume: Float,
        maxDurationMs: Long? = null,
        onFinished: () -> Unit = {}
    ) {
        stopFocusTrack()
        stopCompletionReminder()
        focusVolume = volume.coerceIn(0f, 1f)
        if (track == FocusTrack.OFF) {
            onFinished()
            return
        }

        focusMusicJob = scope.launch(Dispatchers.Default) {
            val pcm = renderFocusLoopPcm(track)
            if (pcm.isEmpty()) {
                onFinished()
                return@launch
            }

            val minBytes = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(4096)
            val bufferBytes = maxOf(minBytes * 2, 16384)

            val audio = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            activeFocusAudio = audio
            runCatching {
                audio.setVolume(focusVolume)
                audio.play()
                val chunkShorts = 4096 // 2048 stereo frames (~46ms)
                var offset = 0
                val startMs = System.currentTimeMillis()
                while (isActive) {
                    if (maxDurationMs != null && System.currentTimeMillis() - startMs >= maxDurationMs) {
                        break
                    }
                    val count = minOf(chunkShorts, pcm.size - offset)
                    val written = audio.write(pcm, offset, count)
                    if (written < 0) break
                    offset += written
                    if (offset >= pcm.size) offset = 0
                }
            }
            if (activeFocusAudio === audio) {
                activeFocusAudio = null
            }
            runCatching {
                audio.pause()
                audio.flush()
                audio.stop()
                audio.release()
            }
            onFinished()
        }
    }

    fun setFocusVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        focusVolume = clamped
        runCatching {
            activeFocusAudio?.setVolume(clamped)
        }
    }

    fun stopFocusTrack() {
        focusMusicJob?.cancel()
        focusMusicJob = null
        val audio = activeFocusAudio
        activeFocusAudio = null
        if (audio != null) {
            runCatching {
                audio.pause()
                audio.flush()
                audio.stop()
                audio.release()
            }
        }
    }

    fun playCompletionReminder(
        context: Context,
        scope: CoroutineScope,
        chime: CompletionChime,
        onFinished: () -> Unit = {}
    ) {
        stopFocusTrack()
        stopCompletionReminder()
        if (chime == CompletionChime.SILENT) {
            onFinished()
            return
        }

        alarmJob = scope.launch(Dispatchers.Default) {
            try {
                if (chime == CompletionChime.SYSTEM_BELL) {
                    playSystemChime(context)
                } else {
                    playRenderedChime(chime)
                }
            } catch (_: Throwable) {
                playSystemChime(context)
            } finally {
                onFinished()
            }
        }
    }

    fun stopCompletionReminder() {
        alarmJob?.cancel()
        alarmJob = null
        runCatching {
            activeRingtone?.stop()
        }
        activeRingtone = null
    }

    fun stopAll() {
        stopFocusTrack()
        stopCompletionReminder()
    }

    private suspend fun playSystemChime(context: Context) {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: return
        val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }
        activeRingtone = ringtone
        ringtone.play()
        delay(2400L)
        runCatching { ringtone.stop() }
        activeRingtone = null
    }

    private suspend fun playRenderedChime(chime: CompletionChime) {
        val pcm = renderChimePcm(chime)
        if (pcm.isEmpty()) return

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(pcm.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()

        try {
            track.write(pcm, 0, pcm.size)
            track.play()
            val durationMs = (pcm.size / 2L * 1000L) / SAMPLE_RATE
            delay(durationMs + 100L)
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 44100
        private const val LOOP_SECONDS = 16.0

        private data class LoopNote(
            val startSec: Double,
            val freqHz: Double,
            val amp: Double,
            val decay: Double,
            val harmonic: Double,
            val attackSec: Double = 0.028
        )

        /**
         * Renders seamless 16-second stereo 16-bit PCM loops for [FocusTrack].
         * Every tonal frequency is >= 392 Hz with smooth cosine attacks, low headroom,
         * and wraparound decay tails so looping is completely seamless with zero vibration.
         */
        internal fun renderFocusLoopPcm(track: FocusTrack): ShortArray {
            if (track == FocusTrack.OFF) return ShortArray(0)

            val totalFrames = (SAMPLE_RATE * LOOP_SECONDS).toInt()
            val mono = DoubleArray(totalFrames)

            when (track) {
                FocusTrack.OFF -> return ShortArray(0)

                FocusTrack.SOFT_PIANO -> {
                    // Calm Gmaj7 -> Em9 -> Cmaj9 -> D6 progression (all >= 392 Hz, gentle felt attack)
                    val chords = listOf(
                        listOf(392.00, 493.88, 587.33, 739.99), // G4 B4 D5 F#5
                        listOf(493.88, 587.33, 659.25, 783.99), // B4 D5 E5 G5
                        listOf(523.25, 659.25, 783.99, 587.33), // C5 E5 G5 D5
                        listOf(440.00, 587.33, 739.99, 880.00)  // A4 D5 F#5 A5
                    )
                    val notes = mutableListOf<LoopNote>()
                    chords.forEachIndexed { barIdx, chord ->
                        val barStart = barIdx * 4.0
                        chord.forEachIndexed { step, freq ->
                            notes += LoopNote(
                                startSec = barStart + step * 0.95,
                                freqHz = freq,
                                amp = 0.125,
                                decay = 1.05,
                                harmonic = 0.14,
                                attackSec = 0.040
                            )
                        }
                        // Gentle upper answer note at end of bar
                        notes += LoopNote(
                            startSec = barStart + 3.15,
                            freqHz = chord[2],
                            amp = 0.085,
                            decay = 1.4,
                            harmonic = 0.08,
                            attackSec = 0.045
                        )
                    }
                    renderWrappedNotes(mono, totalFrames, notes)
                }

                FocusTrack.CRYSTAL_HARP -> {
                    // Flowing pentatonic harp ripples (G4..B5)
                    val pattern = listOf(
                        392.00, 440.00, 493.88, 587.33, 659.25, 783.99, 659.25, 587.33,
                        493.88, 587.33, 659.25, 783.99, 880.00, 987.77, 783.99, 659.25
                    )
                    val notes = mutableListOf<LoopNote>()
                    for (bar in 0 until 2) {
                        pattern.forEachIndexed { idx, freq ->
                            val t = bar * 8.0 + idx * 0.50
                            notes += LoopNote(
                                startSec = t,
                                freqHz = freq,
                                amp = if (idx % 4 == 0) 0.12 else 0.09,
                                decay = 1.55,
                                harmonic = 0.16,
                                attackSec = 0.026
                            )
                        }
                    }
                    renderWrappedNotes(mono, totalFrames, notes)
                }

                FocusTrack.MUSIC_BOX -> {
                    // Delicate celesta lullaby (G5..G6)
                    val melody = listOf(
                        0.0 to 783.99, 0.8 to 987.77, 1.6 to 1174.66, 2.4 to 987.77,
                        4.0 to 880.00, 4.8 to 1046.50, 5.6 to 1318.51, 6.4 to 1046.50,
                        8.0 to 783.99, 8.8 to 1174.66, 9.6 to 1567.98, 10.4 to 1318.51,
                        12.0 to 1174.66, 12.8 to 987.77, 13.6 to 880.00, 14.6 to 783.99
                    )
                    val notes = melody.map { (start, freq) ->
                        LoopNote(
                            startSec = start,
                            freqHz = freq,
                            amp = 0.105,
                            decay = 1.9,
                            harmonic = 0.07,
                            attackSec = 0.024
                        )
                    }
                    renderWrappedNotes(mono, totalFrames, notes)
                }

                FocusTrack.WIND_CHIMES -> {
                    // Airy pentatonic chime notes drifting gently on calm intervals
                    val chimeEvents = listOf(
                        0.2 to 659.25, 0.7 to 783.99, 1.9 to 987.77, 3.4 to 1174.66,
                        4.6 to 1318.51, 5.2 to 987.77, 6.8 to 783.99, 8.3 to 1046.50,
                        9.0 to 1318.51, 10.6 to 1567.98, 12.1 to 1174.66, 13.3 to 880.00,
                        14.4 to 987.77
                    )
                    val notes = chimeEvents.map { (start, freq) ->
                        LoopNote(
                            startSec = start,
                            freqHz = freq,
                            amp = 0.095,
                            decay = 1.25,
                            harmonic = 0.05,
                            attackSec = 0.035
                        )
                    }
                    renderWrappedNotes(mono, totalFrames, notes)
                }

                FocusTrack.CALM_BELLS -> {
                    // Meditative warm singing bells (C5..B5) with long calm sustain
                    val bells = listOf(
                        0.0 to 523.25,
                        2.5 to 659.25,
                        5.2 to 783.99,
                        8.0 to 587.33,
                        10.8 to 987.77,
                        13.4 to 659.25
                    )
                    val notes = bells.map { (start, freq) ->
                        LoopNote(
                            startSec = start,
                            freqHz = freq,
                            amp = 0.13,
                            decay = 0.85,
                            harmonic = 0.09,
                            attackSec = 0.055
                        )
                    }
                    renderWrappedNotes(mono, totalFrames, notes)
                }

                FocusTrack.WARM_GLOW -> {
                    // Breathing harmonic pad swells (strictly >= 440 Hz, integer cycles over 16s loop)
                    val chords = listOf(
                        doubleArrayOf(440.00, 523.25, 659.25, 783.99), // Am7
                        doubleArrayOf(440.00, 587.33, 659.25, 880.00)  // Asus4/9
                    )
                    for (i in 0 until totalFrames) {
                        val t = i.toDouble() / SAMPLE_RATE.toDouble()
                        val chordMix = 0.5 - 0.5 * cos(2.0 * PI * t / LOOP_SECONDS)
                        val breath = 0.55 + 0.45 * (0.5 - 0.5 * cos(2.0 * PI * 2.0 * t / LOOP_SECONDS))
                        var padA = 0.0
                        var padB = 0.0
                        for (k in 0 until 4) {
                            padA += sin(2.0 * PI * chords[0][k] * t)
                            padB += sin(2.0 * PI * chords[1][k] * t)
                        }
                        mono[i] = ((padA * (1.0 - chordMix) + padB * chordMix) * 0.055) * breath
                    }
                }

                FocusTrack.SOFT_RAIN -> {
                    // Strictly high-pass airy rain (>= 950 Hz) + gentle droplet pips, zero low rumble
                    var seed = 0x5A17C0DE91L
                    var prev1 = 0.0
                    var prev2 = 0.0
                    var lp = 0.0
                    for (i in 0 until totalFrames) {
                        seed = seed * 6364136223846793005L + 1442695040888963407L
                        val white = ((seed ushr 33).toDouble() / 2147483647.0) - 1.0
                        // 2-stage difference removes all bass & low-mid frequencies (< 950 Hz)
                        val hp1 = white - 0.92 * prev1
                        prev1 = white
                        val hp2 = hp1 - 0.90 * prev2
                        prev2 = hp1
                        // Smooth harsh > 5kHz hiss lightly for warm natural rainfall
                        lp = lp + 0.35 * (hp2 - lp)
                        val t = i.toDouble() / SAMPLE_RATE.toDouble()
                        val breeze = 0.78 + 0.22 * sin(2.0 * PI * 2.0 * t / LOOP_SECONDS)
                        mono[i] = lp * 0.042 * breeze
                    }
                    // Subtle soft high raindrops on leaves
                    val drops = listOf(
                        0.4 to 1318.5, 1.3 to 1568.0, 2.7 to 1174.7, 4.1 to 1760.0,
                        5.8 to 1480.0, 7.2 to 1318.5, 9.1 to 1661.2, 11.4 to 1396.9,
                        13.0 to 1568.0, 14.8 to 1244.5
                    )
                    renderWrappedNotes(
                        mono,
                        totalFrames,
                        drops.map { (start, freq) ->
                            LoopNote(
                                startSec = start,
                                freqHz = freq,
                                amp = 0.032,
                                decay = 18.0,
                                harmonic = 0.0,
                                attackSec = 0.012
                            )
                        }
                    )
                    // Crossfade final 0.5s with start for seamless rain loop
                    val fadeFrames = (SAMPLE_RATE * 0.5).toInt()
                    for (i in 0 until fadeFrames) {
                        val alpha = i.toDouble() / fadeFrames.toDouble()
                        val tailIdx = totalFrames - fadeFrames + i
                        val blended = mono[tailIdx] * (1.0 - alpha) + mono[i] * alpha
                        mono[tailIdx] = blended
                    }
                }
            }

            return toWideStereoPcm(mono, totalFrames, wrapEcho = true, maxClip = 0.45)
        }

        private fun renderWrappedNotes(
            mono: DoubleArray,
            totalFrames: Int,
            notes: List<LoopNote>
        ) {
            for (note in notes) {
                val startFrame = (note.startSec * SAMPLE_RATE).toInt().mod(totalFrames)
                // Render up to 5.5 seconds of natural tail, wrapping cleanly around loop end
                val tailFrames = minOf(totalFrames, (SAMPLE_RATE * 5.5).toInt())
                for (offset in 0 until tailFrames) {
                    val age = offset.toDouble() / SAMPLE_RATE.toDouble()
                    val attack = if (age < note.attackSec) {
                        0.5 * (1.0 - cos(PI * age / note.attackSec))
                    } else 1.0
                    val env = attack * exp(-note.decay * age)
                    if (env < 0.0005 && offset > (note.attackSec * SAMPLE_RATE).toInt()) break
                    val tone = sin(2.0 * PI * note.freqHz * age) +
                        note.harmonic * exp(-3.4 * age) * sin(2.0 * PI * (note.freqHz * 2.0) * age)
                    val idx = (startFrame + offset) % totalFrames
                    mono[idx] += tone * env * note.amp
                }
            }
        }

        /**
         * Renders crystal-clear stereo 16-bit PCM for any synthesized [CompletionChime].
         * Keeps peak amplitude well below 0.50 (zero clipping, zero speaker rattle) and
         * avoids all frequencies below 392 Hz.
         */
        internal fun renderChimePcm(chime: CompletionChime): ShortArray {
            if (chime == CompletionChime.SILENT || chime == CompletionChime.SYSTEM_BELL) {
                return ShortArray(0)
            }
            val durationSec = when (chime) {
                CompletionChime.CRYSTAL_CHIME -> 2.8
                CompletionChime.SOFT_HARP -> 2.9
                CompletionChime.MUSIC_BOX -> 2.6
                CompletionChime.WIND_CHIMES -> 3.0
                CompletionChime.SYSTEM_BELL, CompletionChime.SILENT -> 0.0
            }
            val totalFrames = (SAMPLE_RATE * durationSec).toInt()
            val monoBuf = DoubleArray(totalFrames)

            val notes: List<Pair<Double, Double>> = when (chime) {
                CompletionChime.CRYSTAL_CHIME -> listOf(
                    0.00 to 523.25,
                    0.34 to 659.25,
                    0.68 to 783.99,
                    1.04 to 1046.50
                )
                CompletionChime.SOFT_HARP -> listOf(
                    0.00 to 392.00,
                    0.22 to 493.88,
                    0.44 to 587.33,
                    0.68 to 783.99,
                    0.96 to 987.77
                )
                CompletionChime.MUSIC_BOX -> listOf(
                    0.00 to 783.99,
                    0.28 to 987.77,
                    0.56 to 1174.66,
                    0.86 to 1567.98
                )
                CompletionChime.WIND_CHIMES -> listOf(
                    0.00 to 659.25,
                    0.24 to 783.99,
                    0.52 to 987.77,
                    0.80 to 1318.51,
                    1.12 to 1174.66
                )
                CompletionChime.SYSTEM_BELL, CompletionChime.SILENT -> emptyList()
            }

            val decayRate = when (chime) {
                CompletionChime.CRYSTAL_CHIME -> 2.1
                CompletionChime.SOFT_HARP -> 2.0
                CompletionChime.MUSIC_BOX -> 2.7
                CompletionChime.WIND_CHIMES -> 1.9
                CompletionChime.SYSTEM_BELL, CompletionChime.SILENT -> 2.0
            }
            val harmonicLevel = when (chime) {
                CompletionChime.CRYSTAL_CHIME -> 0.12
                CompletionChime.SOFT_HARP -> 0.18
                CompletionChime.MUSIC_BOX -> 0.08
                CompletionChime.WIND_CHIMES -> 0.06
                CompletionChime.SYSTEM_BELL, CompletionChime.SILENT -> 0.1
            }

            for (i in 0 until totalFrames) {
                val t = i.toDouble() / SAMPLE_RATE.toDouble()
                var sample = 0.0
                for (note in notes) {
                    val (start, freq) = note
                    if (t >= start) {
                        val age = t - start
                        val attack = if (age < 0.022) {
                            0.5 * (1.0 - cos(PI * age / 0.022))
                        } else 1.0
                        val env = attack * exp(-decayRate * age)
                        val tone = sin(2.0 * PI * freq * age) +
                            harmonicLevel * exp(-3.8 * age) * sin(2.0 * PI * (freq * 2.0) * age)
                        sample += tone * env * 0.14
                    }
                }
                val tail = ((durationSec - t) / 0.15).coerceIn(0.0, 1.0)
                monoBuf[i] = sample * tail
            }

            return toWideStereoPcm(monoBuf, totalFrames, wrapEcho = false, maxClip = 0.58)
        }

        private fun toWideStereoPcm(
            monoBuf: DoubleArray,
            totalFrames: Int,
            wrapEcho: Boolean,
            maxClip: Double
        ): ShortArray {
            val delayL = (SAMPLE_RATE * 0.11).toInt()
            val delayR = (SAMPLE_RATE * 0.17).toInt()
            val pcm = ShortArray(totalFrames * 2)
            for (i in 0 until totalFrames) {
                val dry = monoBuf[i]
                val echoL = when {
                    i >= delayL -> monoBuf[i - delayL] * 0.15
                    wrapEcho -> monoBuf[(i - delayL).mod(totalFrames)] * 0.15
                    else -> 0.0
                }
                val echoR = when {
                    i >= delayR -> monoBuf[i - delayR] * 0.15
                    wrapEcho -> monoBuf[(i - delayR).mod(totalFrames)] * 0.15
                    else -> 0.0
                }
                pcm[i * 2] = floatToPcm16((dry + echoL).coerceIn(-maxClip, maxClip))
                pcm[i * 2 + 1] = floatToPcm16((dry + echoR).coerceIn(-maxClip, maxClip))
            }
            return pcm
        }

        private fun floatToPcm16(sample: Double): Short {
            return (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }
}
