package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.assertMakesNoObjects
import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import com.emilioeh.tomo.audio.strengthAt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Distortion by itself. How loud whole tracks come out of it is in `PresetsInAJamTest`. */
class DirtTest {
    private val second = 48_000
    private fun tones(vararg hz: Double, frames: Int = second * 2, loud: Float = .3f) = FloatArray(frames) { i -> hz.sumOf { sin(2 * PI * it * i / second) }.toFloat() * loud / hz.size }

    private fun through(kind: DirtKind, much: Float, left: FloatArray, right: FloatArray = left.copyOf(), piece: Int = 200, dirt: Dirt = Dirt()): Pair<FloatArray, FloatArray> {
        dirt.kind = kind
        dirt.much.target = much
        dirt.settle()
        val l = left.copyOf()
        val r = right.copyOf()
        val a = FloatArray(piece)
        val b = FloatArray(piece)
        for (from in 0 until l.size - piece + 1 step piece) {
            l.copyInto(a, 0, from, from + piece)
            r.copyInto(b, 0, from, from + piece)
            dirt.process(a, b, piece)
            a.copyInto(l, from)
            b.copyInto(r, from)
        }
        return l to r
    }

    private fun db(x: Double) = 20 * log10(x + 1e-12)

    /** How far below the note its own overtones are, and everything that is none of them. */
    private fun dirtOf(out: FloatArray, hz: Double): Pair<Double, Double> {
        val from = second
        val to = from + second / 2
        val own = out.strengthAt(hz, from, to)
        var over = 0.0
        for (k in 2..20) if (hz * k < 20_000) over += out.strengthAt(hz * k, from, to).let { it * it }
        // At 48 kHz whatever folds back lies on this grid.
        val grid = generateSequence(48_000 to hz.toInt()) { (a, b) -> b to a % b }.first { it.second == 0 }.first
        var wrong = 0.0
        for (at in grid until 20_000 step grid) if (at % hz.toInt() != 0) wrong = maxOf(wrong, out.strengthAt(at.toDouble(), from, to))
        return db(kotlin.math.sqrt(over)) - db(own) to db(wrong) - db(own)
    }

    @Test
    fun more_is_dirtier_and_high_notes_get_no_tones_that_nobody_plays() {
        for (kind in listOf(DirtKind.CRUNCH, DirtKind.FUZZ)) for (hz in listOf(440.0, 1_320.0, 2_640.0)) {
            val steps = listOf(.05f, .3f, .6f, 1f).map { dirtOf(through(kind, it, tones(hz)).first, hz) }
            for ((less, more) in steps.zipWithNext()) assertTrue(more.first > less.first - 1, "$kind at $hz: $steps")
            assertTrue(steps.last().first > steps.first().first + 5, "$kind at $hz: $steps")
            assertTrue(steps.all { it.second < -45 }, "$kind at $hz: $steps")
        }
        assertTrue(dirtOf(through(DirtKind.CRUNCH, .05f, tones(440.0)).first, 440.0).first < -24, "a little is little")
        // Here such tones are what he asks for, but in the lower half the note stays far above them.
        val (_, wrong) = dirtOf(through(DirtKind.CRUSHED, .5f, tones(440.0)).first, 440.0)
        assertTrue(wrong in -50.0..-28.0, "$wrong")
    }

    @Test
    fun a_chord_keeps_its_notes() {
        val chord = doubleArrayOf(hzOf(60), hzOf(64), hzOf(67))
        val between = listOf(hzOf(61), hzOf(62), hzOf(63), hzOf(65), hzOf(66), 2 * chord[0] - chord[1], 2 * chord[1] - chord[0], chord[0] + chord[1] - chord[2], chord[0] - chord[1] + chord[2])
        for (kind in DirtKind.entries) for ((much, below) in listOf(.15f to 14, .35f to 10, .5f to 10, 1f to 7)) {
            val out = through(kind, much, tones(*chord)).first
            val notes = chord.map { db(out.strengthAt(it, second, second * 2)) }
            assertTrue(notes.max() - notes.min() < 2, "$kind $much $notes")
            val others = between.maxOf { db(out.strengthAt(it, second, second * 2)) }
            assertTrue(others < notes.min() - below, "$kind $much $notes and $others")
        }
    }

    /** What it sounds like is not a matter of how loud the track is, and it comes out as loud as it went in. */
    @Test
    fun it_gets_dirtier_and_not_louder_wherever_the_loudness_stands() {
        for (kind in DirtKind.entries) for (much in listOf(.1f, .5f, 1f)) {
            val loud = tones(220.0, 277.2, 329.6)
            val out = through(kind, much, loud).first
            assertTrue(abs(out.rmsDb(second, second * 2) - loud.rmsDb(second, second * 2)) < 2.5, "$kind $much")
            assertTrue(out.peak(second) < loud.peak() * 1.6f, "$kind $much")
            val soft = through(kind, much, FloatArray(loud.size) { loud[it] / 32 }).first
            for (i in second until loud.size) assertEquals(out[i], soft[i] * 32, .01f, "$kind $much")
        }
    }

    @Test
    fun a_bass_keeps_its_lowest_tone() {
        val bass = tones(41.2, loud = .5f)
        for (kind in DirtKind.entries) for (much in listOf(.3f, 1f)) {
            val out = through(kind, much, bass).first
            val lost = db(bass.strengthAt(41.2, second, second * 2)) - db(out.strengthAt(41.2, second, second * 2))
            assertTrue(abs(lost) < 2.5, "$kind $much loses $lost dB")
            assertTrue(out.strengthAt(41.2 * 3, second, second * 2) > .002 || kind == DirtKind.CRUSHED, "and gets overtones for a small speaker")
        }
    }

    @Test
    fun at_rest_nothing_changes_and_both_sides_that_are_the_same_stay_so() {
        val sound = tones(300.0, 401.0)
        assertContentEquals(sound, through(DirtKind.FUZZ, 0f, sound).first)
        val (l, r) = through(DirtKind.FUZZ, .7f, sound)
        assertContentEquals(l, r)
        // The right side goes its own way in the middle, and nothing jumps there.
        val other = FloatArray(sound.size) { if (it < second) sound[it] else sound[it] * (1 - minOf(.5f, (it - second) / 9_600f)) }
        val (left, right) = through(DirtKind.CRUNCH, .7f, sound, other)
        for (i in 0 until second / 200 * 200) assertEquals(left[i], right[i])
        for (i in second until second + 2_000) assertTrue(abs(right[i] - right[i - 1]) < .12f)
    }

    /** The phone asks for as many frames as it likes. */
    @Test
    fun pieces_of_any_length_sound_the_same() {
        val sound = tones(110.0, 277.0, 659.0)
        for (kind in DirtKind.entries) {
            val out = through(kind, .6f, sound, piece = 192).first
            for (piece in listOf(1, 7, 100, 256)) {
                val other = through(kind, .6f, sound, piece = piece).first
                val apart = FloatArray(second) { out[second / 2 + it] - other[second / 2 + it] }.rmsDb() - out.rmsDb()
                assertTrue(apart < -35, "$kind in pieces of $piece: $apart dB")
            }
        }
    }

    @Test
    fun turning_it_and_changing_its_kind_never_clicks() {
        val sound = tones(110.0, 165.0, loud = .4f)
        val steepest = DirtKind.entries.maxOf { kind -> through(kind, 1f, sound).first.let { out -> (second until out.size).maxOf { abs(out[it] - out[it - 1]) } } }
        val dirt = Dirt()
        val out = sound.copyOf()
        val a = FloatArray(200)
        var step = 0
        for (from in 0 until out.size - 199 step 200) {
            if (from % 4_800 == 0) {
                dirt.much.target = listOf(0f, 1f, .2f, .6f, 0f, .9f)[step % 6]
                if (step % 2 == 0) dirt.kind = DirtKind.entries[step / 2 % 3]
                step++
            }
            out.copyInto(a, 0, from, from + 200)
            dirt.process(a, a.copyOf(), 200)
            a.copyInto(out, from)
        }
        val jump = (1 until out.size).maxOf { abs(out[it] - out[it - 1]) }
        assertTrue(jump < steepest * 1.3f, "$jump, and $steepest when it stands still")
        assertTrue(out.all { it.isFinite() })
    }

    /** A recording has a little hiss under it. When its note is gone, the hiss must not come up. */
    @Test
    fun the_end_of_a_note_is_not_full_of_hiss() {
        val random = Random(1)
        val note = FloatArray(second * 4) { i -> val t = i / 48_000.0; (sin(2 * PI * 220 * t) * exp(-t * 4) * .4 + random.nextDouble(-1.0, 1.0) * .0001).toFloat() }
        val out = through(DirtKind.FUZZ, 1f, note).first
        assertTrue(out.rmsDb(second * 3, second * 4) < out.rmsDb(0, second) - 38, "${out.rmsDb(0, second)} and ${out.rmsDb(second * 3, second * 4)}")
    }

    @Test
    fun it_makes_no_objects() {
        val dirt = Dirt()
        val random = Random(3)
        val l = FloatArray(128) { random.nextFloat() - .5f }
        val r = FloatArray(128) { random.nextFloat() - .5f }
        val a = FloatArray(128)
        val b = FloatArray(128)
        assertMakesNoObjects(1_000, notCounted = { if (it % 100 == 0) { dirt.kind = DirtKind.entries[it / 100 % 3]; dirt.much.target = it / 100 % 4 / 3f } }) {
            l.copyInto(a)
            r.copyInto(b)
            dirt.process(a, b, 128)
        }
    }
}
