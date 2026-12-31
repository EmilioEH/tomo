package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.PIECE
import com.emilioeh.tomo.audio.SAMPLE_RATE
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** What distortion does to a sound: an old amplifier that is turned up, a fuzz box, or a cheap digital toy. */
enum class DirtKind {
    CRUNCH, FUZZ, CRUSHED;

    /** As a jam keeps it, with room for more kinds. */
    val knob: Float get() = ordinal / 10f

    companion object {
        fun of(knob: Float) = entries[(knob * 10 + .5f).toInt().coerceIn(0, entries.size - 1)]
    }
}

/**
 * Distortion, from a little to a lot.
 *
 * It gets dirtier and not louder: how loud it comes out follows how loud it goes in. How dirty it is does not depend on that,
 * so a track that he turns down keeps its sound. The lowest tones go past it, because a bass that is bent loses its ground,
 * and they are what makes chords growl. It works at four times the usual rate, or high notes would whistle along with
 * tones that nobody plays.
 *
 * He plays with distortion on many tracks at once, so it has to be light: it does one step for all frames of a piece and
 * then the next, which a phone does many times as fast as one frame after the other.
 *
 * Audio thread only. It allocates nothing after it is made. At rest it does nothing.
 *
 * @param room for what is needed only while a piece is made. Those that never work at the same moment share one.
 */
internal class Dirt(private val room: DirtRoom = DirtRoom()) {
    val much = Glide(0f, .03)
    var kind = DirtKind.CRUNCH

    private var now = kind
    private var mix = 0f // against the sound as it is, only while it comes, goes, or becomes another kind
    private val one = Side()
    private val two = Side()

    /** Both sides are the same, so the work is only done once. */
    private var centred = true

    /** The loudest that there was lately. What is bent is measured against it. */
    private var top = 0f
    private var gain = 1f

    // How loud it goes in, how much of that goes past, and how loud the bent part is. Over a second and a half.
    private var energyIn = 0f
    private var energyPast = 0f
    private var energyBent = 0f

    val resting get() = much.now == 0f && much.target == 0f && mix == 0f

    /** For a mix that starts from nothing. */
    fun settle() {
        much.jump()
        now = kind
        mix = if (much.now > 0) 1f else 0f
    }

    /** At most [PIECE] frames. */
    fun process(left: FloatArray, right: FloatArray, frames: Int) {
        if (resting) {
            now = kind
            return
        }
        if (mix == 0f) {
            now = kind
            clear()
        }
        if (isStill(left, right, frames)) return
        var same = centred
        var i = 0
        while (same && i < frames) {
            same = left[i] == right[i]
            i++
        }
        if (!same && centred) two.become(one)
        centred = same
        // First what both sides go by.
        val tops = room.tops
        val mixes = room.mixes
        val wanted = if (much.target > 0 && now == kind) 1f else 0f
        var loudest = top
        var m = mix
        for (n in 0 until frames) {
            val a = much.next()
            // It never gets quite silent, so the way it goes with nothing under the slider is short.
            if (n % STEP == 0) turnTo(n / STEP, maxOf(a, .02f), loudest)
            m = if (m < wanted) minOf(1f, m + FADE) else maxOf(wanted, m - FADE)
            mixes[n] = m
            loudest = maxOf(maxOf(abs(left[n]), abs(right[n])), maxOf(loudest * TOP_KEEPS, 1e-5f))
            tops[n] = loudest
        }
        val whole = mix == 1f && m == 1f
        top = loudest
        mix = m
        one.process(left, frames, whole)
        if (same) left.copyInto(right, 0, 0, frames) else two.process(right, frames, whole)
    }

    /** Nothing has come in for so long that nothing of it is left. Most tracks are silent most of the time. */
    private fun isStill(left: FloatArray, right: FloatArray, frames: Int): Boolean {
        var i = 0
        while (i < frames && left[i] == 0f && right[i] == 0f) i++
        if (i < frames) {
            silent = 0
            return false
        }
        silent = minOf(silent + frames, SILENT)
        if (silent < SILENT) return false
        much.jump()
        now = kind
        mix = if (much.now > 0) 1f else 0f
        if (top > 0f) {
            clear()
            top = 0f
        }
        return true
    }

    private var silent = 0

    private fun clear() {
        one.clear()
        two.clear()
        centred = true
        gain = 1f
        energyIn = 0f
        energyPast = 0f
        energyBent = 0f
    }

    /** What the slider means for the kind that is heard, for the next few frames. */
    private fun turnTo(step: Int, a: Float, top: Float) {
        var drive = 1f
        var tight = 0f
        var octave = 0f
        val tone: Float
        when (now) {
            DirtKind.CRUNCH -> { drive = driveOf(now, a); tight = CRUNCH_TIGHT; tone = .62f - .14f * a }
            DirtKind.FUZZ -> { drive = driveOf(now, a); tight = FUZZ_TIGHT; tone = .74f; octave = maxOf(0f, a - .55f) * .8f }
            DirtKind.CRUSHED -> { val pace = paceOf(a); room.pace[step] = pace; room.levels[step] = levelsOf(a); tone = minOf(1f, 7 * pace) }
        }
        val at = a * (POINTS - 1)
        val i = at.toInt().coerceIn(0, POINTS - 2)
        val table = MAKEUP[now.ordinal]
        val past = 1 - .1f * a
        // For the first moment it goes by what is usual for the kind, and then by what it hears.
        val usual = .02f * top * top + 1e-12f
        val left = maxOf(energyIn - past * past * energyPast, .25f * energyIn) + usual
        gain += (sqrt(left / (energyBent + usual)).coerceIn(.2f, 5f) * (1 - .07f * a) - gain) * GAIN_GLIDES
        room.drive[step] = drive
        room.tight[step] = tight
        room.octave[step] = octave
        room.tone[step] = tone
        room.makeup[step] = table[i] + (table[i + 1] - table[i]) * (at - i)
        room.past[step] = past
        room.gain[step] = gain
    }

    private inner class Side {
        // What was there just before this piece.
        private val sound = FloatArray(BEFORE)
        private val between = FloatArray(BEFORE)
        private val bent = Array(4) { FloatArray(BEFORE) }
        private val early = FloatArray(BEFORE)
        private val late = FloatArray(BEFORE)
        private var last = 0f
        private var under = 0f
        private var bothWays = 0f
        private var near = 0f // how loud it is right now, for the gate
        private var soft1 = 0f
        private var soft2 = 0f
        private var pastOne = 0f
        private var pastTwo = 0f
        private var bentOne = 0f
        private var bentTwo = 0f
        private var earIn = 0f
        private var earPast = 0f
        private var earBent = 0f
        private var phase = 0f
        private var held = 0f
        private var before1 = 0f
        private var before2 = 0f

        fun clear() {
            sound.fill(0f); between.fill(0f); for (each in bent) each.fill(0f); early.fill(0f); late.fill(0f)
            last = 0f; under = 0f; bothWays = 0f; near = 0f; soft1 = 0f; soft2 = 0f
            pastOne = 0f; pastTwo = 0f; bentOne = 0f; bentTwo = 0f; earIn = 0f; earPast = 0f; earBent = 0f
            phase = 0f; held = 0f; before1 = 0f; before2 = 0f
        }

        fun become(it: Side) {
            it.sound.copyInto(sound); it.between.copyInto(between); for (i in bent.indices) it.bent[i].copyInto(bent[i]); it.early.copyInto(early); it.late.copyInto(late)
            last = it.last; under = it.under; bothWays = it.bothWays; near = it.near; soft1 = it.soft1; soft2 = it.soft2
            pastOne = it.pastOne; pastTwo = it.pastTwo; bentOne = it.bentOne; bentTwo = it.bentTwo; earIn = it.earIn; earPast = it.earPast; earBent = it.earBent
            phase = it.phase; held = it.held; before1 = it.before1; before2 = it.before2
        }

        fun process(way: FloatArray, frames: Int, whole: Boolean) {
            if (now == DirtKind.CRUSHED) crush(way, frames) else {
                push(way, frames)
                four(frames)
                back(frames)
            }
            finish(way, frames, whole)
        }

        /** An amplifier has its input turned up. Everything is measured against the loudest, so it goes from -1 to 1 before that. */
        private fun push(way: FloatArray, frames: Int) {
            val into = room.sound
            sound.copyInto(into)
            val tops = room.tops
            var under = under
            var near = near
            var bothWays = bothWays
            for (step in 0..(frames - 1) / STEP) {
                val drive = room.drive[step]
                val tight = room.tight[step]
                val octave = room.octave[step] * 2
                for (n in step * STEP until minOf(frames, (step + 1) * STEP)) {
                    val x = way[n] / tops[n]
                    under += (x - under) * tight + TINY
                    var v = x - under
                    if (octave > 0f) {
                        val both = abs(v)
                        bothWays += (both - bothWays) * .003f
                        v += (both - bothWays) * octave
                    }
                    // What only hisses is not made as loud as the music.
                    val loud = abs(x)
                    near += (loud - near) * if (loud > near) .02f else .0004f
                    val open = near / (near + GATE)
                    into[BEFORE + n] = v * open * open * drive
                }
            }
            this.under = under
            this.near = near
            this.bothWays = bothWays
            into.copyInto(sound, 0, frames, frames + BEFORE)
        }

        /**
         * Four times as many samples, each of them bent. Of four, the second is one that was there, and the last one lay half way
         * between two. Each of the four has a list of its own, so the same is done to neighbours.
         */
        private fun four(frames: Int) {
            val x = room.sound
            val e = room.between
            between.copyInto(e)
            for (i in BEFORE until BEFORE + frames) {
                e[i] = W0 * (x[i - 7] + x[i - 8]) + W1 * (x[i - 6] + x[i - 9]) + W2 * (x[i - 5] + x[i - 10]) + W3 * (x[i - 4] + x[i - 11]) +
                    W4 * (x[i - 3] + x[i - 12]) + W5 * (x[i - 2] + x[i - 13]) + W6 * (x[i - 1] + x[i - 14]) + W7 * (x[i] + x[i - 15])
            }
            e.copyInto(between, 0, frames, frames + BEFORE)
            val a = room.a
            val b = room.b
            val c = room.c
            val d = room.d
            val bias = if (now == DirtKind.FUZZ) .3f else .45f
            // Every second sample of the double rate is x, seven frames late.
            for (i in BEFORE until BEFORE + frames) {
                a[i] = bias + V0 * (x[i - 9] + e[i - 2]) + V1 * (e[i - 1] + x[i - 10]) + V2 * (x[i - 8] + e[i - 3]) + V3 * (e[i] + x[i - 11])
            }
            for (i in BEFORE until BEFORE + frames) {
                c[i] = bias + V0 * (e[i - 1] + x[i - 9]) + V1 * (x[i - 8] + e[i - 2]) + V2 * (e[i] + x[i - 10]) + V3 * (x[i - 7] + e[i - 3])
            }
            for (i in BEFORE until BEFORE + frames) b[i] = bias + x[i - 9]
            d[BEFORE - 1] = last
            for (i in BEFORE until BEFORE + frames) d[i] = bias + e[i - 1]
            last = d[BEFORE + frames - 1]
            if (now == DirtKind.FUZZ) fuzz(frames) else crunch(frames)
        }

        /**
         * The mean of the bent curve on the way from the last sample to this one, which leaves out most of what is too high.
         * The curve is u / sqrt(1 + u * u), and the area under it is that root, so the mean comes down to this.
         */
        private fun crunch(frames: Int) {
            val a = room.a; val b = room.b; val c = room.c; val d = room.d
            val ra = room.ra; val rb = room.rb; val rc = room.rc; val rd = room.rd
            val from = BEFORE - 1
            val to = BEFORE + frames
            for (i in from until to) ra[i] = sqrt(1f + a[i] * a[i])
            for (i in from until to) rb[i] = sqrt(1f + b[i] * b[i])
            for (i in from until to) rc[i] = sqrt(1f + c[i] * c[i])
            for (i in from until to) rd[i] = sqrt(1f + d[i] * d[i])
            val one = room.bent[0]; val two = room.bent[1]; val three = room.bent[2]; val four = room.bent[3]
            for (i in BEFORE until to) one[i] = (a[i] + d[i - 1]) / (ra[i] + rd[i - 1])
            for (i in BEFORE until to) two[i] = (b[i] + a[i]) / (rb[i] + ra[i])
            for (i in BEFORE until to) three[i] = (c[i] + b[i]) / (rc[i] + rb[i])
            for (i in BEFORE until to) four[i] = (d[i] + c[i]) / (rd[i] + rc[i])
        }

        private fun fuzz(frames: Int) {
            val a = room.a; val b = room.b; val c = room.c; val d = room.d
            val one = room.bent[0]; val two = room.bent[1]; val three = room.bent[2]; val four = room.bent[3]
            var u = d[BEFORE - 1]
            for (i in BEFORE until BEFORE + frames) {
                val v = a[i]; val w = b[i]; val x = c[i]; val y = d[i]
                one[i] = meanCut(u, v)
                two[i] = meanCut(v, w)
                three[i] = meanCut(w, x)
                four[i] = meanCut(x, y)
                u = y
            }
        }

        /** The same for a curve that is straight and then cut off at 1. */
        private fun meanCut(u: Float, v: Float): Float {
            if (u >= 1f && v >= 1f) return 1f
            if (u <= -1f && v <= -1f) return -1f
            val p = maxOf(-1f, minOf(1f, u))
            val q = maxOf(-1f, minOf(1f, v))
            val way = v - u
            if (abs(way) < 1e-3f || (p == u && q == v)) return (p + q) * .5f
            return ((q - p) * (q + p) * .5f + (v - q) * q - (u - p) * p) / way
        }

        /** And back to the usual rate. */
        private fun back(frames: Int) {
            for (k in 0..3) bent[k].copyInto(room.bent[k])
            val a = room.bent[0]; val b = room.bent[1]; val c = room.bent[2]; val d = room.bent[3]
            val early = room.early
            val late = room.late
            this.early.copyInto(early)
            this.late.copyInto(late)
            for (i in BEFORE until BEFORE + frames) {
                early[i] = .5f * (V0 * (c[i - 2] + a[i - 2]) + V1 * (a[i - 1] + c[i - 3]) + V2 * (c[i - 1] + a[i - 3]) + V3 * (a[i] + c[i - 4]) + b[i - 2])
            }
            for (i in BEFORE until BEFORE + frames) {
                late[i] = .5f * (V0 * (a[i - 1] + c[i - 2]) + V1 * (c[i - 1] + a[i - 2]) + V2 * (a[i] + c[i - 3]) + V3 * (c[i] + a[i - 3]) + d[i - 2])
            }
            val out = room.out
            for (n in 0 until frames) {
                out[n] = .5f * (W0 * (early[n + 9] + early[n + 8]) + W1 * (early[n + 10] + early[n + 7]) + W2 * (early[n + 11] + early[n + 6]) + W3 * (early[n + 12] + early[n + 5]) +
                    W4 * (early[n + 13] + early[n + 4]) + W5 * (early[n + 14] + early[n + 3]) + W6 * (early[n + 15] + early[n + 2]) + W7 * (early[n + 16] + early[n + 1]) + late[n + 8])
            }
            for (k in 0..3) room.bent[k].copyInto(bent[k], 0, frames, frames + BEFORE)
            early.copyInto(this.early, 0, frames, frames + BEFORE)
            late.copyInto(this.late, 0, frames, frames + BEFORE)
        }

        /** Fewer steps in loudness and in time. */
        private fun crush(way: FloatArray, frames: Int) {
            val out = room.out
            val tops = room.tops
            for (n in 0 until frames) {
                val pace = room.pace[n / STEP]
                val levels = room.levels[n / STEP]
                // What is too high for the pace is taken away first, or chords would turn into noise.
                val edge = minOf(1f, 3.2f * pace)
                before1 += (way[n] / tops[n] - before1) * edge + TINY
                before2 += (before1 - before2) * edge + TINY
                phase += pace
                if (phase < 1f) {
                    out[n] = held
                    continue
                }
                phase -= 1f
                val old = held
                val size = sqrt(minOf(1f, abs(before2)))
                val step = round(size * levels) / levels
                held = if (before2 < 0) -step * step else step * step
                // The jump falls between two samples.
                out[n] = old + (held - old) * minOf(1f, phase / pace)
            }
        }

        /** As loud as it was, less sharp, and with the lowest tones as they came. */
        private fun finish(way: FloatArray, frames: Int, whole: Boolean) {
            val out = room.out
            val tops = room.tops
            val mixes = room.mixes
            var soft1 = soft1; var soft2 = soft2
            var pastOne = pastOne; var pastTwo = pastTwo
            var bentOne = bentOne; var bentTwo = bentTwo
            var earIn = earIn; var earPast = earPast; var earBent = earBent
            var energyIn = energyIn; var energyPast = energyPast; var energyBent = energyBent
            for (step in 0..(frames - 1) / STEP) {
                val makeup = room.makeup[step]
                val tone = room.tone[step]
                val past = room.past[step]
                val gain = room.gain[step]
                for (n in step * STEP until minOf(frames, (step + 1) * STEP)) {
                    val x = way[n]
                    soft1 += (out[n] * tops[n] * makeup - soft1) * tone + TINY
                    soft2 += (soft1 - soft2) * tone + TINY
                    pastOne += (x - pastOne) * PAST + TINY
                    pastTwo += (pastOne - pastTwo) * PAST + TINY
                    bentOne += (soft2 - bentOne) * PAST + TINY
                    bentTwo += (bentOne - bentTwo) * PAST + TINY
                    val low = pastTwo
                    val high = soft2 - bentTwo
                    // The ear hears what is above 1.5 kHz better.
                    earIn += (x - earIn) * EAR + TINY
                    earPast += (low - earPast) * EAR + TINY
                    earBent += (high - earBent) * EAR + TINY
                    energyIn += (square(x + .6f * (x - earIn)) - energyIn) * SLOW
                    energyPast += (square(low + .6f * (low - earPast)) - energyPast) * SLOW
                    energyBent += (square(high + .6f * (high - earBent)) - energyBent) * SLOW
                    val y = high * gain + low * past
                    way[n] = if (whole) y else x + (y - x) * mixes[n]
                }
            }
            this.soft1 = soft1; this.soft2 = soft2
            this.pastOne = pastOne; this.pastTwo = pastTwo
            this.bentOne = bentOne; this.bentTwo = bentTwo
            this.earIn = earIn; this.earPast = earPast; this.earBent = earBent
            this@Dirt.energyIn = energyIn; this@Dirt.energyPast = energyPast; this@Dirt.energyBent = energyBent
        }
    }

    internal companion object {
        /** So many frames go by the same place of the slider. */
        const val STEP = 16

        /** So many frames of the last piece reach into this one. */
        const val BEFORE = 16
        const val TINY = 1e-18f
        const val FADE = 1f / 960 // 20 ms
        const val POINTS = 33
        const val SILENT = SAMPLE_RATE / 20
        const val GATE = .003f
        val TOP_KEEPS = exp(-1 / (1.2 * SAMPLE_RATE)).toFloat()
        val SLOW = (1 - exp(-1 / (1.5 * SAMPLE_RATE))).toFloat()
        val GAIN_GLIDES = (1 - exp(-STEP / (.06 * SAMPLE_RATE))).toFloat()
        val PAST = pole(230.0)
        val CRUNCH_TIGHT = pole(28.0)
        val FUZZ_TIGHT = pole(25.0)
        const val EAR = .18f

        // What makes two samples out of one and one out of two, for the double rate and for four times the rate.
        private val DOUBLE = weightsFor(8)
        private val FOURFOLD = weightsFor(4)
        val W0 = DOUBLE[0]; val W1 = DOUBLE[1]; val W2 = DOUBLE[2]; val W3 = DOUBLE[3]
        val W4 = DOUBLE[4]; val W5 = DOUBLE[5]; val W6 = DOUBLE[6]; val W7 = DOUBLE[7]
        val V0 = FOURFOLD[0]; val V1 = FOURFOLD[1]; val V2 = FOURFOLD[2]; val V3 = FOURFOLD[3]

        fun pole(hz: Double) = (1 - exp(-2 * PI * hz / SAMPLE_RATE)).toFloat()
        fun square(x: Float) = x * x

        fun driveOf(kind: DirtKind, a: Float): Float = if (kind == DirtKind.FUZZ) 1.1f * 500f.pow(a) else .14f * 400f.pow(a)

        /** From 24,000 samples a second to 2,000. */
        fun paceOf(a: Float): Float = .5f * .084f.pow(a)
        fun levelsOf(a: Float): Float = 26f * .09f.pow(a)

        fun curve(kind: DirtKind, u: Double) = if (kind == DirtKind.FUZZ) u.coerceIn(-1.0, 1.0) else u / sqrt(1 + u * u)

        /** How much each kind has to be turned up or down to come out as loud as it went in, for a chord of three plain tones. */
        val MAKEUP: Array<FloatArray> = Array(DirtKind.entries.size) { k ->
            val kind = DirtKind.entries[k]
            val chord = DoubleArray(4_800) { (sin(it * .0274) + sin(it * .0345) + sin(it * .0411)) / 3 * (1 - it / 9_600.0) }
            fun loud(all: DoubleArray): Double { val mean = all.average(); return sqrt(all.sumOf { (it - mean) * (it - mean) } / all.size) }
            FloatArray(POINTS) { p ->
                if (kind == DirtKind.CRUSHED) 1f else {
                    val drive = driveOf(kind, p / (POINTS - 1f))
                    (loud(chord) / loud(DoubleArray(chord.size) { curve(kind, chord[it] * drive) })).toFloat()
                }
            }
        }

        fun weightsFor(size: Int): FloatArray {
            // A sinc under a Kaiser window.
            fun bessel(x: Double): Double { var sum = 1.0; var term = 1.0; for (k in 1..30) { term *= (x / 2 / k).pow(2); sum += term }; return sum }
            val beta = 5.6
            val weights = DoubleArray(size) { k ->
                val x = k + .5
                val inside = x / (size + .0)
                sin(PI * x) / (PI * x) * bessel(beta * sqrt(1 - inside * inside)) / bessel(beta)
            }
            val sum = weights.sum() * 2
            return FloatArray(size) { (weights[it] / sum).toFloat() }
        }
    }
}

/** Room for one piece of distortion while it is made. Nothing in it is kept. */
internal class DirtRoom {
    val tops = FloatArray(PIECE)
    val mixes = FloatArray(PIECE)
    val out = FloatArray(PIECE)
    val sound = list()
    val between = list()
    val a = list()
    val b = list()
    val c = list()
    val d = list()
    val ra = list()
    val rb = list()
    val rc = list()
    val rd = list()
    val bent = Array(4) { list() }
    val early = list()
    val late = list()
    val drive = steps()
    val tight = steps()
    val octave = steps()
    val tone = steps()
    val makeup = steps()
    val past = steps()
    val gain = steps()
    val pace = steps()
    val levels = steps()

    private fun list() = FloatArray(Dirt.BEFORE + PIECE)
    private fun steps() = FloatArray(PIECE / Dirt.STEP + 1)
}
