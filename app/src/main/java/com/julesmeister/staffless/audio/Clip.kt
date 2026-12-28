package com.julesmeister.staffless.audio

import java.io.DataInputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Recordings are mono 16-bit PCM at this rate. */
const val CLIP_RATE = 44100

/** Mono 16-bit WAV files. */
object Wav {
    /** Writes a 44-byte header with sizes left at 0, for streaming: call [finish] when done. */
    fun startStream(file: File): RandomAccessFile {
        val f = RandomAccessFile(file, "rw")
        f.setLength(0)
        f.write(header(0, CLIP_RATE))
        return f
    }

    /** Fills in the sizes of a streamed file and closes it. */
    fun finish(f: RandomAccessFile) {
        val data = (f.length() - 44).toInt().coerceAtLeast(0)
        f.seek(0)
        f.write(header(data, CLIP_RATE))
        f.close()
    }

    fun write(file: File, samples: ShortArray, rate: Int = CLIP_RATE) {
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.outputStream().buffered().use { out ->
            out.write(header(samples.size * 2, rate))
            val buf = ByteBuffer.allocate(8192).order(ByteOrder.LITTLE_ENDIAN)
            for (s in samples) {
                if (!buf.hasRemaining()) { out.write(buf.array(), 0, buf.position()); buf.clear() }
                buf.putShort(s)
            }
            out.write(buf.array(), 0, buf.position())
        }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /** Reads the samples of a mono or stereo 16-bit WAV (stereo is mixed down). */
    fun read(file: File): ShortArray {
        DataInputStream(file.inputStream().buffered()).use { inp ->
            val head = ByteArray(12); inp.readFully(head)
            var channels = 1
            while (true) {
                val id = ByteArray(4); inp.readFully(id)
                val size = Integer.reverseBytes(inp.readInt())
                val name = String(id, Charsets.US_ASCII)
                if (name == "fmt ") {
                    val fmt = ByteArray(size); inp.readFully(fmt)
                    channels = ByteBuffer.wrap(fmt).order(ByteOrder.LITTLE_ENDIAN).getShort(2).toInt()
                } else if (name == "data") {
                    // A streamed file cut short (app killed mid-recording) still says 0: read to the end.
                    val bytes = if (size > 0) ByteArray(size).also { inp.readFully(it) } else inp.readBytes()
                    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val all = ShortArray(bb.remaining()).also { bb.get(it) }
                    return if (channels == 2) ShortArray(all.size / 2) { ((all[2 * it] + all[2 * it + 1]) / 2).toShort() } else all
                } else inp.skipBytes(size + (size and 1))
            }
        }
    }

    private fun header(dataBytes: Int, rate: Int): ByteArray =
        ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt(36 + dataBytes); put("WAVE".toByteArray())
            put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(1)
            putInt(rate); putInt(rate * 2); putShort(2); putShort(16)
            put("data".toByteArray()); putInt(dataBytes)
        }.array()
}

/**
 * Edits on a recording. Each returns a new array and leaves the input alone, so the editor can undo.
 * Ranges are sample indices [from, to).
 */
object ClipEdit {
    private const val JOIN = CLIP_RATE / 200 // 5 ms crossfade, so a cut doesn't click

    fun cut(s: ShortArray, from: Int, to: Int): ShortArray {
        val a = from.coerceIn(0, s.size); val b = to.coerceIn(a, s.size)
        val out = ShortArray(s.size - (b - a))
        s.copyInto(out, 0, 0, a)
        s.copyInto(out, a, b, s.size)
        // Blend what was before the cut into what now follows it.
        val n = min(JOIN, min(a, s.size - b))
        for (i in 0 until n) {
            val t = (i + 1f) / (n + 1)
            out[a + i] = (s[a - n + i] * (1 - t) + s[b + i] * t).toInt().toShort()
        }
        return out
    }

    fun keep(s: ShortArray, from: Int, to: Int): ShortArray {
        val a = from.coerceIn(0, s.size); val b = to.coerceIn(a, s.size)
        return fade(fade(s.copyOfRange(a, b), 0, min(JOIN, b - a), true), max(0, b - a - JOIN), b - a, false)
    }

    /** Silence with short fades at each end, so it doesn't click in and out. */
    fun silence(s: ShortArray, from: Int, to: Int): ShortArray = gain(s, from, to) { 0f }

    fun fade(s: ShortArray, from: Int, to: Int, fadeIn: Boolean): ShortArray {
        val len = (to - from).coerceAtLeast(1)
        val out = s.copyOf()
        for (i in from.coerceAtLeast(0) until to.coerceAtMost(s.size)) {
            val t = (i - from).toFloat() / len
            out[i] = (s[i] * (if (fadeIn) t else 1 - t)).toInt().toShort()
        }
        return out
    }

    /** Louder: the loudest sample in the range reaches about −1 dB. */
    fun normalize(s: ShortArray, from: Int, to: Int): ShortArray {
        var peak = 1
        for (i in from.coerceAtLeast(0) until to.coerceAtMost(s.size)) peak = max(peak, abs(s[i].toInt()))
        val g = 0.89f * Short.MAX_VALUE / peak
        return gain(s, from, to) { g }
    }

    /**
     * Keeps the violin's range: a gentle cut below [low] Hz (rumble, traffic, desk knocks, AC hum)
     * and above [high] Hz (hiss).
     */
    fun bandPass(s: ShortArray, from: Int, to: Int, low: Double = 170.0, high: Double = 8000.0): ShortArray {
        val a = from.coerceIn(0, s.size); val b = to.coerceIn(a, s.size)
        val x = FloatArray(b - a) { s[a + it].toFloat() }
        Biquad.highPass(low).run(x); Biquad.highPass(low).run(x) // twice for a steeper slope
        Biquad.lowPass(high).run(x)
        val out = s.copyOf()
        for (i in x.indices) out[a + i] = clamp(x[i])
        // Blend at the edges, where the filter starts from rest.
        return crossfadeEdges(s, out, a, b)
    }

    /** The background's average spectrum, from a stretch with only the unwanted sound in it. */
    fun noiseProfile(s: ShortArray, from: Int, to: Int): FloatArray {
        val a = from.coerceIn(0, s.size); val b = to.coerceIn(a, s.size)
        val prof = FloatArray(Spectral.N / 2 + 1)
        var frames = 0
        Spectral.frames(FloatArray(b - a) { s[a + it] / 32768f }) { re, im ->
            for (k in prof.indices) prof[k] += sqrt(re[k] * re[k] + im[k] * im[k])
            frames++
            null
        }
        if (frames > 0) for (k in prof.indices) prof[k] /= frames
        return prof
    }

    /**
     * Turns down whatever sounds like [profile] (a hum, a fan, hiss, room noise) across the range,
     * leaving louder sounds — the playing — as they are. [strength] 0..1.
     */
    fun reduceNoise(s: ShortArray, from: Int, to: Int, profile: FloatArray, strength: Float, progress: (Float) -> Unit = {}): ShortArray {
        val a = from.coerceIn(0, s.size); val b = to.coerceIn(a, s.size)
        val over = 1.5f + 2.5f * strength // how far above the noise a bin must be to pass untouched
        val floor = 0.25f - 0.2f * strength // how quiet the noise gets: never fully off, which sounds watery
        val prev = FloatArray(profile.size) { 1f }
        val total = ((b - a) / Spectral.HOP + 1).coerceAtLeast(1)
        var done = 0
        val y = Spectral.frames(FloatArray(b - a) { s[a + it] / 32768f }) { re, im ->
            for (k in profile.indices) {
                val mag = sqrt(re[k] * re[k] + im[k] * im[k])
                var g = if (mag <= 1e-9f) floor else ((mag - over * profile[k]) / mag).coerceIn(floor, 1f)
                // Smooth over time: let gain rise fast (notes start crisply) and fall slower (no warble).
                g = if (g > prev[k]) g else 0.55f * g + 0.45f * prev[k]
                prev[k] = g
                re[k] *= g; im[k] *= g
            }
            if (++done % 64 == 0) progress(done.toFloat() / total)
            Unit
        }!!
        val out = s.copyOf()
        for (i in 0 until b - a) out[a + i] = clamp(y[i] * 32768f)
        return out
    }

    private inline fun gain(s: ShortArray, from: Int, to: Int, g: (Int) -> Float): ShortArray {
        val a = from.coerceIn(0, s.size); val b = to.coerceIn(a, s.size)
        val out = s.copyOf()
        for (i in a until b) out[i] = clamp(s[i] * g(i))
        return crossfadeEdges(s, out, a, b)
    }

    /** Blends [JOIN] samples at each edge of [a, b) from the old sound into the new. */
    private fun crossfadeEdges(old: ShortArray, new: ShortArray, a: Int, b: Int): ShortArray {
        val n = min(JOIN, (b - a) / 2)
        for (i in 0 until n) {
            val t = (i + 1f) / (n + 1)
            new[a + i] = (old[a + i] * (1 - t) + new[a + i] * t).toInt().toShort()
            new[b - 1 - i] = (old[b - 1 - i] * (1 - t) + new[b - 1 - i] * t).toInt().toShort()
        }
        return new
    }

    private fun clamp(v: Float): Short = v.coerceIn(-32768f, 32767f).toInt().toShort()
}

/** RBJ biquad filters. */
private class Biquad(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float) {
    fun run(x: FloatArray) {
        var x1 = 0f; var x2 = 0f; var y1 = 0f; var y2 = 0f
        for (i in x.indices) {
            val x0 = x[i]
            val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x0; y2 = y1; y1 = y0
            x[i] = y0
        }
    }

    companion object {
        private fun make(hz: Double, high: Boolean): Biquad {
            val w = 2 * PI * hz / CLIP_RATE
            val alpha = sin(w) / (2 * 0.7071)
            val c = cos(w)
            val a0 = 1 + alpha
            val (b0, b1) = if (high) (1 + c) / 2 to -(1 + c) else (1 - c) / 2 to (1 - c)
            return Biquad((b0 / a0).toFloat(), (b1 / a0).toFloat(), (b0 / a0).toFloat(), (-2 * c / a0).toFloat(), ((1 - alpha) / a0).toFloat())
        }
        fun highPass(hz: Double) = make(hz, true)
        fun lowPass(hz: Double) = make(min(hz, CLIP_RATE * 0.45), false)
    }
}

/** Short-time Fourier transform: Hann windows at 75% overlap, which add back up to the original. */
internal object Spectral {
    const val N = 2048
    const val HOP = N / 4
    private val window = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / N)).toFloat() }
    private const val OLA = 1.5f // sum of window² at 75% overlap

    /**
     * Runs [each] on the spectrum (bins 0..N/2, editable) of every frame of [x]. When [each] returns
     * non-null, the edited spectra are put back together and the result returned; otherwise null.
     */
    fun <T> frames(x: FloatArray, each: (FloatArray, FloatArray) -> T?): FloatArray? {
        val padded = FloatArray(x.size + 2 * N)
        x.copyInto(padded, N)
        val out = FloatArray(padded.size)
        val re = FloatArray(N); val im = FloatArray(N)
        var synth = false
        var pos = 0
        while (pos + N <= padded.size) {
            for (i in 0 until N) { re[i] = padded[pos + i] * window[i]; im[i] = 0f }
            fft(re, im, false)
            if (each(re, im) != null) {
                synth = true
                // Keep the spectrum symmetric so the result is real.
                for (k in 1 until N / 2) { re[N - k] = re[k]; im[N - k] = -im[k] }
                fft(re, im, true)
                for (i in 0 until N) out[pos + i] += re[i] * window[i] / OLA
            }
            pos += HOP
        }
        return if (synth) out.copyOfRange(N, N + x.size) else null
    }

    /** In-place radix-2 FFT. The inverse is scaled by 1/N. */
    fun fft(re: FloatArray, im: FloatArray, inverse: Boolean) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = 2 * PI / len * (if (inverse) 1 else -1)
            val wr = cos(ang).toFloat(); val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f; var ci = 0f
                for (k in 0 until len / 2) {
                    val ar = re[i + k + len / 2] * cr - im[i + k + len / 2] * ci
                    val ai = re[i + k + len / 2] * ci + im[i + k + len / 2] * cr
                    re[i + k + len / 2] = re[i + k] - ar; im[i + k + len / 2] = im[i + k] - ai
                    re[i + k] += ar; im[i + k] += ai
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr; cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
        if (inverse) for (i in 0 until n) { re[i] /= n; im[i] /= n }
    }
}
