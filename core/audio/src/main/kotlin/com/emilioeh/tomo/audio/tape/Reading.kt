package com.emilioeh.tomo.audio.tape

import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.fx.Bend
import com.emilioeh.tomo.audio.fx.Glide
import kotlin.math.abs
import kotlin.math.floor

/**
 * Reads a recording from elsewhere than where the song is, while his finger is on the track. Bent, it plays short bits at another
 * speed, and each begins where the song is, so it stays on the beat. In a roll, the last drum begins again and again. One bit
 * fades into the next, and at the end into the song. Audio thread only.
 */
internal class Reading {
    /** In half steps. */
    val bend = Glide(0f, .025)

    /** Every so many beats, or 0. */
    var roll = 0f

    /** Whether it reads, or the recording plays by itself. */
    var on = false
        private set
    val wanted get() = bend.target != 0f || bend.now != 0f || roll > 0

    // What it read last.
    var left = 0f
        private set
    var right = 0f
        private set

    private var at = 0.0
    private var old = 0.0
    private var oldLeft = 0
    private var oldFull = 1
    private var untilNext = 0
    private var ratio = 1.0
    private var drumAt = -1.0
    private var turn = 0L
    private var rolled = false

    /** Before each piece. [position] is where the song is on the tape. */
    fun begin(take: Take, position: Double, frames: Int) {
        if (!on) {
            if (!wanted) return
            on = true
            at = position
            oldLeft = 0
            untilNext = BIT
            drumAt = -1.0
            rolled = false
        }
        for (i in 0 until frames) bend.next()
        ratio = Bend.ratio(bend.now)
        if (roll > 0) {
            if (drumAt < 0) {
                drumAt = lastDrum(take, position)
                turn = turnAt(take, position)
            }
        } else drumAt = -1.0
    }

    fun stop() {
        on = false
        bend.jump()
    }

    private fun turnAt(take: Take, position: Double) = floor(position / (roll * take.framesPerBeat) + 1e-6).toLong()

    fun read(take: Take, position: Double, step: Double) {
        if (drumAt >= 0) {
            val now = turnAt(take, position)
            if (now != turn) {
                turn = now
                rolled = true
                jump(drumAt, SHORT)
            }
        } else if (rolled) {
            rolled = false
            jump(position, FADE)
        } else if (--untilNext <= 0) {
            untilNext = BIT
            jump(position, FADE)
        }
        left = take.between(at, 0)
        right = take.between(at, 1)
        val pace = step * ratio
        if (oldLeft > 0) {
            val much = oldLeft / oldFull.toFloat()
            left += (take.between(old, 0) - left) * much
            right += (take.between(old, 1) - right) * much
            old = around(old + pace, take)
            oldLeft--
        } else if (!wanted && !rolled && near(at, position, take)) {
            // It reads just what the song plays anyway.
            on = false
        }
        at = around(at + pace, take)
    }

    private fun jump(to: Double, fade: Int) {
        old = at
        oldLeft = fade
        oldFull = fade
        at = to
    }

    private fun around(position: Double, take: Take) = if (position >= take.frames) position - take.frames else if (position < 0) position + take.frames else position

    private fun near(a: Double, b: Double, take: Take): Boolean = abs(a - b).let { minOf(it, take.frames - it) } < 1e-3

    /** Where the last drum before [position] begins: the newest place within a beat or so where it gets louder at once. */
    private fun lastDrum(take: Take, position: Double): Double {
        val blocks = (take.framesPerBeat * LOOK / BLOCK).toInt().coerceAtMost(take.frames / BLOCK - 1)
        val first = position.toInt() - blocks * BLOCK
        var found = -1
        var before = 1f
        for (block in 0 until blocks) {
            var most = 0f
            var i = 0
            while (i < BLOCK) {
                val frame = (first + block * BLOCK + i).mod(take.frames)
                most = maxOf(most, abs(take.at(frame, 0)), abs(take.at(frame, 1)))
                i += 4
            }
            if (block > 0 && most > .02f && most > before * 1.7f) found = first + block * BLOCK
            before = maxOf(most, before * .8f)
        }
        if (found == -1) found = (floor(position / take.framesPerBeat) * take.framesPerBeat).toInt()
        return (found - LEAD).mod(take.frames).toDouble()
    }

    private companion object {
        const val BIT = SAMPLE_RATE * 7 / 100
        const val FADE = SAMPLE_RATE / 60
        const val SHORT = SAMPLE_RATE / 300
        const val BLOCK = 128
        const val LEAD = 96
        const val LOOK = 1.25
    }
}
