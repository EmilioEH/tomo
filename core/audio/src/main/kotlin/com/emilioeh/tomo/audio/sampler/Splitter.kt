package com.emilioeh.tomo.audio.sampler

import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** No piece is shorter than this, in frames. */
const val SHORTEST_PIECE = SAMPLE_RATE / 20

/** Where each sound in it begins, after the first one. At most [most] of them, and then the clearest ones. */
fun SampleEdits.cutsAtSounds(most: Int): List<Int> {
    val hops = (end - start) / HOP
    if (hops < 4 || most <= 0) return emptyList()
    val loud = FloatArray(hops) { decibels(start + it * HOP) }
    val top = loud.max()
    if (top < SILENCE) return emptyList()
    class Begin(val hop: Int, val clear: Float)
    val found = mutableListOf<Begin>()
    var hop = 1
    while (hop < hops) {
        // How much louder it got against the softest moment just before.
        val before = (maxOf(0, hop - LOOK_BACK) until hop).minOf { maxOf(loud[it], top - DEEP) }
        val rise = loud[hop] - before
        if (rise < RISE || loud[hop] < top - TOO_SOFT) {
            hop++
            continue
        }
        // It still grows, so its strength is what it grows to.
        var peak = hop
        while (peak + 1 < hops && peak - hop < GROWS && loud[peak + 1] > loud[peak]) peak++
        val softest = (maxOf(0, hop - LOOK_BACK) until hop).minByOrNull { loud[it] } ?: hop
        // The last soft moment, not the first one, so that nothing of the sound before is taken along.
        val begin = (hop - 1 downTo softest).firstOrNull { loud[it] <= maxOf(loud[softest], top - DEEP) + 3f } ?: softest
        // The first sound needs no cut before it.
        val isNew = loud.over(begin + 1, maxOf(peak, begin + WAVE).coerceAtMost(hops - 1)) - loud.over(maxOf(0, begin - WAVE + 1), begin) > SWELLS
        if (isNew && (0..begin).any { loud[it] > top - TOO_SOFT }) found += Begin(begin + 1, loud[peak] - before)
        hop = peak + REST
    }
    val cuts = found.map { it.clear to restNear(start + it.hop * HOP, HOP) }.filter { it.second - start >= SHORTEST_PIECE && end - it.second >= SHORTEST_PIECE }
    return apart(cuts.sortedByDescending { it.first }.map { it.second }, most)
}

/** [pieces] of the same length, for something with a steady beat. */
fun SampleEdits.evenCuts(pieces: Int): List<Int> {
    val fits = pieces.coerceAtMost((end - start) / SHORTEST_PIECE)
    // Hardly moved, or the beat would stumble.
    return (1 until fits).map { restNear(start + ((end - start).toLong() * it / fits).toInt(), SAMPLE_RATE / 1_000) }
}

/** The nearest frame to [frame] where the wave crosses its middle, no further away than [reach]. */
fun SampleEdits.restNear(frame: Int, reach: Int): Int {
    fun at(f: Int): Int = sound.pcm.get(f * sound.channels).toInt()
    for (away in 0..reach) for (f in if (away == 0) intArrayOf(frame) else intArrayOf(frame - away, frame + away)) {
        if (f <= start || f >= end) continue
        val now = at(f)
        if (now == 0 || (now > 0) != (at(f - 1) > 0)) return f
    }
    return frame.coerceIn(start, end)
}

/** Each piece on its own, still played the way the whole sound is. All of them share the one recording. */
fun SampleEdits.pieces(cuts: List<Int>): List<SampleEdits> {
    val edges = listOf(start) + cuts.filter { it > start && it < end }.sorted().distinct() + end
    return edges.zipWithNext { from, until -> copy(start = from, end = until) }
}

private fun apart(byImportance: List<Int>, most: Int): List<Int> {
    val kept = mutableListOf<Int>()
    for (cut in byImportance) if (kept.size < most && kept.all { abs(it - cut) >= SHORTEST_PIECE }) kept += cut
    return kept.sorted()
}

private fun SampleEdits.decibels(from: Int): Float {
    val wide = sound.channels
    var sum = 0.0
    val until = minOf(from + HOP, end)
    for (i in from * wide until until * wide) sound.pcm.get(i).toDouble().let { sum += it * it }
    return (20 * log10(sqrt(sum / ((until - from) * wide)) / 32_768 + 1e-6)).toFloat()
}

/** How loud it is from hop [from] to hop [to], all together. */
private fun FloatArray.over(from: Int, to: Int): Float = 10 * log10((from..to).sumOf { 10.0.pow(this[it] / 10.0) } / (to - from + 1)).toFloat()

private const val HOP = SAMPLE_RATE / 200 // 5 ms
private const val LOOK_BACK = 14
private const val GROWS = 12
private const val REST = 12
private const val RISE = 8f

/** The wave of a low note is longer than a hop, so within one wave it also gets louder and softer. A new sound is louder for longer than that. */
private const val WAVE = 5
private const val SWELLS = 3f
private const val TOO_SOFT = 30f
private const val DEEP = 40f
private const val SILENCE = -60f
