package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.curve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sqrt

/** The piece from [start] to [end] of a recording, higher or lower by [pitchCents] and still as long as it was. */
class InLength internal constructor(internal val sound: Sound, internal val of: Sound, internal val start: Int, internal val end: Int, internal val pitchCents: Int)

/** Makes what [SampleEdits.keepsLength] needs, if anything. It takes a moment, so never on the main thread. Without memory for it, it stays like a tape. */
fun SampleEdits.withLength(): SampleEdits {
    if (!waitsForLength) return this
    val made = keepLength(sound, start, end, 2.0.pow(pitchCents / 1_200.0), cutsAtSounds(MOST_ATTACKS)) ?: return this
    return copy(inLength = InLength(made, sound, start, end, pitchCents))
}

/**
 * The sound is laid down in short overlapping grains, each read [pace] times as fast, and each from where it was in the
 * recording. A grain may begin a little earlier or later, so that its wave goes on where the one before it was: that is what
 * keeps it smooth (WSOLA; Verhelst and Roucos, 1993). Every new sound in it, as [attacks] says, begins exactly where it did and with a
 * grain of its own. So drums stay sharp and in time.
 */
private fun keepLength(sound: Sound, start: Int, end: Int, pace: Double, attacks: List<Int>): Sound? {
    val length = end - start
    val wide = sound.channels
    if (!hasRoom(length * wide * 4L)) return null
    val pcm = Sound.blank(length * wide) ?: return null
    val source = try { Source(sound, start, length) } catch (_: OutOfMemoryError) { return null }
    val made = Array(wide) { FloatArray(BLOCK) } // a ring, because only the last grains still change
    var written = 0

    fun writeUntil(frame: Int) {
        for (f in written until minOf(frame, length)) for (side in 0 until wide) {
            val at = f and MASK
            pcm.put(f * wide + side, round(made[side][at]).toInt().coerceIn(-32_768, 32_767).toShort())
            made[side][at] = 0f
        }
        written = maxOf(written, minOf(frame, length))
    }

    val edges = (listOf(0) + attacks.map { it - start }.filter { it in 1 until length } + length).distinct().sorted()
    for ((from, until) in edges.zipWithNext()) {
        // Low notes have long waves, and a short piece has no room for a long grain.
        val fits = ((until - from) / pace * .9).toInt()
        val hop = (HOP / sqrt(minOf(1.0, pace))).toInt().coerceAtMost(fits / 2).coerceAtLeast(SHORTEST_HOP)
        val reach = minOf(REACH, (until - from) / 4)
        val latest = maxOf(from.toDouble(), until - 2 * hop * pace)
        var out = from
        var at = from.toDouble()
        while (out < until) {
            val isFirst = out == from
            writeUntil(out)
            for (i in 0 until 2 * hop) {
                val f = out + i
                if (f >= minOf(length, until + OVER)) break
                var much = if (i < hop && !isFirst) rise(i, hop) else if (i < hop) minOf(1f, (i + 1f) / BEGIN) else 1 - rise(i - hop, hop)
                if (f >= until) much *= 1 - (f - until) / OVER.toFloat()
                for (side in 0 until wide) made[side][f and MASK] += much * source.at(at + i * pace, side)
            }
            out += hop
            // Where the wave would go on by itself, and the place near where the music is by now that is most like it.
            val goesOn = at + hop * pace
            at = source.like(goesOn, minOf(out.toDouble(), latest), reach, hop, pace, from.toDouble(), latest)
        }
    }
    writeUntil(length)
    return Sound(pcm, wide, length)
}

/** For [bytes] more, with plenty left for everything else. On a phone, sounds count as Tomo's own memory. */
private fun hasRoom(bytes: Long): Boolean {
    val all = Runtime.getRuntime()
    fun left() = all.maxMemory() - all.totalMemory() + all.freeMemory()
    if (left() > bytes + LEAVES) return true
    System.gc() // what he tried before may still lie around
    return left() > bytes + LEAVES
}

private fun rise(i: Int, hop: Int): Float = (.5 - .5 * cos(PI * (i + .5) / hop)).toFloat()

private class Source(sound: Sound, start: Int, private val length: Int) {
    private val wide = sound.channels
    private val pcm = ShortArray(length * wide).also { sound.pcm.duplicate().position(start * wide).get(it) }
    private fun one(frame: Int, side: Int): Float = if (frame < 0 || frame >= length) 0f else pcm[frame * wide + side].toFloat()

    fun at(position: Double, side: Int): Float {
        val whole = kotlin.math.floor(position).toInt()
        val t = (position - whole).toFloat()
        return if (t == 0f) one(whole, side) else curve(one(whole - 1, side), one(whole, side), one(whole + 1, side), one(whole + 2, side), t)
    }

    /** Both sides together, and only roughly between frames: enough to compare. */
    private fun mix(position: Double): Float {
        val frame = position.toInt()
        return if (wide == 1) one(frame, 0) else one(frame, 0) + one(frame, 1)
    }

    /** The place no further than [reach] from [near] where the next [hop] frames are most like those at [goesOn]. */
    fun like(goesOn: Double, near: Double, reach: Int, hop: Int, pace: Double, first: Double, last: Double): Double {
        val low = maxOf(first, near - reach)
        val high = minOf(last, near + reach)
        if (high <= low) return low
        if (goesOn in low..high) return goesOn // it never has to jump there
        val wanted = FloatArray(hop / ROUGH) { mix(goesOn + it * ROUGH * pace) }
        fun score(place: Double): Float {
            var both = 0f
            var own = 1f
            for (i in wanted.indices) {
                val v = mix(place + i * ROUGH * pace)
                both += v * wanted[i]
                own += v * v
            }
            return both / sqrt(own)
        }
        var best = low
        var most = Float.NEGATIVE_INFINITY
        fun look(place: Double) {
            // Of two that are as good, the one that is less out of place.
            val s = score(place).let { it - abs(it) * .02f * (abs(place - near) / reach).toFloat() }
            if (s > most) { most = s; best = place }
        }
        var place = low
        while (place <= high) { look(place); place += STEP }
        val around = best
        for (off in 1 - STEP until STEP) (around + off).let { if (it in low..high) look(it) }
        return best
    }
}

private const val HOP = SAMPLE_RATE * 30 / 1_000
private const val SHORTEST_HOP = SAMPLE_RATE * 5 / 1_000

/** How far a grain may move: more than half a wave of the lowest notes. */
private const val REACH = SAMPLE_RATE * 15 / 1_000
private const val STEP = 6
private const val ROUGH = 4
private const val BEGIN = 48

/** The sound before an attack rings on under it for so long. */
private const val OVER = 240
private const val LEAVES = 48L * 1024 * 1024
private const val BLOCK = 1 shl 13
private const val MASK = BLOCK - 1
private const val MOST_ATTACKS = 512
