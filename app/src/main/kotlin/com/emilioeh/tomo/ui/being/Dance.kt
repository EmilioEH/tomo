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
 * Tomo's ears. It hears every track by itself at the moment he hears it, and turns that into Tomo's moves: drums make it
 * jump, bass makes it swell, chords pull the two together, and a tune leans them over. How loud each is says how much.
 * It never touches Tomo's colors. Main thread only.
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

    // What each kind of sound asks for right now.
    private var bass = 0f
    private var chords = 0f
    private var tune = 0f
    private var all = 0f
    private var way = 1f

    // Notes that only the FM-1 plays, where Tomo cannot hear it.
    private var toldBass = 0f
    private var toldChords = 0f
    private var toldTune = 0f
    private var toldAll = 0f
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
        val whole = max(max(lows, middles), one.ears[i + HIGH].loud)
        all = max(all, whole)
        when (kind) {
            GroovePart.DRUMS -> {
                if (low > 0) being.stomp(low)
                if (max(middle, high) > 0 && low == 0f) being.hop(max(middle, high) * .85f)
            }
            GroovePart.BASS -> {
                bass = max(bass, max(lows, middles * .8f))
                if (max(low, middle) > 0) being.stomp(max(low, middle) * .3f)
            }
            GroovePart.RHYTHM -> {
                chords = max(chords, whole)
                if (max(low, middle) > 0) being.hug(max(low, middle))
            }
            GroovePart.LEAD -> sing(max(middle, high), whole)
            // His own sounds, the FM-1 and what he kept can be anything, so there it goes by how low or high it is.
            else -> {
                if (low > 0) being.stomp(low * .8f)
                if (high > 0 && low == 0f) being.hop(high * .7f)
                bass = max(bass, lows * .7f)
                chords = max(chords, middles * .75f)
                sing(middle * .7f, middles * .5f)
            }
        }
    }

    /** Each new note leans the other way. */
    private fun sing(begins: Float, loud: Float) {
        if (begins > 0) {
            way = -way
            being.lean(way * begins)
        }
        tune = max(tune, loud)
    }

    /** The FM-1 plays this, and Tomo only knows because it sent it. */
    fun told(kind: GroovePart, low: Boolean, much: Float = .7f) {
        toldAll = max(toldAll, much)
        when (kind) {
            GroovePart.DRUMS -> if (low) being.stomp(much) else being.hop(much * .85f)
            GroovePart.BASS -> { toldBass = much; being.stomp(much * .3f) }
            GroovePart.RHYTHM -> { toldChords = much; being.hug(much) }
            else -> { way = -way; toldTune = much; being.lean(way * much) }
        }
    }

    /** Once for every picture, after [listen]. */
    fun step(seconds: Float) {
        val fade = exp(-seconds * 2.6f)
        toldBass *= fade
        toldChords *= fade
        toldTune *= fade
        toldAll *= fade
        being.bass = follow(being.bass, max(bass, toldBass), seconds)
        being.chords = follow(being.chords, max(chords, toldChords), seconds)
        being.tune = follow(being.tune, way * max(tune, toldTune), seconds, up = 9f, down = 9f)
        val much = max(all, toldAll)
        being.loud = follow(being.loud, much, seconds, down = 1.6f)
        quietFor = if (much > HEARABLE) 0f else quietFor + seconds
        hears = quietFor < LINGERS
        // Measurements come a little less often than pictures may, so nothing drops at once.
        val between = exp(-seconds * 30)
        bass *= between
        chords *= between
        tune *= between
        all *= between
    }

    private fun follow(now: Float, to: Float, seconds: Float, up: Float = 18f, down: Float = 5f) = now + (to - now) * (1 - exp(-seconds * if (to > now) up else down))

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
