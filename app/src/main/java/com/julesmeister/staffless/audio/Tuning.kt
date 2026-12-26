package com.julesmeister.staffless.audio

import kotlin.math.abs
import kotlin.math.log2

/** Which part of the violin to turn. */
enum class Adjust { IN_TUNE, FINE_TUNER, PEG, WRONG_STRING }

/** How far [hz] is from the open [string], in cents (+ is sharp), and what to turn to fix it. */
data class Advice(val string: Char, val cents: Double, val adjust: Adjust) {
    val low: Boolean get() = cents < 0
}

object Tuning {
    /** Within this many cents is in tune. Most ears can't tell 5 cents apart. */
    const val IN_TUNE = 5.0
    /** Up to this many cents, a fine tuner's small range is enough; past it, use the peg. */
    const val FINE_RANGE = 25.0
    /** Further off than this (about three and a half semitones) is probably another string. */
    const val OTHER_STRING = 350.0

    fun centsFrom(hz: Double, string: Char): Double = 1200 * log2(hz / Pitch.hz(Pitch.openStrings.getValue(string)))

    /** With [chosen] null, measures against whichever open string is nearest. */
    fun advise(hz: Double, chosen: Char?): Advice {
        val string = chosen ?: Pitch.openStrings.keys.minBy { abs(centsFrom(hz, it)) }
        val c = centsFrom(hz, string)
        val adjust = when {
            abs(c) <= IN_TUNE -> Adjust.IN_TUNE
            abs(c) <= FINE_RANGE -> Adjust.FINE_TUNER
            chosen != null && abs(c) > OTHER_STRING -> Adjust.WRONG_STRING
            else -> Adjust.PEG
        }
        return Advice(string, c, adjust)
    }
}
