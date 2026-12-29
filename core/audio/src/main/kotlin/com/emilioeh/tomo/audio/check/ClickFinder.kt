package com.emilioeh.tomo.audio.check

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Finds where sounds start in [samples] (one channel, -1..1) and gives their frames, oldest first.
 *
 * A start is a jump well above the background, after 20 ms of quiet or at least three times louder than those 20 ms.
 * Use a high [highPassHz] for clicks heard by the phone's mic, so room rumble does not count.
 */
fun findOnsets(
    samples: FloatArray,
    sampleRate: Int,
    highPassHz: Double = 100.0,
    minGapMs: Int = 150,
): List<Int> {
    val hop = sampleRate / 2_000 // 0.5 ms
    val hops = samples.size / hop
    if (hops <= LOOK_BACK_HOPS) return emptyList()

    val filtered = highPass(samples, sampleRate, highPassHz)
    val level = FloatArray(hops) { h ->
        var sum = 0.0
        for (i in h * hop until (h + 1) * hop) sum += filtered[i].toDouble() * filtered[i]
        sqrt(sum / hop).toFloat()
    }
    // The quietest fifth is background even when long notes fill most of the recording.
    val background = level.sortedArray()[hops / 5]
    val threshold = max(background * 5f, SILENCE)

    val found = mutableListOf<Int>()
    var nextAllowed = 0
    for (h in LOOK_BACK_HOPS until hops) {
        if (level[h] < threshold || h * hop < nextAllowed) continue
        var before = 0f
        for (p in h - LOOK_BACK_HOPS until h) before = max(before, level[p])
        if (before >= threshold && level[h] < before * 3) continue
        val start = firstLoudSample(filtered, from = (h - 1) * hop, until = (h + 1) * hop, threshold) ?: (h * hop)
        found += start
        nextAllowed = start + minGapMs * sampleRate / 1_000
    }
    return found
}

/** How long a sound took to come back. [spreadMs] is the gap between the shortest and longest that agree. [missed] counts from 1. */
data class DelayResult(val medianMs: Double, val spreadMs: Double, val heard: Int, val sent: Int, val missed: List<Int>)

/**
 * Compares when sounds were sent with when they were heard, both on the phone's clock.
 * Gives null unless at least half came back after the same delay, give or take 5 ms.
 * The delay may be below zero, because a "sent" time can itself be Android's guess.
 */
fun measureDelay(sentNanos: List<Long>, heardNanos: List<Long>, possibleMs: IntRange = 0..400): DelayResult? {
    // Every pairing that could be true. Real echoes pile up at one delay; coughs land anywhere.
    val possible = sentNanos.flatMapIndexed { index, sent ->
        heardNanos.map { index to (it - sent) / 1e6 }.filter { it.second >= possibleMs.first && it.second <= possibleMs.last }
    }.sortedBy { it.second }

    val best = possible.indices
        .map { from -> possible.drop(from).takeWhile { it.second - possible[from].second <= AGREE_MS }.distinctBy { it.first } }
        .maxByOrNull { it.size }
        ?: return null
    if (best.size * 2 < sentNanos.size) return null

    val delays = best.map { it.second }.sorted()
    return DelayResult(
        medianMs = (delays[(delays.size - 1) / 2] + delays[delays.size / 2]) / 2,
        spreadMs = delays.last() - delays.first(),
        heard = delays.size,
        sent = sentNanos.size,
        missed = sentNanos.indices.minus(best.map { it.first }.toSet()).map { it + 1 },
    )
}

private const val LOOK_BACK_HOPS = 40
private const val SILENCE = 0.0005f // -66 dBFS
private const val AGREE_MS = 10.0

private fun firstLoudSample(samples: FloatArray, from: Int, until: Int, threshold: Float): Int? =
    (from until until).firstOrNull { abs(samples[it]) >= threshold }

/** Two gentle one-pole stages. The first sample is taken as the resting level, so an offset is not a jump. */
private fun highPass(samples: FloatArray, sampleRate: Int, hz: Double): FloatArray {
    val keep = exp(-2 * PI * hz / sampleRate)
    var current = samples
    repeat(2) {
        val input = current
        var previous = input[0].toDouble()
        var out = 0.0
        current = FloatArray(input.size) { i ->
            out = keep * (out + input[i] - previous)
            previous = input[i].toDouble()
            out.toFloat()
        }
    }
    return current
}
