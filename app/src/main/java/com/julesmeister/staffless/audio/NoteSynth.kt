package com.julesmeister.staffless.audio

import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** Plays the heard notes back as a plain bowed tone, so the melody can be heard without the recording. */
object NoteSynth {
    /** Bowed-string colour: strong low harmonics, falling away above. */
    private val HARMONICS = floatArrayOf(1f, 0.55f, 0.4f, 0.25f, 0.18f, 0.12f, 0.08f, 0.05f)
    private const val LEVEL = 0.22f

    /** A track as long as the recording, with each note at its own time. */
    fun render(notes: List<HeardNote>, total: Int): ShortArray {
        val out = FloatArray(total)
        val attack = CLIP_RATE / 50   // 20 ms
        val release = CLIP_RATE / 25  // 40 ms
        val norm = HARMONICS.sum()
        for (n in notes) {
            val hz = Pitch.hz(n.midi)
            val a = n.start.coerceIn(0, total)
            val b = (n.end + release).coerceIn(a, total)
            val held = n.end - n.start
            var phase = 0.0
            for (i in a until b) {
                val t = i - n.start
                // Vibrato creeps in after the first moment, as a player's does.
                val vib = if (t > CLIP_RATE / 7) 1 + 0.004 * sin(2 * PI * 5.5 * t / CLIP_RATE) else 1.0
                phase += 2 * PI * hz * vib / CLIP_RATE
                var v = 0f
                for (h in HARMONICS.indices) {
                    if (hz * (h + 1) > CLIP_RATE / 2.2) break
                    v += HARMONICS[h] * sin(phase * (h + 1)).toFloat()
                }
                val env = when {
                    t < attack -> t.toFloat() / attack
                    t < held -> 1f
                    else -> 1f - (t - held).toFloat() / release
                }.coerceIn(0f, 1f)
                out[i] += v / norm * env * LEVEL
            }
        }
        return ShortArray(total) { (out[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
    }

    /** The recording and the melody together, the recording a little lower so the melody shows through. */
    fun mix(recording: ShortArray, melody: ShortArray): ShortArray =
        ShortArray(min(recording.size, melody.size)) {
            (recording[it] * 0.7f + melody[it]).toInt().coerceIn(-32768, 32767).toShort()
        }
}
