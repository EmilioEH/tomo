package com.emilioeh.tomo.audio.modeled

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.hzOf
import com.emilioeh.tomo.audio.recorded.Strip
import com.emilioeh.tomo.audio.recorded.Strips
import com.emilioeh.tomo.audio.synth.makeNow
import com.emilioeh.tomo.contracts.GroovePart
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The instruments that Tomo works out as things that vibrate. */
class ModelsTest {
    private fun Strips.piece(strip: Strip, from: Int, frames: Int) = FloatArray(frames) { (at(strip, from + it, 0) + at(strip, from + it, 1)) / 2 }
    private fun FloatArray.power() = sqrt(sumOf { it.toDouble() * it } / size)

    /** How much of [hz] there is. */
    private fun FloatArray.tone(hz: Double): Double {
        var a = 0.0
        var b = 0.0
        for (i in indices) {
            val window = .5 - .5 * cos(2 * PI * i / size)
            a += this[i] * window * cos(2 * PI * hz * i / 48_000)
            b += this[i] * window * sin(2 * PI * hz * i / 48_000)
        }
        return hypot(a, b)
    }

    @Test
    fun there_are_a_few_for_every_part() = assertEquals(listOf(2, 1, 2, 3), GroovePart.entries.take(4).map { part -> made.count { it.part == part } })

    @Test
    fun every_note_and_every_pad_is_there_and_heard_at_once() {
        for ((sound, all) in strips) {
            if (sound.part == GroovePart.DRUMS) for (pad in 0..3) assertTrue(all.pads[pad].isNotEmpty(), "$sound $pad")
            else for (note in 21..108) for (velocity in listOf(1, 60, 100, 127)) assertNotNull(all.find(note, velocity), "$sound $note")
            for (strip in all.all) {
                val start = all.piece(strip, 0, 1_440)
                assertTrue(start.maxOf { abs(it) } > .05f, "$sound ${strip.root} starts late")
                assertTrue(all.piece(strip, strip.frames - 480, 480).power() < .003, "$sound ${strip.root} is cut off")
            }
        }
    }

    @Test
    fun they_are_in_tune() {
        for ((sound, all) in strips) if (sound.part != GroovePart.DRUMS) for (strip in all.all) {
            if (strip.root !in 34.0..88.0) continue
            val heard = all.piece(strip, 960, 24_000)
            val best = (-40..40 step 4).maxBy { heard.tone(hzOf(strip.root.toInt()) * 2.0.pow(it / 1_200.0)) }
            assertTrue(abs(best) <= 14, "$sound ${strip.root} is $best hundredths off")
        }
    }

    @Test
    fun neighbours_are_equally_loud() {
        for ((sound, all) in strips) if (sound.part != GroovePart.DRUMS) {
            val loud = all.all.filter { it.hardest == 127 && it.root in 34.0..76.0 }.map { all.piece(it, 0, 16_000).power() }
            for (i in 1 until loud.size) assertTrue(abs(6.02 * log2(loud[i] / loud[i - 1])) < 4, "$sound: ${loud.map { (it * 1_000).toInt() }}")
        }
    }

    @Test
    fun a_model_plays_the_same_every_time_and_its_hits_differ() {
        val again = Models.HARD_KIT.let { shop -> shop.pack(shop.takes.indices.map(shop::play)) }
        val first = strips.getValue(PartSound.HARD_KIT)
        assertEquals(first.pcm.capacity(), again.pcm.capacity())
        assertTrue((0 until first.pcm.capacity()).all { first.pcm.get(it) == again.pcm.get(it) })
        val snares = first.pads[1][0]
        assertTrue(snares.size > 1 && !first.piece(snares[0], 0, 4_800).contentEquals(first.piece(snares[1], 0, 4_800)))
    }

    private companion object {
        val made = PartSound.entries.filter { it.pack?.made == true }
        val strips by lazy { made.associateWith { it.pack!!.apply { makeNow() }.strips!! } }
    }
}
