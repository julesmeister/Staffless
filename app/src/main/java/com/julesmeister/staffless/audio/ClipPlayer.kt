package com.julesmeister.staffless.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack

/** Plays part of a recording and says where it has got to. */
class ClipPlayer {
    @Volatile private var running = false
    @Volatile private var track: AudioTrack? = null
    @Volatile private var startAt = 0
    private var thread: Thread? = null

    val isPlaying: Boolean get() = running

    /** The sample now coming out of the speaker, or null when stopped. */
    fun position(): Int? {
        val t = track ?: return null
        if (!running) return null
        return runCatching { startAt + t.playbackHeadPosition }.getOrNull()
    }

    fun play(samples: ShortArray, from: Int, to: Int, onDone: () -> Unit) {
        stop()
        val a = from.coerceIn(0, samples.size); val b = to.coerceIn(a, samples.size)
        if (b - a < 100) return
        val minBuf = AudioTrack.getMinBufferSize(CLIP_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(CLIP_RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, CLIP_RATE / 5 * 2))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        startAt = a
        track = t
        running = true
        thread = Thread({
            var natural = false
            try {
                t.play()
                var i = a
                while (running && i < b) {
                    val n = minOf(2048, b - i)
                    t.write(samples, i, n)
                    i += n
                }
                while (running && t.playbackHeadPosition < b - a) Thread.sleep(15)
                natural = running
            } catch (_: Exception) {
            } finally {
                running = false
                runCatching { t.pause(); t.flush(); t.release() }
                if (track === t) track = null
                if (natural) onDone()
            }
        }, "staffless-clip").also { it.start() }
    }

    fun stop() {
        running = false
        thread?.join(300)
        thread = null
    }
}
