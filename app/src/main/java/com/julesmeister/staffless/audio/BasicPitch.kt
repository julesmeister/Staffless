package com.julesmeister.staffless.audio

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.channels.FileChannel

/**
 * Finds the notes in a recording with Spotify's Basic Pitch model (Apache 2.0, github.com/spotify/basic-pitch,
 * licence in assets/basic_pitch_LICENSE.txt). It listens the way a trained ear does, so echo, a backing
 * track or a scratchy bow don't break notes up the way a tuner's pitch reading does.
 */
object BasicPitch {
    private const val MODEL = "basic_pitch.tflite"
    private const val RATE = 22050
    private const val HOP = 256
    /** The model hears 2 s at a time: 43,844 samples, 172 frames. */
    private const val WINDOW = 43844
    private const val WINDOW_FRAMES = 172
    /** Windows overlap by 30 frames; half of that is dropped from each side of every window. */
    private const val OVERLAP = 30
    private const val TRIM = OVERLAP / 2
    private const val STEP = WINDOW - OVERLAP * HOP
    private const val PAD = OVERLAP * HOP / 2

    /**
     * What the model heard in a recording. Running the model is the slow part, so this is kept and the notes
     * are drawn out of it again, quickly, whenever the [NoteEvents.Tuning] changes.
     */
    class Heard internal constructor(
        private val frames: Array<FloatArray>,
        private val onsets: Array<FloatArray>,
        private val total: Int,
    ) : HeardSound {
        /** One melody line, at [CLIP_RATE]. */
        override fun notes(tuning: NoteEvents.Tuning): List<HeardNote> {
            val events = NoteEvents.melody(NoteEvents.polyphonic(frames, onsets, tuning), tuning)
            val keep = WINDOW_FRAMES - OVERLAP
            // Frame u of window w starts at sample (u + TRIM) * HOP of that window, in the padded audio.
            fun sampleOf(u: Int): Int {
                val at = (u / keep) * STEP + (u % keep + TRIM) * HOP - PAD
                return (at.toLong() * CLIP_RATE / RATE).toInt().coerceIn(0, total)
            }
            return events.map { HeardNote(sampleOf(it.start), sampleOf(it.end), it.midi) }.filter { it.end > it.start }
        }
    }

    /** Runs the model over a recording at [CLIP_RATE]. Null if it can't run here; empty if cancelled. */
    fun analyze(context: Context, s: ShortArray, isActive: () -> Boolean = { true }, progress: (Float) -> Unit = {}): Heard? {
        val model = runCatching {
            context.assets.openFd(MODEL).use { fd ->
                FileInputStream(fd.fileDescriptor).channel.use { ch ->
                    ch.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
                }
            }
        }.getOrNull() ?: return null
        val interpreter = runCatching { Interpreter(model, Interpreter.Options().setNumThreads(4)) }.getOrNull() ?: return null
        interpreter.use { tf ->
            // Which output is which, by name, as basic-pitch reads them.
            var noteOut = -1
            var onsetOut = -1
            for (i in 0 until tf.outputTensorCount) when (tf.getOutputTensor(i).name()) {
                "StatefulPartitionedCall:1" -> noteOut = i
                "StatefulPartitionedCall:2" -> onsetOut = i
            }
            if (noteOut < 0 || onsetOut < 0) return null

            val audio = NoteEvents.downsample(s)
            val padded = FloatArray(PAD + audio.size).also { audio.copyInto(it, PAD) }
            val windows = (padded.size + STEP - 1) / STEP
            val keep = WINDOW_FRAMES - OVERLAP
            val frames = ArrayList<FloatArray>(windows * keep)
            val onsets = ArrayList<FloatArray>(windows * keep)
            val input = Array(1) { Array(WINDOW) { FloatArray(1) } }
            val outputs = HashMap<Int, Any>()
            for (tensor in 0 until tf.outputTensorCount) {
                val shape = tf.getOutputTensor(tensor).shape()
                outputs[tensor] = Array(shape[0]) { Array(shape[1]) { FloatArray(shape[2]) } }
            }
            for (w in 0 until windows) {
                if (!isActive()) return Heard(emptyArray(), emptyArray(), s.size)
                val from = w * STEP
                for (i in 0 until WINDOW) input[0][i][0] = if (from + i < padded.size) padded[from + i] else 0f
                tf.runForMultipleInputsOutputs(arrayOf<Any>(input), outputs)
                @Suppress("UNCHECKED_CAST")
                val note = (outputs[noteOut] as Array<Array<FloatArray>>)[0]
                @Suppress("UNCHECKED_CAST")
                val onset = (outputs[onsetOut] as Array<Array<FloatArray>>)[0]
                for (j in TRIM until WINDOW_FRAMES - TRIM) {
                    frames += note[j].copyOf()
                    onsets += onset[j].copyOf()
                }
                progress((w + 1f) / windows)
            }
            return Heard(frames.toTypedArray(), onsets.toTypedArray(), s.size)
        }
    }
}
