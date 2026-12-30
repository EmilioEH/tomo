package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.round

/**
 * The note that a sound has, as a MIDI note with a fraction: 69.0 is the A at 440 Hz. Null when it has none, like a
 * clap, a word or several notes at once.
 *
 * This is the YIN method (de Cheveigne and Kawahara, 2002): a tone is the same again after one swing, so it looks for
 * the shortest shift that leaves almost no difference. Several looks at the loudest stretch have to agree. It takes a
 * moment, so call it on a thread that has time.
 */
fun Sound.findNote(start: Int = 0, end: Int = frames): Double? {
    val from = loudest(start, minOf(end, start + LOOK_IN))
    val notes = ArrayList<Double>()
    val window = FloatArray(SPAN + LONGEST + 2)
    for (look in 0 until LOOKS) {
        val at = from + look * HOP
        if (at + window.size * THIN > end) break
        for (i in window.indices) window[i] = thin(at + i * THIN)
        swing(window)?.let { notes += 69 + 12 * log2(SAMPLE_RATE / THIN / it / 440.0) }
    }
    if (notes.size < 3) return null
    notes.sort()
    val middle = notes[notes.size / 2]
    // Speech glides and noise jumps. A played note stays where it is, and the odd look that heard an octave is no matter.
    return middle.takeIf { notes.count { abs(it - middle) < .4 } >= maxOf(3, notes.size * 3 / 5) }
}

/**
 * How far to shift a sound that has [note] so that the C key plays a C, in cents. It never goes further than half an
 * octave, so the keys stay close to how the sound was recorded.
 */
fun tuneFor(note: Double): Int {
    val sharp = (note - HOME_NOTE).mod(12.0)
    return round((if (sharp > 6) 12 - sharp else -sharp) * 100).toInt()
}

/** What [note] is called, like "A" or "F sharp". */
fun noteWord(note: Double): String = NAMES[round(note).toInt().mod(12)]

private val NAMES = listOf("C", "C sharp", "D", "E flat", "E", "F", "F sharp", "G", "A flat", "A", "B flat", "B")

/** Looks at every second frame: 24 kHz is plenty for a note, and four times quicker. */
private const val THIN = 2
private const val LOOK_IN = SAMPLE_RATE * 3 / 2
private const val SPAN = 1_024
private const val LONGEST = 600 // 40 Hz, the low E of a bass
private const val SHORTEST = 12 // 2000 Hz
private const val HOP = SAMPLE_RATE / 50
private const val LOOKS = 12
private const val SAME = .15f

private fun Sound.thin(frame: Int): Float {
    fun one(f: Int): Float {
        if (f >= frames) return 0f
        var sum = 0
        for (c in 0 until channels) sum += pcm.get(f * channels + c)
        return sum / (32_768f * channels)
    }
    return (one(frame) + one(frame + 1)) / 2
}

/** Where the loudest stretch begins, a little after its loudest moment: a plucked string first has to settle. */
private fun Sound.loudest(start: Int, end: Int): Int {
    var best = start
    var most = -1.0
    for (at in start until end step HOP) {
        var sum = 0.0
        for (i in at until minOf(at + HOP * 2, end) step 8) sum += thin(i).toDouble().let { it * it }
        if (sum > most) {
            most = sum
            best = at
        }
    }
    val needs = (SPAN + LONGEST + 2) * THIN + HOP * 2
    return (best + HOP).coerceAtMost(maxOf(start, frames - needs))
}

/** How many samples one swing takes, or null when nothing repeats. */
private fun swing(s: FloatArray): Double? {
    var loud = 0f
    for (v in s) loud = maxOf(loud, abs(v))
    if (loud < .001f) return null
    val off = FloatArray(LONGEST + 1)
    off[0] = 1f
    var sum = 0f
    for (shift in 1..LONGEST) {
        var d = 0f
        for (i in 0 until SPAN) {
            val e = s[i] - s[i + shift]
            d += e * e
        }
        sum += d
        off[shift] = if (sum > 0) d * shift / sum else 1f
    }
    var shift = SHORTEST
    while (shift < LONGEST && off[shift] >= SAME) shift++
    if (shift >= LONGEST) return null
    while (shift + 1 < LONGEST && off[shift + 1] < off[shift]) shift++
    // The lowest point lies between samples: on a curve through the three around it.
    val a = off[shift - 1]
    val b = off[shift]
    val c = off[shift + 1]
    val bend = a - 2 * b + c
    return shift + if (bend > 1e-9f) ((a - c) / (2 * bend)).toDouble().coerceIn(-.5, .5) else 0.0
}
