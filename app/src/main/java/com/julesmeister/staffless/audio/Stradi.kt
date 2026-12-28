package com.julesmeister.staffless.audio

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** What a note model heard in a recording; the notes are drawn out of it again whenever the tuning changes. */
interface HeardSound {
    /** One melody line, at [CLIP_RATE]. */
    fun notes(tuning: NoteEvents.Tuning): List<HeardNote>
}

/**
 * Finds notes with STRAdi (Lee, Park & Nam, ISMIR 2026; Apache 2.0, github.com/seingreen/STRAdi, licence in
 * assets/stradi_LICENSE.txt): a model trained on solo violin, much heavier and slower than Basic Pitch.
 * Its offline version runs here through ONNX Runtime, on 20 s stretches of the recording.
 */
object Stradi {
    private const val MODEL = "stradi_violin.onnx"
    private const val RATE = 16000
    private const val HOP = 160
    /** Notes 54..111, the model's 58 keys. */
    private const val KEYS = 58
    private const val LOWEST_KEY = 54
    /** Frames per stretch, and the frames of context dropped at each of its inner ends. */
    private const val WINDOW = 2000
    private const val CONTEXT = 400
    private const val KEEP = WINDOW - 2 * CONTEXT
    /** Recordings up to this many frames are heard whole. */
    private const val WHOLE = 3000
    /** Its own frame is 10 ms; the tuning's lengths are in Basic Pitch frames. */
    private const val FRAME_MS = 1000f * HOP / RATE

    class StradiHeard internal constructor(
        private val onset: Array<FloatArray>,
        private val offset: Array<FloatArray>,
        private val frame: Array<FloatArray>,
        private val total: Int,
    ) : HeardSound {
        override fun notes(tuning: NoteEvents.Tuning): List<HeardNote> {
            // The tuning's defaults are Basic Pitch's (frame 0.3); STRAdi's own are 0.5 for all three.
            val events = decode(onset, offset, frame, tuning.onset, (tuning.frame + 0.2f).coerceIn(0.05f, 0.95f), 0.5f)
            val minFrames = (tuning.minFrames * NoteEvents.FRAME_MS / FRAME_MS).roundToInt()
            val line = NoteEvents.melody(events.filter { it.end - it.start >= minFrames }, tuning.copy(minFrames = minFrames))
            val per = CLIP_RATE.toLong() * HOP / RATE // 441 samples a frame
            return line.map {
                HeardNote((it.start * per).toInt().coerceIn(0, total), (it.end * per).toInt().coerceIn(0, total), it.midi)
            }.filter { it.end > it.start }
        }
    }

    /**
     * The model's own decoder (violin_transcription/decoding.py): a note starts at an onset peak and ends where
     * the frame probability falls away, or at an offset peak if that comes sooner and well into the note.
     * Times are in model frames.
     */
    fun decode(
        onset: Array<FloatArray>, offset: Array<FloatArray>, frame: Array<FloatArray>,
        onsetThreshold: Float = 0.5f, frameThreshold: Float = 0.5f, offsetThreshold: Float = 0.5f,
    ): List<NoteEvents.Event> {
        val n = frame.size
        val out = ArrayList<NoteEvents.Event>()
        fun peak(p: Array<FloatArray>, t: Int, k: Int, th: Float) =
            t in 1 until n - 1 && p[t][k] > th && p[t][k] > p[t - 1][k] && p[t][k] > p[t + 1][k]
        for (k in 0 until KEYS) {
            var begin = -1
            var gone = -1
            var off = -1
            fun emit(end: Int) {
                val e = max(end, begin + 1)
                var sum = 0f
                for (t in begin until min(e, n)) sum += frame[t][k]
                out += NoteEvents.Event(begin, e, LOWEST_KEY + k, sum / max(1, min(e, n) - begin))
                begin = -1; gone = -1; off = -1
            }
            for (t in 0 until n) {
                if (peak(onset, t, k, onsetThreshold)) {
                    if (begin >= 0) emit(max(t - 1, begin + 1))
                    begin = t
                }
                if (begin >= 0 && t > begin) {
                    if (frame[t][k] <= frameThreshold && gone < 0) gone = t
                    if (peak(offset, t, k, offsetThreshold) && off < 0) off = t
                    if (gone >= 0) {
                        emit(if (off >= 0 && off - begin > gone - off) off else gone)
                    } else if (t - begin >= 600 || t == n - 1) {
                        emit(t)
                    }
                }
            }
        }
        out.sortWith(compareBy({ it.start }, { it.midi }))
        return out
    }

    /** 44.1 kHz to 16 kHz: windowed sinc (Blackman), cut off just under 8 kHz. Scaled so the peak is 1. */
    fun resample(s: ShortArray, src: Int = CLIP_RATE, dst: Int = RATE): FloatArray {
        val n = (s.size.toLong() * dst / src).toInt()
        val fc = 0.94 * 0.5 * dst / src
        val reach = 16.0 * src / dst
        val out = FloatArray(n)
        var peak = 0f
        for (i in 0 until n) {
            val c = i.toDouble() * src / dst
            val lo = max(0, ceil(c - reach).toInt())
            val hi = min(s.size - 1, floor(c + reach).toInt())
            var acc = 0.0
            for (j in lo..hi) {
                val t = j - c
                val win = 0.42 + 0.5 * cos(PI * t / reach) + 0.08 * cos(2 * PI * t / reach)
                val x = 2 * fc * t
                val sinc = if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x)
                acc += s[j] / 32768.0 * 2 * fc * sinc * win
            }
            out[i] = acc.toFloat()
            peak = max(peak, abs(out[i]))
        }
        if (peak > 0f) for (i in out.indices) out[i] /= peak
        return out
    }

    /** Where the model sits on disk: ONNX Runtime reads it from a file, not from inside the app. */
    private fun modelFile(context: Context): File? = runCatching {
        val f = File(context.noBackupFilesDir, MODEL)
        val size = context.assets.openFd(MODEL).use { it.length }
        if (f.length() != size) {
            val tmp = File(f.path + ".part")
            context.assets.open(MODEL).use { i -> tmp.outputStream().use { i.copyTo(it, 1 shl 20) } }
            tmp.renameTo(f)
        }
        f
    }.getOrNull()

    /**
     * Runs the model over a recording at [CLIP_RATE]. Null if it can't run here or was stopped. [progress]
     * goes 0..1; [isActive] going false stops it, even in the middle of a stretch.
     */
    fun analyze(context: Context, s: ShortArray, isActive: () -> Boolean = { true }, progress: (Float) -> Unit = {}): StradiHeard? {
        val file = modelFile(context) ?: return null
        if (!isActive()) return null
        val env = OrtEnvironment.getEnvironment()
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(4)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val session = runCatching { env.createSession(file.path, options) }.getOrNull() ?: return null
        val run = OrtSession.RunOptions()
        // Stop means stop: a stretch can take many seconds, so a watcher ends it from outside.
        val done = java.util.concurrent.atomic.AtomicBoolean(false)
        val watcher = Thread {
            while (!done.get()) {
                if (!isActive()) { runCatching { run.setTerminate(true) }; return@Thread }
                Thread.sleep(100)
            }
        }.apply { isDaemon = true; start() }
        try {
            progress(0f)
            val audio = resample(s)
            if (!isActive()) return null
            val n = audio.size / HOP + 1
            val onset = arrayOfNulls<FloatArray>(n)
            val offset = arrayOfNulls<FloatArray>(n)
            val frame = arrayOfNulls<FloatArray>(n)
            // Stretches: (first frame heard, first frame kept, end of kept, samples heard).
            val plan = ArrayList<IntArray>()
            if (n <= WHOLE) plan += intArrayOf(0, 0, n, audio.size)
            else {
                var k = 0
                while (k * KEEP < n) {
                    val f0 = max(0, k * KEEP - CONTEXT)
                    val last = (k + 1) * KEEP + CONTEXT + KEEP > n
                    val a1 = if (last) audio.size else min(audio.size, (f0 + WINDOW) * HOP)
                    plan += intArrayOf(f0, k * KEEP, if (last) n else (k + 1) * KEEP, a1 - f0 * HOP)
                    if (last) break
                    k++
                }
            }
            for ((w, p) in plan.withIndex()) {
                val (f0, from, to, len) = p
                val buf = FloatBuffer.wrap(audio, f0 * HOP, len).slice()
                val result = OnnxTensor.createTensor(env, buf, longArrayOf(1, len.toLong())).use { input ->
                    runCatching { session.run(mapOf("audio" to input), run) }.getOrNull()
                } ?: return null
                result.use { r ->
                    @Suppress("UNCHECKED_CAST")
                    val outs = listOf("onset", "offset", "frame").map { (r.get(it).get().value as Array<Array<FloatArray>>)[0] }
                    for (t in from until to) {
                        val j = t - f0
                        val o = outs[0].getOrNull(j) ?: FloatArray(KEYS)
                        onset[t] = o; offset[t] = outs[1].getOrNull(j) ?: FloatArray(KEYS); frame[t] = outs[2].getOrNull(j) ?: FloatArray(KEYS)
                    }
                }
                progress((w + 1f) / plan.size)
                if (!isActive()) return null
            }
            fun fill(a: Array<FloatArray?>) = Array(n) { a[it] ?: FloatArray(KEYS) }
            return StradiHeard(fill(onset), fill(offset), fill(frame), s.size)
        } finally {
            done.set(true)
            run.close()
            session.close()
            options.close()
        }
    }
}
