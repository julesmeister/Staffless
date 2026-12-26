package com.julesmeister.staffless.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** A tone in seconds. hz = null is silence. */
data class Tone(val start: Double, val dur: Double, val hz: Double?)

/**
 * A small bowed-string synth: a band-limited wavetable with a violin-ish harmonic mix,
 * a soft bow attack, a little delayed vibrato and a short release. Streams through AudioTrack.
 */
class Player {
    @Volatile private var running = false
    @Volatile private var track: AudioTrack? = null
    private var thread: Thread? = null

    val isPlaying: Boolean get() = running

    /** Seconds played so far by the speaker (not just written), or null when stopped. */
    fun seconds(): Double? {
        val t = track ?: return null
        if (!running) return null
        return runCatching { t.playbackHeadPosition.toDouble() / SR }.getOrNull()
    }

    fun play(tones: List<Tone>, onDone: () -> Unit = {}) {
        stop()
        if (tones.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SR)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setBufferSizeInBytes(maxOf(minBuf, SR / 5 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        running = true
        val job = Thread({ stream(t, tones, onDone) }, "staffless-synth")
        thread = job
        t.play()
        job.start()
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
    }

    private fun stream(t: AudioTrack, tones: List<Tone>, onDone: () -> Unit) {
        val end = tones.maxOf { it.start + it.dur }
        val total = (end * SR).toLong() + SR / 10
        val buf = ShortArray(1024)
        var frame = 0L
        var idx = 0
        var phase = 0.0
        var natural = false
        try {
            while (running && frame < total) {
                for (i in buf.indices) {
                    val time = frame.toDouble() / SR
                    while (idx < tones.size && time >= tones[idx].start + tones[idx].dur) idx++
                    val tone = tones.getOrNull(idx)
                    var v = 0.0
                    if (tone?.hz != null && time >= tone.start) {
                        val into = time - tone.start
                        val left = tone.start + tone.dur - time
                        val vib = if (into > 0.18) 1.0 + 0.0045 * sin(2 * PI * 5.6 * into) * min(1.0, (into - 0.18) / 0.25) else 1.0
                        phase += tone.hz * vib / SR
                        if (phase >= 1.0) phase -= 1.0
                        v = TABLE[(phase * TABLE_SIZE).toInt() and (TABLE_SIZE - 1)] * envelope(into, left, tone.dur)
                    }
                    buf[i] = (v * VOLUME * Short.MAX_VALUE).toInt().toShort()
                    frame++
                }
                t.write(buf, 0, buf.size)
            }
            if (running) {
                // Let the speaker catch up before saying we're done.
                while (running && t.playbackHeadPosition < total) Thread.sleep(15)
                natural = running
            }
        } catch (_: Exception) {
        } finally {
            running = false
            runCatching { t.pause(); t.flush(); t.release() }
            if (track === t) track = null
            if (natural) onDone()
        }
    }

    private fun envelope(into: Double, left: Double, dur: Double): Double {
        val attack = min(0.035, dur * 0.3)
        val release = min(0.06, dur * 0.3)
        val a = if (into < attack) into / attack else 1.0
        // A bow bites, then settles.
        val bite = 1.0 + 0.18 * (1.0 - min(1.0, into / 0.12))
        val r = if (left < release) left / release else 1.0
        return a * r * bite / 1.18
    }

    companion object {
        const val SR = 44100
        private const val VOLUME = 0.42
        private const val TABLE_SIZE = 4096
        private val TABLE: DoubleArray = run {
            // Sawtooth-like falloff with a gentle body resonance around the 3rd-5th harmonics.
            val amps = DoubleArray(14) { i ->
                val n = i + 1
                val body = 1.0 + 0.6 * kotlin.math.exp(-((n - 4.0).pow(2)) / 3.0)
                body / n.toDouble().pow(1.15)
            }
            val t = DoubleArray(TABLE_SIZE) { s ->
                val x = 2 * PI * s / TABLE_SIZE
                amps.indices.sumOf { i -> amps[i] * sin((i + 1) * x) }
            }
            val peak = t.maxOf { kotlin.math.abs(it) }
            DoubleArray(TABLE_SIZE) { t[it] / peak }
        }
    }
}

/** Seconds for a chart timeline at [bpm], starting [from] beats in. Tied notes become one tone. */
fun Timeline.tones(bpm: Int, from: Double = 0.0): List<Tone> {
    val spb = 60.0 / bpm
    return events.filter { it.start + it.beats > from + 1e-6 }.map { e ->
        val start = maxOf(e.start, from)
        Tone((start - from) * spb, (e.start + e.beats - start) * spb, e.midi?.let(Pitch::hz))
    }
}
