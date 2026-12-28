package com.julesmeister.staffless

import com.julesmeister.staffless.audio.CLIP_RATE
import com.julesmeister.staffless.audio.ClipEdit
import com.julesmeister.staffless.audio.Wav
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class ClipTest {
    private fun tone(hz: Double, secs: Double, amp: Double = 8000.0) =
        ShortArray((secs * CLIP_RATE).toInt()) { (amp * sin(2 * PI * hz * it / CLIP_RATE)).toInt().toShort() }

    private fun rms(s: ShortArray, from: Int = 0, to: Int = s.size): Double {
        var e = 0.0
        for (i in from until to) e += s[i].toDouble() * s[i]
        return sqrt(e / (to - from))
    }

    @Test fun wavRoundTrip() {
        val f = File.createTempFile("clip", ".wav")
        val s = tone(440.0, 0.5)
        Wav.write(f, s)
        assertArrayEquals(s, Wav.read(f))
        assertEquals(44L + s.size * 2, f.length())
    }

    @Test fun streamedWavReadsBackEvenIfNeverFinished() {
        val f = File.createTempFile("clip", ".wav")
        val raf = Wav.startStream(f)
        raf.write(byteArrayOf(1, 0, 2, 0, 3, 0))
        raf.close() // killed before finish()
        assertArrayEquals(shortArrayOf(1, 2, 3), Wav.read(f))
    }

    @Test fun cutShortensAndKeepsTheRest() {
        val s = ShortArray(1000) { it.toShort() }
        val out = ClipEdit.cut(s, 400, 600)
        assertEquals(800, out.size)
        assertEquals(10.toShort(), out[10])
        assertEquals(999.toShort(), out[799])
    }

    @Test fun keepAndSilence() {
        val s = tone(440.0, 1.0)
        assertEquals(CLIP_RATE / 2, ClipEdit.keep(s, 0, CLIP_RATE / 2).size)
        val quiet = ClipEdit.silence(s, 10000, 30000)
        assertEquals(0.0, rms(quiet, 11000, 29000), 0.0)
        assertTrue(rms(quiet, 0, 9000) > 5000)
    }

    @Test fun bandPassRemovesRumbleKeepsTheViolin() {
        val rumble = tone(50.0, 1.0)
        val a4 = tone(440.0, 1.0)
        val r = ClipEdit.bandPass(rumble, 0, rumble.size)
        val v = ClipEdit.bandPass(a4, 0, a4.size)
        assertTrue("rumble ${rms(r, 4410, 40000)}", rms(r, 4410, 40000) < rms(rumble) * 0.15)
        assertTrue("violin ${rms(v, 4410, 40000)}", rms(v, 4410, 40000) > rms(a4) * 0.85)
    }

    @Test fun normalizeReachesNearFullScale() {
        val s = tone(440.0, 0.2, 1000.0)
        val n = ClipEdit.normalize(s, 0, s.size)
        val peak = n.maxOf { abs(it.toInt()) }
        assertTrue("$peak", peak in 28000..30000)
    }

    @Test fun noiseReductionLowersHissKeepsTheNote() {
        val rnd = Random(1)
        val hiss = { n: Int -> ShortArray(n) { (rnd.nextGaussian() * 600).toInt().toShort() } }
        // One second of hiss alone, then the note over the same hiss.
        val noiseOnly = hiss(CLIP_RATE)
        val note = tone(440.0, 1.0)
        val noisy = hiss(CLIP_RATE)
        val both = ShortArray(CLIP_RATE) { (note[it] + noisy[it]).toShort() }
        val clip = noiseOnly + both
        val profile = ClipEdit.noiseProfile(clip, 0, CLIP_RATE)
        val out = ClipEdit.reduceNoise(clip, 0, clip.size, profile, 0.6f)
        assertEquals(clip.size, out.size)
        assertTrue("hiss ${rms(out, 5000, 40000)}", rms(out, 5000, 40000) < rms(clip, 5000, 40000) * 0.4)
        // The note keeps most of its level.
        assertTrue("note ${rms(out, CLIP_RATE + 5000, CLIP_RATE + 40000)}", rms(out, CLIP_RATE + 5000, CLIP_RATE + 40000) > rms(note) * 0.8)
    }

    @Test fun noiseReductionWithNoNoiseLeavesSoundAlone() {
        val s = tone(440.0, 0.5)
        val out = ClipEdit.reduceNoise(s, 0, s.size, FloatArray(1025), 1f)
        var maxDiff = 0
        for (i in 100 until s.size - 100) maxDiff = maxOf(maxDiff, abs(out[i] - s[i]))
        assertTrue("$maxDiff", maxDiff < 20)
    }
}
