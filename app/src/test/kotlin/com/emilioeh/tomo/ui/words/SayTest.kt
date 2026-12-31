package com.emilioeh.tomo.ui.words

import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.groove.StepSize
import com.emilioeh.tomo.groove.chordsOf
import com.emilioeh.tomo.groove.lanesOf
import com.emilioeh.tomo.groove.padsOf
import com.emilioeh.tomo.play.Flavor
import com.emilioeh.tomo.play.Key
import com.emilioeh.tomo.play.Scale
import com.emilioeh.tomo.play.feelingsOf
import com.emilioeh.tomo.play.name
import com.emilioeh.tomo.play.padsFor
import com.emilioeh.tomo.play.with
import kotlin.test.Test
import kotlin.test.assertEquals

class SayTest {
    private val keys = Scale.entries.flatMap { scale -> (0..11).map { Key(it, scale) } }

    @Test
    fun switched_off_every_word_is_the_one_it_was() {
        for (key in keys) {
            val say = Say(key = key)
            for (chord in chordsOf(key)) for (flavor in listOf(null) + Flavor.entries) chord.copy(quality = chord.quality.with(flavor)).let {
                assertEquals(it.name, say.chord(it))
                assertEquals(it.name, say.onPad(it))
            }
            for (part in GroovePart.entries.take(5)) {
                for (lane in lanesOf(part, key)) assertEquals(lane.label, say.row(lane))
                for (lane in padsOf(part, key, Flavor.NINTH) { "Mic $it" }) assertEquals(lane.label, say.pad(lane))
            }
        }
        for (flavor in Flavor.entries) assertEquals(flavor.word, Say().flavor(flavor))
        for (size in StepSize.entries) assertEquals(size.title, Say().steps(size))
        assertEquals("Kick", Say().drum("Kick"))
        assertEquals("Sunny", Say().path("Sunny"))
    }

    @Test
    fun the_eight_pads_feel_the_same_in_every_key() {
        for (key in keys) assertEquals(
            if (key.scale == Scale.MAJOR) listOf("Lift", "Home", "Reach", "Bold", "Drift", "Sigh", "Hush", "Almost") else listOf("Lift", "Bright", "Reach", "Bold", "Drift", "Home", "Hush", "Lean"),
            chordsOf(key).map(Say(true, key)::onPad), key.name,
        )
    }

    @Test
    fun a_flavor_is_on_its_button_and_not_on_the_pad() {
        val say = Say(true, Key(0, Scale.MAJOR))
        for (flavor in Flavor.entries) for (part in listOf(GroovePart.RHYTHM, GroovePart.BASS)) {
            val words = padsOf(part, say.key, flavor) { null }.map(say::pad)
            assertEquals(listOf("Lift", "Home"), words.take(2), "$flavor on $part")
        }
        val home = chordsOf(say.key)[1]
        assertEquals(listOf("Floaty Home", "Sweet Home", "Bluesy Home", "Sparkly Home"), Flavor.entries.map { say.chord(home.copy(quality = home.quality.with(it))) })
        // It is the last pad already.
        assertEquals("Almost", say.chord(chordsOf(say.key)[2].let { it.copy(quality = it.quality.with(Flavor.SEVENTH)) }))
    }

    @Test
    fun jazz_keeps_its_names_and_so_do_single_notes() {
        for (key in keys) for (feeling in feelingsOf(key.scale)) {
            val pads = padsFor(feeling.steps, key)
            assertEquals(pads.map { it.name }, pads.map(Say(true, key, jazz = true)::onPad))
        }
        val key = Key(7, Scale.MAJOR)
        assertEquals(lanesOf(GroovePart.LEAD, key).map { it.label }, lanesOf(GroovePart.LEAD, key).map(Say(true, key)::row))
    }
}
