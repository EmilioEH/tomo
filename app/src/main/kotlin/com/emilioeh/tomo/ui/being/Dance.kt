package com.emilioeh.tomo.ui.being

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.emilioeh.tomo.audio.HeardLevels
import com.emilioeh.tomo.audio.HeardLevels.Companion.HIGH
import com.emilioeh.tomo.audio.HeardLevels.Companion.LOW
import com.emilioeh.tomo.audio.HeardLevels.Companion.MIDDLE
import com.emilioeh.tomo.audio.HeardLevels.Companion.RANGES
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max

/**
 * Tomo's ears. It hears every track by itself at the moment he hears it, and says how much there is of what: drums, bass,
 * chords and a tune. All of that rises and falls slowly, over about a bar, and only tells [Sway] how big and how deep to go.
 * No single hit ever moves Tomo. It never touches Tomo's colors either. Main thread only.
 */
class Dance(private val being: Being) {
    /** One range of one sound: how loud it is, and whether something just began in it. */
    private class Ear {
        var loud = 0f
            private set
        private var before = 0f
        private var rested = 1f

        /** Gives how strongly something begins now, or 0. */
        fun hear(level: Float, seconds: Float): Float {
            rested += seconds
            val now = loudness(level)
            // Goes along at once when it gets softer and slowly when it gets louder, so a new note stands out.
            val rise = now - before
            before = if (rise < 0) before + rise * (1 - exp(-seconds * 16)) else before + rise * (1 - exp(-seconds * 26))
            loud = now
            if (rise < NEW || now < SOFTEST || rested < SOONEST) return 0f
            rested = 0f
            return (now * (.55f + rise)).coerceAtMost(1f)
        }
    }

    /** Goes through what was measured, in its own time. */
    private class Listening(val sounds: Int) {
        val ears = Array(sounds * RANGES) { Ear() }
        val levels = FloatArray(sounds * RANGES)
        var at = -1L
        var last = 0L
    }

    private val tracks = Listening(HeardLevels.NO_TRACK + 1)
    private val fm1 = Listening(1)

    /** How much there is of one kind of sound. It remembers the last hit for a while, so that a beat does not make it flutter. */
    private class Amount {
        private var last = 0f
        var now = 0f
            private set

        fun hear(loud: Float) { last = max(last, loud) }

        fun step(seconds: Float): Float {
            now += (last - now) * (1 - exp(-seconds * 1.8f))
            last *= exp(-seconds)
            return now
        }
    }

    private val drums = Amount()
    private val bass = Amount()
    private val chords = Amount()
    private val tune = Amount()
    private val all = Amount()
    private var loudest = 0f
    private var quietFor = 60f

    /** There is music, or was a moment ago. */
    var hears by mutableStateOf(false)
        private set

    /** Hears everything that reaches his ears until [now]. [kind] says what each track is. */
    fun listen(from: HeardLevels, fromFm1: HeardLevels, now: Long, kind: (track: Int) -> GroovePart?) {
        go(tracks, from, now, kind)
        go(fm1, fromFm1, now, NOTHING_KNOWN)
    }

    private inline fun go(one: Listening, from: HeardLevels, now: Long, kind: (Int) -> GroovePart?) {
        if (one.at < from.oldest || one.at > from.written) one.at = from.oldest
        while (true) {
            val time = from.heardAt(one.at) ?: return
            // A time far ahead can only be wrong.
            if (time > now && time - now < FAR) return
            if (!from.copy(one.at, one.levels)) return
            one.at++
            val seconds = ((time - one.last) / 1e9f).coerceIn(.002f, .1f)
            one.last = time
            // Nobody looked for a while, so what was then is no news.
            if (now - time > OLD) continue
            for (sound in 0 until one.sounds) hear(one, sound, kind(sound), seconds)
        }
    }

    private fun hear(one: Listening, sound: Int, kind: GroovePart?, seconds: Float) {
        val i = sound * RANGES
        val low = one.ears[i + LOW].hear(one.levels[i + LOW], seconds)
        val middle = one.ears[i + MIDDLE].hear(one.levels[i + MIDDLE], seconds)
        val high = one.ears[i + HIGH].hear(one.levels[i + HIGH] * BRIGHT, seconds)
        val lows = one.ears[i + LOW].loud
        val middles = one.ears[i + MIDDLE].loud
        val highs = one.ears[i + HIGH].loud
        val whole = max(max(lows, middles), highs)
        all.hear(whole)
        loudest = max(loudest, whole)
        val begins = max(low, max(middle, high) * .5f)
        if (begins > 0) being.sway.hear(begins)
        when (kind) {
            GroovePart.DRUMS -> drums.hear(whole)
            GroovePart.BASS -> bass.hear(max(lows, middles * .8f))
            GroovePart.RHYTHM -> chords.hear(whole)
            GroovePart.LEAD -> tune.hear(whole)
            // His own sounds, the FM-1 and what he kept can be anything, so there it goes by how low or high it is.
            else -> {
                drums.hear(highs * .6f)
                bass.hear(lows * .7f)
                chords.hear(middles * .6f)
                tune.hear(middles * .5f)
            }
        }
    }

    /** The FM-1 plays this, and Tomo only knows because it sent it. */
    fun told(kind: GroovePart, low: Boolean, much: Float = .7f) {
        all.hear(much)
        loudest = max(loudest, much)
        being.sway.hear(if (low || kind != GroovePart.DRUMS) much else much * .5f)
        when (kind) {
            GroovePart.DRUMS -> drums
            GroovePart.BASS -> bass
            GroovePart.RHYTHM -> chords
            else -> tune
        }.hear(much)
    }

    /** Once for every picture, after [listen]. */
    fun step(seconds: Float) {
        being.drums = drums.step(seconds)
        being.bass = bass.step(seconds)
        being.chords = chords.step(seconds)
        being.tune = tune.step(seconds)
        being.loud = all.step(seconds)
        quietFor = if (loudest > HEARABLE) 0f else quietFor + seconds
        hears = quietFor < LINGERS
        loudest = 0f
    }

    companion object {
        /** How loud it sounds from 0 to 1, for a level where 1 is all there is. The ear hears steps, not amounts. */
        internal fun loudness(level: Float): Float = if (level < 1e-4f) 0f else ((20 * log10(level) + QUIET) / (QUIET - LOUD)).coerceIn(0f, 1f)
        private const val QUIET = 50f
        private const val LOUD = 14f

        private const val NEW = .16f
        private const val SOFTEST = .12f
        private const val SOONEST = .075f
        private const val HEARABLE = .08f
        private const val LINGERS = 3f

        /** High sounds carry little, and still they are heard well. */
        private const val BRIGHT = 2.2f
        private const val OLD = 150_000_000L
        private const val FAR = 2_000_000_000L
        private val NOTHING_KNOWN = { _: Int -> null }
    }
}
