package com.emilioeh.tomo.audio.modeled

import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.recorded.Strip
import com.emilioeh.tomo.audio.recorded.Strips
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sqrt

/** What a model gives, left and right, one frame after the other. */
internal fun interface Model {
    fun next(out: DoubleArray)
}

/** One note or hit to be played in advance: for the notes [low] to [high], or the pad [low], and touches up to [hardest]. */
internal class Take(val low: Int, val high: Int, val softest: Int, val hardest: Int, val root: Int, val seconds: Double, val gain: Double = 1.0, val model: () -> Model)

/** How a [Take] came out: its loudest moment, and how loud it is to the ear. */
internal class Played(val peak: Double, val loudness: Double)

/**
 * Instruments that Tomo works out as real things that vibrate. That is far too much work to do while he plays, so every
 * few notes are played once when he picks the sound, and then they are used like recordings.
 */
internal class Workshop(val takes: List<Take>, private val drums: Boolean = false) {
    private val places = IntArray(takes.size + 1).also { for (i in takes.indices) it[i + 1] = it[i] + (takes[i].seconds * RATE).toInt() }

    /** Outside of the app's own memory from the start, because it is far more than an app may have there. */
    private val pcm = ByteBuffer.allocateDirect(places.last() * 4).order(ByteOrder.nativeOrder()).asShortBuffer()

    /** Any thread, and several of them at the same time. */
    fun play(index: Int): Played {
        val take = takes[index]
        val frames = places[index + 1] - places[index]
        val left = FloatArray(frames)
        val right = FloatArray(frames)
        val model = take.model()
        val out = DoubleArray(2)
        // Nothing below 20 Hz: nobody hears it, and it takes room away.
        var x0 = 0.0; var x1 = 0.0; var y0 = 0.0; var y1 = 0.0
        var peak = 1e-9
        val fade = (frames * .35).toInt()
        for (i in 0 until frames) {
            model.next(out)
            y0 = out[0] - x0 + .9974 * y0
            y1 = out[1] - x1 + .9974 * y1
            x0 = out[0]
            x1 = out[1]
            val gone = i - (frames - fade)
            val gain = if (gone <= 0) 1.0 else (.5 + .5 * cos(PI * gone / fade)).pow(1.5)
            left[i] = (y0 * gain).toFloat()
            right[i] = (y1 * gain).toFloat()
            peak = maxOf(peak, abs(y0 * gain), abs(y1 * gain))
        }
        val most = FULL / peak
        pcm.duplicate().position(places[index] * 2).let { it as ShortBuffer }.put(ShortArray(frames * 2) { ((if (it % 2 == 0) left[it / 2] else right[it / 2]) * most).toInt().toShort() })
        return Played(peak, loudness(left, right))
    }

    /** Makes them all equally loud, or the pads as they are to each other. [played] is what [play] gave for each. */
    fun pack(played: List<Played>): Strips {
        // A click that is over at once may stay softer than the rest, or it would push all others down.
        val peaks = takes.indices.map { if (drums) takes[it].gain else minOf(played[it].peak / played[it].loudness.coerceAtLeast(1e-9), PEAKS) }
        val most = peaks.max()
        val strips = takes.mapIndexed { n, take ->
            val from = places[n]
            val piece = ShortArray((places[n + 1] - from) * 2)
            val gain = peaks[n] / most
            val here = pcm.duplicate().position(from * 2) as ShortBuffer
            here.mark()
            here.get(piece)
            for (i in piece.indices) piece[i] = (piece[i] * gain).toInt().toShort()
            here.reset()
            here.put(piece)
            Strip(take.low, take.high, take.softest, take.hardest, take.root.toDouble(), from, places[n + 1] - from)
        }
        return Strips(pcm, 2, strips.toTypedArray(), chokes = drums)
    }

    /** Of the first third of a second, with the highs counting more, as they do for the ear. */
    private fun loudness(left: FloatArray, right: FloatArray): Double {
        var sum = 0.0
        val count = minOf(left.size, 16_000)
        for (side in arrayOf(left, right)) {
            var low = 0.0
            for (i in 0 until count) {
                low += (side[i] - low) * .18
                val y = side[i] + .6 * (side[i] - low)
                sum += y * y
            }
        }
        return sqrt(sum / count / 2)
    }

    private companion object {
        const val RATE = 48_000
        const val FULL = 32_000
        const val PEAKS = 7.0
    }
}

/** The instruments, and how each is built. */
internal object Models {
    private fun pitch(note: Int) = hzOf(note) / 48_000

    /** One take for every few notes, soft and hard. Low ones ring longer. */
    private fun keys(from: Int, to: Int, every: Int, seconds: Double, layers: List<IntRange> = listOf(0..84, 85..127), model: (note: Int, touch: Double) -> Model): Workshop {
        val roots = (from..to step every).toList()
        return Workshop(roots.flatMapIndexed { i, root ->
            layers.mapIndexed { n, touch ->
                Take(
                    if (i == 0) 0 else root - (every - 1) / 2, if (i == roots.lastIndex) 127 else root + every / 2, touch.first, touch.last, root,
                    (seconds * 2.0.pow((60 - root) / 30.0)).coerceIn(seconds * .4, seconds * 1.6),
                ) { model(root, if (layers.size == 1) .5 else n.toDouble() / (layers.size - 1)) }
            }
        })
    }

    /** The odd tones in the middle and the even ones a little to the side, so that a small speaker loses nothing. */
    private fun struck(note: Int, structure: Double, brightness: Double, damping: Double, position: Double): Model {
        val body = Struck(pitch(note), structure, brightness, damping, position)
        return Model { out ->
            body.next()
            out[0] = body.odd - body.even
            out[1] = body.odd - body.even * .35
        }
    }

    private fun plucked(note: Int, bridge: Double, brightness: Double, damping: Double, position: Double, others: DoubleArray = DoubleArray(0), halo: Double = 0.0, wide: Double = .35): Model {
        val lute = Lute(pitch(note), bridge, brightness, damping, position, others, halo, note * 31 + 7)
        return Model { out ->
            lute.next()
            val middle = lute.here - lute.there
            val side = (lute.here + lute.there) * wide
            out[0] = middle + side
            out[1] = middle - side
        }
    }

    /** High strings would be over at once without some help. */
    private fun high(note: Int) = ((note - 62) * .0055).coerceIn(0.0, .13)

    /** One thick string, more thumb than nail. */
    val RUBBER_BASS get() = keys(26, 62, 4, 2.4) { note, touch -> plucked(note, -.35, .30 + .12 * touch, .74, .30, wide = 0.0) }

    /** Strings that ring along with the one he plucks. */
    val ZITHER get() = keys(36, 88, 4, 3.4) { note, touch -> plucked(note, 0.0, .46 + .16 * touch + high(note), .80 + high(note), .22, doubleArrayOf(.013, 12.0, 7.02, 19.02), halo = .2) }

    /** It buzzes against its bridge, over strings that hum along. */
    val SITAR get() = keys(42, 90, 4, 3.0) { note, touch -> plucked(note, -.8, .55 + .15 * touch + high(note), .80 + high(note), .12, doubleArrayOf(.011, 12.0, 7.02), halo = .3) }

    /** Small bells of glass, warm and nearly in tune with themselves. */
    val GLASS get() = keys(40, 96, 4, 3.6) { note, touch -> struck(note, .42, .40 + .06 * touch, .78, .28) }

    /** Wooden bars and soft mallets. */
    val MARIMBA get() = keys(40, 96, 4, 1.4) { note, touch -> struck(note, .9, .37 + .09 * touch, .46, .30) }

    /** Steel bars, as in a glockenspiel. */
    val STEEL_BARS get() = keys(48, 100, 4, 3.0) { note, touch -> struck(note, .776, .39 + .08 * touch, .72, .24) }

    private const val HARD = .9

    private fun kit(vararg pads: Pair<Double, (turn: Int) -> () -> Double>, turns: List<Int>, gains: List<Double>): Workshop = Workshop(
        pads.flatMapIndexed { pad, (seconds, drum) ->
            List(turns[pad]) { turn ->
                Take(pad, pad, 0, 127, 0, seconds, gains[pad]) {
                    val next = drum(turn)
                    Model { out -> next().let { out[0] = it; out[1] = it } }
                }
            }
        },
        drums = true,
    )

    /** The round one, with a kick that goes on and on. */
    val DEEP_KIT get() = kit(
        1.3 to { _ -> RoundKick(HARD, 52 / 48_000.0, .48, .66, 1.0, .35).let { { softClip(it.next() * 1.4) } } },
        .45 to { turn -> RoundSnare(HARD, 180 / 48_000.0, .55, .56, .62, 11 + turn)::next },
        .16 to { turn -> Metal(HARD, 210 / 48_000.0, .78, .26, .25, false, 21 + turn)::next },
        .75 to { turn -> Metal(HARD, 210 / 48_000.0, .76, .58, .25, false, 31 + turn)::next },
        turns = listOf(1, 4, 3, 2), gains = listOf(1.0, .75, .4, .4),
    )

    /** The hard one, for the dance floor. */
    val HARD_KIT get() = kit(
        .7 to { turn -> HardKick(HARD, 50 / 48_000.0, .62, .62, .25, .85, .45, 41 + turn)::next },
        .4 to { turn -> HardSnare(HARD, 190 / 48_000.0, .55, .50, .66, 51 + turn)::next },
        .14 to { turn -> Metal(HARD, 400 / 48_000.0, .84, .24, .45, true, 61 + turn)::next },
        .6 to { turn -> Metal(HARD, 400 / 48_000.0, .82, .56, .45, true, 71 + turn)::next },
        turns = listOf(1, 4, 3, 2), gains = listOf(1.0, .75, .4, .4),
    )
}
