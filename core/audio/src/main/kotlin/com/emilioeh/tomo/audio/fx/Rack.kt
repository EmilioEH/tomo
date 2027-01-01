package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.SAMPLE_RATE
import com.emilioeh.tomo.audio.curve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** Glides to a new value, so that turning a knob never clicks. */
internal class Glide(start: Float, seconds: Double) {
    private val pace = (1 - exp(-1 / (seconds * SAMPLE_RATE))).toFloat()
    var target = start
    var now = start
        private set

    fun next(): Float {
        val off = target - now
        now = if (abs(off) < 1e-5f) target else now + off * pace
        return now
    }

    fun jump() {
        now = target
    }
}

/** Keeps sums away from numbers so small that the phone calculates slowly with them. */
private const val TINY = 1e-18f

/**
 * The effects on everything he hears, always in this order: filter, distortion, compressor, echo, space, tape. The tape comes last, as if
 * all of it was recorded on one: then a note and its echoes drift together, and never against each other. What is at rest is
 * skipped, so with every knob at rest the sound comes out as it went in.
 */
internal class Rack {
    private val filter = Filter()
    private val tape = TapeCharacter()
    private val compressor = Compressor()
    private val echo = Echo()
    private val space = Space()
    private val dirt = Dirt()

    fun set(knob: FxKnob, value: Float) {
        if (value.isNaN()) return
        val v = value.coerceIn(0f, 1f)
        when (knob) {
            FxKnob.FILTER -> filter.turn.target = v
            FxKnob.RESONANCE -> filter.ring.target = v
            FxKnob.WARMTH -> tape.much.target = v
            FxKnob.PUNCH -> compressor.much.target = v
            FxKnob.ECHO -> echo.much.target = v
            FxKnob.ECHO_TIME -> echo.beats = EchoTime.of(v).beats
            FxKnob.SPACE -> space.much.target = v
            FxKnob.DIRT -> dirt.much.target = v
            FxKnob.DIRT_KIND -> dirt.kind = DirtKind.of(v)
            FxKnob.PAN -> Unit // all of it together stands in the middle
        }
    }

    /** For a mix that starts from nothing: no gliding there first. */
    fun settle(framesPerBeat: Double) {
        filter.turn.jump()
        filter.ring.jump()
        tape.much.jump()
        compressor.much.jump()
        echo.much.jump()
        echo.settle(framesPerBeat)
        space.much.jump()
        dirt.settle()
    }

    fun process(left: FloatArray, right: FloatArray, frames: Int, framesPerBeat: Double) {
        filter.process(left, right, frames)
        dirt.process(left, right, frames)
        compressor.process(left, right, frames)
        echo.process(left, right, frames, framesPerBeat)
        space.process(left, right, frames)
        tape.process(left, right, frames)
    }
}

/** Dark to bright: a gentle filter that takes away the top or the bottom. */
internal class Filter {
    val turn = Glide(.5f, .02)
    val ring = Glide(0f, .02)
    private var a1 = 0f
    private var b1 = 0f
    private var a2 = 0f
    private var b2 = 0f
    private var count = 0
    private var g = 0f
    private var k = 0f
    private var d = 0f

    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        if (turn.now == .5f && turn.target == .5f) {
            ring.jump()
            a1 = 0f; b1 = 0f; a2 = 0f; b2 = 0f
            return
        }
        for (i in 0 until frames) {
            val turn = turn.next()
            val ring = ring.next()
            if (count-- <= 0) {
                count = 15
                val dark = turn < .5f
                val far = abs(turn - .5f) * 2
                val hz = if (dark) 18_000 * (220.0 / 18_000).pow(far.toDouble()) else 25 * (1_600.0 / 25).pow(far.toDouble())
                g = tan(PI * hz / SAMPLE_RATE).toFloat()
                k = 1.35f - 1.1f * ring
                d = 1 / (1 + g * (g + k))
            }
            val wet = minOf(1f, abs(turn - .5f) * 25)
            val low = turn < .5f
            left[i] = one(left[i], wet, low, a1, b1).also { a1 = nextA; b1 = nextB }
            right[i] = one(right[i], wet, low, a2, b2).also { a2 = nextA; b2 = nextB }
        }
    }

    private var nextA = 0f
    private var nextB = 0f

    private fun one(x: Float, wet: Float, dark: Boolean, a: Float, b: Float): Float {
        val v3 = x - b
        val band = d * (a + g * v3)
        val low = b + g * band
        nextA = 2 * band - a + TINY
        nextB = 2 * low - b + TINY
        val y = if (dark) low else x - k * band - low
        return x + (y - x) * wet
    }
}

/**
 * A good old cassette: less sparkle, slightly rounder peaks, and a pitch that moves a hair. Whole jams come in here far over
 * full scale, because only the limiter at the very end brings them down. So it has to have room for that: it leans on loud
 * parts and never flattens them, and it plays no louder than what comes in.
 */
internal class TapeCharacter {
    val much = Glide(0f, .03)
    private val waitingLeft = FloatArray(SIZE)
    private val waitingRight = FloatArray(SIZE)
    private var at = 0
    private var slow = 0.0
    private var quick = 0.0
    private var topLeft = 0f
    private var topRight = 0f

    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        val resting = much.now == 0f && much.target == 0f
        for (i in 0 until frames) {
            waitingLeft[at] = left[i]
            waitingRight[at] = right[i]
            if (!resting) {
                val w = much.next()
                slow += SLOW
                quick += QUICK
                if (slow > 2 * PI) slow -= 2 * PI
                if (quick > 2 * PI) quick -= 2 * PI
                // 2 cents of slow drift and less than 1 of flutter at the most. More than that is heard as out of tune.
                val behind = w * (20.0 + 16 * sin(slow) + .6 * sin(quick))
                val whole = behind.toInt()
                val t = (behind - whole).toFloat()
                // Nothing of the sound goes past it: two copies that drift against each other would swirl.
                val lean = maxOf(LEAN * w, 1e-3f)
                val open = 1 - .66f * w
                topLeft += (round(read(waitingLeft, whole, t) * lean) / lean - topLeft) * open + TINY
                topRight += (round(read(waitingRight, whole, t) * lean) / lean - topRight) * open + TINY
                left[i] = topLeft
                right[i] = topRight
            } else {
                topLeft = left[i]
                topRight = right[i]
            }
            at = (at + 1) and (SIZE - 1)
        }
    }

    /** Bends loud parts over instead of cutting them off. */
    private fun round(x: Float): Float {
        val c = x.coerceIn(-3f, 3f)
        return c * (27 + c * c) / (27 + 9 * c * c)
    }

    private fun read(from: FloatArray, behind: Int, t: Float): Float {
        fun at(back: Int) = from[(at - back) and (SIZE - 1)]
        return if (behind == 0) at(0) + (at(1) - at(0)) * t else curve(at(behind - 1), at(behind), at(behind + 1), at(behind + 2), t)
    }

    private companion object {
        const val SIZE = 512
        const val SLOW = 2 * PI * .55 / SAMPLE_RATE
        const val QUICK = 2 * PI * 6.1 / SAMPLE_RATE

        /** At full warmth a peak 10 dB over full scale loses about 3 dB, and one at full scale half a decibel. */
        const val LEAN = .4f
    }
}

/** Evens out loud and quiet, so the whole thing sounds closer and stronger. */
internal class Compressor {
    val much = Glide(0f, .03)
    private var level = 0f
    private var gain = 1f
    private var step = 0f
    private var count = 0

    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        if (much.now == 0f && much.target == 0f) {
            level = 0f; gain = 1f; step = 0f; count = 0
            return
        }
        for (i in 0 until frames) {
            val p = much.next()
            val loud = maxOf(abs(left[i]), abs(right[i]))
            level += (loud - level) * if (loud > level) ATTACK else RELEASE
            if (count-- <= 0) {
                count = STEP - 1
                val db = 20 * log10(level + 1e-6f)
                // A whole jam peaks around full scale and above, long before the limiter, so this is where its loud parts are.
                val from = -2 - 12 * p
                val over = db - from
                val much = 1 - 1 / (1 + 4 * p)
                val squeezed = if (over <= 0) 0f else over * much
                // Brings back most of what such a jam loses, so that it comes out about as loud as it went in.
                val back = -from * much * .5f
                val wanted = 10f.pow((back - squeezed) / 20)
                step = (wanted - gain) / STEP
            }
            gain += step
            left[i] *= gain
            right[i] *= gain
        }
    }

    private companion object {
        const val STEP = 32
        val ATTACK = (1 - exp(-1 / (.004 * SAMPLE_RATE))).toFloat()
        val RELEASE = (1 - exp(-1 / (.16 * SAMPLE_RATE))).toFloat()
    }
}

/**
 * Repeats that stay on the beat and walk from side to side. For another time between them it goes over to another place on
 * its tape within a moment, so what still rings keeps its pitch. Speeding the tape up or down would bend it.
 */
internal class Echo {
    val much = Glide(0f, .03)
    var beats = EchoTime.DOTTED_EIGHTH.beats
    private val waitingLeft = FloatArray(SIZE)
    private val waitingRight = FloatArray(SIZE)
    private var at = 0
    private var wait = 0.0
    private var waitBefore = 0.0
    private var going = 0 // frames until it is all the way over
    private var darkLeft = 0f
    private var darkRight = 0f
    private var ringing = 0

    fun settle(framesPerBeat: Double) {
        wait = beats * framesPerBeat
        going = 0
    }

    fun process(left: FloatArray, right: FloatArray, frames: Int, framesPerBeat: Double) {
        val wanted = (beats * framesPerBeat).coerceIn(100.0, SIZE - 1_000.0)
        if (much.now == 0f && much.target == 0f && ringing <= 0) {
            wait = wanted
            going = 0
            return
        }
        for (i in 0 until frames) {
            val e = much.next()
            turn(left[i], right[i], e, wanted)
            left[i] = left[i] * (1 - .2f * e) + heardLeft * .62f
            right[i] = right[i] * (1 - .2f * e) + heardRight * .62f
            if (e > 0f || abs(heardLeft) + abs(heardRight) > 1e-5f) ringing = SIZE else ringing--
            at = (at + 1) and (SIZE - 1)
        }
    }

    private var heardLeft = 0f
    private var heardRight = 0f

    /** One frame: what comes back now, and what goes in to come back later. */
    private fun turn(left: Float, right: Float, e: Float, wanted: Double) {
        val off = wanted - wait
        if (going == 0 && abs(off) > NEAR) {
            waitBefore = wait
            wait = wanted
            going = GOING
        } else if (off != 0.0 && going == 0) {
            wait = if (abs(off) < .01) wanted else wait + (off * TAPE_GLIDE).coerceIn(-SLOWLY, SLOWLY)
        }
        val whole = wait.toInt()
        val t = (wait - whole).toFloat()
        heardLeft = read(waitingLeft, whole, t)
        heardRight = read(waitingRight, whole, t)
        if (going > 0) {
            val before = waitBefore.toInt()
            val u = (waitBefore - before).toFloat()
            val old = going.toFloat() / GOING
            heardLeft += (read(waitingLeft, before, u) - heardLeft) * old
            heardRight += (read(waitingRight, before, u) - heardRight) * old
            going--
        }
        val again = .22f + .5f * e
        darkLeft += (heardLeft - darkLeft) * .42f
        darkRight += (heardRight - darkRight) * .42f
        waitingLeft[at] = left * e * .8f + (right * e * .25f) + darkRight * again + TINY
        waitingRight[at] = darkLeft * again + TINY
    }

    /** Adds only the repeats of what several parts send here, each as much as it wants. */
    fun answer(sentLeft: FloatArray, sentRight: FloatArray, sending: Boolean, toLeft: FloatArray, toRight: FloatArray, frames: Int, framesPerBeat: Double) {
        val wanted = (beats * framesPerBeat).coerceIn(100.0, SIZE - 1_000.0)
        if (!sending && ringing <= 0) {
            wait = wanted
            going = 0
            return
        }
        for (i in 0 until frames) {
            // Everyone shares one length of ringing on. How much of a part goes in is what his slider changes.
            turn(sentLeft[i] / SHARED, sentRight[i] / SHARED, SHARED, wanted)
            toLeft[i] += heardLeft * .62f
            toRight[i] += heardRight * .62f
            if (sending || abs(heardLeft) + abs(heardRight) > 1e-5f) ringing = SIZE else ringing--
            at = (at + 1) and (SIZE - 1)
        }
    }

    private fun read(from: FloatArray, behind: Int, t: Float): Float {
        val a = from[(at - behind) and (SIZE - 1)]
        return if (t == 0f) a else curve(from[(at - behind + 1) and (SIZE - 1)], a, from[(at - behind - 1) and (SIZE - 1)], from[(at - behind - 2) and (SIZE - 1)], t)
    }

    private companion object {
        const val SIZE = 1 shl 17
        const val SHARED = .5f
        const val TAPE_GLIDE = 1.0 / (SAMPLE_RATE * .12)

        /** So little off, as when it follows another clock, that it can get there by gliding, less than 4 cents out of tune meanwhile. */
        const val NEAR = 240
        const val SLOWLY = .002
        const val GOING = SAMPLE_RATE / 20
    }
}

/** A room around the sound, from a small one to a very big one. Eight echoes that feed each other. */
internal class Space {
    val much = Glide(0f, .05)
    private val lines = Array(LINES) { FloatArray(SIZE) }
    private val dark = FloatArray(LINES)
    private val out = FloatArray(LINES)
    private val smear = Array(4) { FloatArray(1_024) }
    private var at = 0
    private var ringing = 0

    /** How big the room is. It stays when he turns the knob to nothing, so that what still rings ends naturally. */
    private var size = 0f

    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        if (much.now == 0f && much.target == 0f && ringing <= 0) return
        for (i in 0 until frames) {
            val s = much.next()
            if (much.target > 0f) size = s
            turn(left[i], right[i], s)
            val dry = 1 - .3f * s
            left[i] = left[i] * dry + WET * (out[0] - out[2] + out[4] - out[6])
            right[i] = right[i] * dry + WET * (out[1] - out[3] + out[5] - out[7])
            if (s > 0f || abs(sum) > 1e-6f) ringing = SIZE * 2 else ringing--
            at = (at + 1) and (SIZE - 1)
        }
    }

    private var sum = 0f

    /** One frame: what the room gives back now is in [out], and what goes in comes back later. */
    private fun turn(left: Float, right: Float, s: Float) {
        val l = smeared(1, smeared(0, left, 229), 613)
        val r = smeared(3, smeared(2, right, 277), 557)
        val keep = .74f + .2f * size
        val damp = .5f - .15f * size
        sum = 0f
        for (n in 0 until LINES) {
            val heard = lines[n][(at - LENGTHS[n]) and (SIZE - 1)]
            dark[n] += (heard - dark[n]) * damp
            out[n] = dark[n]
            sum += dark[n]
        }
        sum *= 2f / LINES
        for (n in 0 until LINES) {
            val into = if (n and 1 == 0) l else r
            lines[n][at] = into * s * .5f + (out[n] - sum) * keep + TINY
        }
    }

    /** Adds only the room, for what several parts send into it, each as much as it wants. */
    fun answer(sentLeft: FloatArray, sentRight: FloatArray, sending: Boolean, toLeft: FloatArray, toRight: FloatArray, frames: Int) {
        if (!sending && ringing <= 0) return
        size = SHARED
        for (i in 0 until frames) {
            turn(sentLeft[i], sentRight[i], 1f)
            toLeft[i] += WET * (out[0] - out[2] + out[4] - out[6])
            toRight[i] += WET * (out[1] - out[3] + out[5] - out[7])
            if (sending || abs(sum) > 1e-6f) ringing = SIZE * 2 else ringing--
            at = (at + 1) and (SIZE - 1)
        }
    }

    private fun smeared(which: Int, x: Float, length: Int): Float {
        val line = smear[which]
        val old = line[(at - length) and 1_023]
        val y = old - .6f * x
        line[at and 1_023] = x + .6f * y + TINY
        return y
    }

    private companion object {
        const val LINES = 8
        const val WET = .38f
        const val SHARED = .6f
        const val SIZE = 4_096
        val LENGTHS = intArrayOf(1_009, 1_151, 1_361, 1_549, 1_789, 2_011, 2_309, 2_633)
    }
}
