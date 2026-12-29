package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.abs

/**
 * Puts one new loop on tape. It hears a little before bar 1 as well: a first note played early goes to the end of the
 * loop, where it leads into the beginning, and either way the seam is faded over so that it does not click.
 */
internal class Recording {
    @Volatile var track = -1
    @Volatile var take: Take? = null

    /** On the transport's count. */
    @Volatile var startBeat = 0.0
    @Volatile var endBeat = 0.0
    val active get() = track >= 0
    val endFrame: Int get() = take?.let { minOf(it.frames, ((endBeat - startBeat) * it.framesPerBeat).toInt()) } ?: 0

    /** Set once the write position has passed bar 1. */
    @Volatile var started = false
        private set
    private var reached = 0
    private val before = FloatArray(BEFORE * 2)

    /** How long before the end the early sound takes over. */
    private var overlap = Take.FADE

    fun arm(track: Int, startBeat: Double, beats: Int) {
        this.track = track
        this.startBeat = startBeat
        endBeat = startBeat + beats
        take = null
        started = false
        reached = 0
        before.fill(0f)
    }

    fun clear() {
        track = -1
        take = null
    }

    /** [frame] counts from bar 1 on the take's own scale and may be below zero. */
    fun put(frame: Long, left: Float, right: Float) {
        if (frame < 0) {
            if (frame >= -BEFORE) {
                val at = (frame + BEFORE).toInt() * 2
                before[at] = left
                before[at + 1] = right
            }
            return
        }
        val take = take ?: return
        if (!started) {
            started = true
            overlap = findOverlap()
        }
        val end = endFrame
        if (frame >= end) return
        val at = frame.toInt()
        val fromEnd = end - at
        // A take that ended early has silence after it, so there is no beginning to lead into.
        val overlap = if (end == take.frames) overlap else Take.FADE
        val loud = if (fromEnd > overlap) 1f else (1 - (overlap - fromEnd + 1f) / Take.FADE).coerceAtLeast(0f)
        if (loud > 0) take.add(at, left * loud, right * loud)
        reached = at + 1
    }

    /** All of it is on tape. [early] means that it broke off just now. */
    fun finish(early: Boolean) {
        val take = take ?: return
        if (early) take.fadeBefore(minOf(reached, take.frames))
        val room = minOf(overlap, take.frames)
        for (i in 0 until room) {
            val loud = minOf(1f, (i + 1f) / Take.FADE)
            val at = (BEFORE - room + i) * 2
            take.add(take.frames - room + i, before[at] * loud, before[at + 1] * loud)
        }
    }

    /** From just before the first early note, or only a short fade when there is none. */
    private fun findOverlap(): Int {
        var usual = 0.004f
        for (step in 0 until BEFORE / HOP) {
            var loud = 0f
            for (i in step * HOP until (step + 1) * HOP) loud = maxOf(loud, abs(before[i * 2]), abs(before[i * 2 + 1]))
            if (step >= 3 && loud > usual * 3) return (BEFORE - (step - 1) * HOP + Take.FADE).coerceAtMost(BEFORE)
            usual = maxOf(0.004f, usual * 0.7f, loud)
        }
        return Take.FADE
    }

    companion object {
        /** 150 ms. */
        const val BEFORE = SAMPLE_RATE * 3 / 20
        private const val HOP = 120
    }
}
