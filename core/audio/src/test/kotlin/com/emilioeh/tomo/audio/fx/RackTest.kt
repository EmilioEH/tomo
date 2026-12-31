package com.emilioeh.tomo.audio.fx

import com.emilioeh.tomo.audio.RATE
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.rmsDb
import kotlin.math.PI
import com.emilioeh.tomo.audio.strengthAt
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RackTest {
    /** Chords, a kick and a hat: something like a loop. */
    private fun loop(seconds: Double): FloatArray {
        val random = Random(1)
        return FloatArray((seconds * RATE).toInt()) { i ->
            val t = i.toDouble() / RATE
            val beat = t % .5
            val chord = listOf(130.8, 261.6, 329.6, 392.0).sumOf { sin(2 * PI * it * t) } * .06 * exp(-(t % 2.0) * .8)
            val kick = sin(2 * PI * 55 * beat) * exp(-beat * 14) * .35
            val hat = random.nextDouble(-1.0, 1.0) * exp(-(t % .25) * 70) * .08
            (chord + kick + hat).toFloat()
        }
    }

    private fun Rack.run(sound: FloatArray, block: Int = 128, each: (Int) -> Unit = {}): FloatArray {
        val out = sound.copyOf()
        val left = FloatArray(block)
        val right = FloatArray(block)
        for (at in 0..out.size - block step block) {
            each(at)
            out.copyInto(left, 0, at, at + block)
            out.copyInto(right, 0, at, at + block)
            process(left, right, block, 24_000.0)
            left.copyInto(out, at)
        }
        return out
    }

    private fun rack(vararg knobs: Pair<FxKnob, Float>) = Rack().apply { knobs.forEach { (k, v) -> set(k, v) }; settle(24_000.0) }
    private fun rack(preset: FxPreset) = rack(*preset.knobs.toList().toTypedArray())

    @Test
    fun clean_preset_changes_nothing() {
        val sound = loop(2.0)
        assertContentEquals(sound, rack(FxPreset.CLEAN).run(sound))
        assertContentEquals(sound, Rack().run(sound), "and that is how it starts")
    }

    @Test
    fun delay_times_at_120() {
        val expected = mapOf(EchoTime.EIGHTH to 12_000, EchoTime.DOTTED_EIGHTH to 18_000, EchoTime.QUARTER to 24_000, EchoTime.DOTTED_QUARTER to 36_000, EchoTime.HALF to 48_000)
        for ((time, frames) in expected) {
            val tick = FloatArray(128 * 400).also { it[0] = .8f }
            val out = rack(FxKnob.ECHO to .5f, FxKnob.ECHO_TIME to time.knob).run(tick)
            assertEquals(frames, (1 until out.size).maxBy { abs(out[it]) }, "$time")
            assertEquals(0f, out.peak(1, frames - 4) .let { if (it < 1e-6f) 0f else it })
        }
        EchoTime.entries.forEach { assertEquals(it, EchoTime.of(it.knob)) }
    }

    @Test
    fun a_new_tempo_glides_the_echo() {
        val rack = rack(FxKnob.ECHO to .6f)
        val left = FloatArray(128); val right = FloatArray(128)
        var last = 0f; var most = 0f
        for (block in 0 until 1_500) {
            for (i in 0 until 128) { left[i] = (.2 * sin(2 * PI * 200 * (block * 128 + i) / RATE)).toFloat(); right[i] = left[i] }
            rack.process(left, right, 128, if (block < 500) 24_000.0 else 21_000.0)
            for (i in 0 until 128) { if (block > 0) most = maxOf(most, abs(left[i] - last)); last = left[i] }
        }
        assertTrue(most < .2 * 2 * PI * 200 / RATE * 3.5, "$most")
    }

    @Test
    fun presets_are_within_3_dB_of_each_other() {
        val sound = loop(8.0)
        val loud = FxPreset.entries.associateWith { rack(it).run(sound).rmsDb(2 * RATE, 8 * RATE) }
        assertTrue(loud.values.max() - loud.values.min() < 3, "$loud")
    }

    @Test
    fun every_knob_at_both_ends_is_stable() {
        val sound = loop(20.0)
        for (ends in 0 until 32) {
            val rack = rack(
                FxKnob.FILTER to (ends and 1).toFloat(), FxKnob.RESONANCE to (ends shr 1 and 1).toFloat(), FxKnob.WARMTH to (ends shr 2 and 1).toFloat(),
                FxKnob.PUNCH to (ends shr 3 and 1).toFloat(), FxKnob.ECHO to (ends shr 4 and 1).toFloat(), FxKnob.SPACE to (ends shr 4 and 1).toFloat(),
            )
            val out = rack.run(sound)
            assertTrue(out.all { it.isFinite() })
            val early = out.rmsDb(4 * RATE, 10 * RATE)
            val late = out.rmsDb(14 * RATE, 20 * RATE)
            assertTrue(late < early + 1.5 && out.peak() < 4f, "$ends: $early then $late, peak ${out.peak()}")
        }
        // And a whole minute with everything up.
        val all = rack(*FxKnob.entries.map { it to 1f }.toTypedArray())
        repeat(3) { assertTrue(all.run(sound).peak() < 4f) }
    }

    @Test
    fun turning_a_knob_does_not_click() {
        val tone = FloatArray(128 * 1_200) { (.3 * sin(2 * PI * 220 * it / RATE)).toFloat() }
        val step = .3f * 2 * PI.toFloat() * 220 / RATE
        for (knob in listOf(FxKnob.FILTER, FxKnob.RESONANCE, FxKnob.WARMTH, FxKnob.PUNCH, FxKnob.ECHO, FxKnob.SPACE)) {
            val rack = rack(FxKnob.FILTER to if (knob == FxKnob.RESONANCE) .3f else .5f)
            var on = false
            val out = rack.run(tone) { at -> if (at % (128 * 200) == 0 && at > 0) { on = !on; rack.set(knob, if (on) 1f else if (knob == FxKnob.FILTER) .5f else 0f) } }
            val most = (200 until out.size).maxOf { abs(out[it] - out[it - 1]) }
            assertTrue(most < step * 5, "$knob: $most against $step")
        }
    }

    @Test
    fun tails_ring_out_after_stop() {
        val sound = loop(2.0).copyOf(RATE * 12)
        for (knob in listOf(FxKnob.ECHO, FxKnob.SPACE)) {
            val rack = rack(knob to .7f)
            val out = rack.run(sound) { if (it == 128 * 760) rack.set(knob, 0f) } // turned down after the sound stopped
            assertTrue(out.peak(RATE * 5 / 2, RATE * 3) > .003f, "$knob rings on")
            assertTrue(out.peak(RATE * 11, RATE * 12) < 1e-3f, "$knob ends")
        }
    }

    @Test
    fun dark_and_bright_do_what_they_say() {
        fun through(turn: Float, hz: Double) = rack(FxKnob.FILTER to turn).run(FloatArray(RATE) { (.3 * sin(2 * PI * hz * it / RATE)).toFloat() }).rmsDb(RATE / 2, RATE - 200)
        assertTrue(through(.1f, 4_000.0) < through(.5f, 4_000.0) - 12)
        assertTrue(abs(through(.1f, 80.0) - through(.5f, 80.0)) < 3)
        assertTrue(through(.9f, 80.0) < through(.5f, 80.0) - 12)
        assertTrue(abs(through(.9f, 6_000.0) - through(.5f, 6_000.0)) < 3)
    }

    // ---- Emilio on build 20: "when I turn on a preset effect it sounds all warbly and messed up"

    private fun tones(seconds: Double, vararg hz: Double, loud: Double = .5) = FloatArray((seconds * RATE).toInt()) { i -> (hz.sumOf { sin(2 * PI * it * i / RATE) } * loud / hz.size).toFloat() }

    /** Pitch in cents beside [hz], and loudness, 50 times a second. */
    private fun FloatArray.waver(hz: Double, from: Int, to: Int): List<Pair<Double, Double>> {
        val hop = RATE / 50
        val window = hop * 3
        fun at(start: Int): Pair<Double, Double> {
            var re = 0.0; var im = 0.0
            for (i in 0 until window) {
                val v = this[start + i] * (.5 - .5 * cos(2 * PI * i / window))
                re += v * cos(2 * PI * hz * (start + i) / RATE); im -= v * sin(2 * PI * hz * (start + i) / RATE)
            }
            return hypot(re, im) to atan2(im, re)
        }
        val points = (from until to - window step hop).map(::at)
        return points.zipWithNext { (_, before), (loud, now) ->
            var turn = now - before
            if (turn > PI) turn -= 2 * PI else if (turn < -PI) turn += 2 * PI
            1_200 * ln(1 + turn / (2 * PI) * 50 / hz) / ln(2.0) to 20 * log10(loud)
        }
    }

    @Test
    fun a_held_note_stays_in_tune_and_steady_in_every_preset() {
        for (preset in FxPreset.entries) {
            val out = rack(preset).run(tones(14.0, 440.0))
            val heard = out.waver(440.0, RATE * 9, RATE * 14 - 128)
            val cents = heard.maxOf { abs(it.first) }
            val swing = heard.maxOf { it.second } - heard.minOf { it.second }
            assertTrue(cents < 4, "$preset bends it by $cents cents")
            assertTrue(swing < 3, "$preset makes it swell by $swing dB")
        }
    }

    /** Distortion puts new tones beside the ones that are played, and those are not in any key. The jam comes in as loud as it really does. */
    @Test
    fun notes_together_make_no_new_ones_in_any_preset_without_distortion() {
        // Distortion makes new ones, so where he picks it they belong to it. `DirtTest` says how loud they may be.
        for (preset in FxPreset.entries.filter { it.knobs.getValue(FxKnob.DIRT) == 0f }) for ((low, high) in listOf(220.0 to 311.0, 65.0 to 392.0)) {
            val out = rack(preset).run(tones(6.0, low, high, loud = 1.8))
            fun at(hz: Double) = out.strengthAt(hz, RATE * 4, RATE * 6 - 128)
            val new = listOf(high - low, high + low, 2 * high - low, 2 * high + low, high - 2 * low, high + 2 * low, 3 * low, 3 * high).filter { it > 30 }.map(::at)
            val added = 20 * log10(new.max() / minOf(at(low), at(high)))
            assertTrue(added < -40, "$preset adds a tone only ${-added} dB below $low and $high")
        }
    }

    @Test
    fun echoes_stay_in_tune_when_he_goes_to_another_preset() {
        for (from in FxPreset.entries) for (to in FxPreset.entries) {
            val rack = rack(from)
            val sound = tones(6.0, 440.0).also { it.fill(0f, RATE * 2, it.size) }
            for (i in 0 until 2_000) sound[RATE * 2 - 1 - i] *= i / 2_000f
            val out = rack.run(sound) { at -> if (at == RATE * 2) to.knobs.forEach { (knob, value) -> rack.set(knob, value) } }
            // What rings between 0.1 and 1.6 seconds later: the tone, and not some other one.
            fun most(hz: Iterable<Int>) = hz.maxOf { out.strengthAt(it.toDouble(), RATE * 21 / 10, RATE * 36 / 10) }
            val right = most(436..444)
            if (right + most(200..900 step 10) > .004) assertTrue(most((200..400 step 2) + (480..900 step 2)) < right / 3, "$from to $to")
        }
    }

    @Test
    fun presets_sound_different_from_each_other() {
        val sound = loop(8.0)
        val all = FxPreset.entries.associateWith { rack(it).run(sound) }
        for ((a, x) in all) for ((b, y) in all) if (a < b) {
            val off = FloatArray(x.size) { x[it] - y[it] }.rmsDb(2 * RATE, 8 * RATE) - x.rmsDb(2 * RATE, 8 * RATE)
            assertTrue(off > -14, "$a and $b differ by only $off dB")
        }
    }
}
