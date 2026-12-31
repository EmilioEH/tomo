package com.emilioeh.tomo.groove

import com.emilioeh.tomo.audio.groove.PartSound
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.DrumVoice.CLAP
import com.emilioeh.tomo.contracts.DrumVoice.CLOSED_HAT
import com.emilioeh.tomo.contracts.DrumVoice.KICK
import com.emilioeh.tomo.contracts.DrumVoice.SNARE
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.OwnSound
import com.emilioeh.tomo.fakes.InMemoryOwnSoundStore
import com.emilioeh.tomo.fxsample.MySound
import com.emilioeh.tomo.recording
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

private val PART = GroovePart.DRUMS

/** He makes a kit, drum by drum. */
@OptIn(ExperimentalCoroutinesApi::class)
class KitModelTest {
    private class All(val scope: TestScope) : KitPlace {
        val store = InMemoryOwnSoundStore()
        val on = mutableMapOf<GroovePart, OwnKit>()
        val heard = mutableListOf<Pair<GroovePart, DrumVoice>>()
        val said = mutableListOf<String>()
        val sounds = MutableList<MySound?>(16) { null }
        var base = PartSound.DRUM_KIT
        var holds: (() -> Unit)? = null
        var slow = false
        var time = 1_000L
        val model = KitModel(this, store, scope.backgroundScope, UnconfinedTestDispatcher(scope.testScheduler), { _, then -> if (slow) holds = then else then() }, { sounds }, { time }, said::add)
        val ui get() = model.state.value
        val his get() = assertNotNull(on[PART])
        fun later() = scope.testScheduler.advanceTimeBy(5_000)
        suspend fun kept(): List<OwnSound> { later(); return store.all.first() }
        override fun kitOn(part: GroovePart) = on[part]
        override fun baseOf(part: GroovePart) = on[part]?.let { PartSound.named(GroovePart.DRUMS, it.own.sound) } ?: base
        override fun put(part: GroovePart, kit: OwnKit) { on[part] = kit }
        override fun hear(part: GroovePart, drum: DrumVoice) { heard += part to drum }
    }

    private fun test(body: suspend All.() -> Unit) = runTest(UnconfinedTestDispatcher()) { All(this).body() }

    @Test
    fun this_hat_with_this_bass_drum() = test {
        base = PartSound.HIP_HOP_KIT
        model.open(PART)
        assertTrue(kept().isEmpty() && on.isEmpty(), "looking changes nothing")
        model.pick(DrumOf(PartSound.TRAP_KIT, KICK))
        assertEquals(PART to KICK, heard.last())
        model.choose(CLOSED_HAT)
        model.pick(DrumOf(PartSound.JAZZ_KIT, CLOSED_HAT))
        assertEquals(listOf(PartSound.TRAP_KIT, PartSound.HIP_HOP_KIT, PartSound.JAZZ_KIT, PartSound.HIP_HOP_KIT), his.kit.pads.map { it.kit })
        assertEquals("Kit 1", his.name)
        val kit = kept().single()
        assertEquals(his.own, kit, "kept by itself, and once")
        assertEquals(listOf(kit), ui.kept)
    }

    @Test
    fun a_slow_kit_waits_and_the_last_pick_counts() = test {
        model.open(PART)
        slow = true
        model.pick(DrumOf(PartSound.JAZZ_KIT, KICK))
        assertEquals(DrumOf(PartSound.JAZZ_KIT, KICK), ui.opening)
        assertNull(on[PART])
        val first = holds!!
        model.pick(DrumOf(PartSound.LO_FI_KIT, KICK))
        val second = holds!!
        first()
        assertNull(on[PART])
        second()
        assertNull(ui.opening)
        assertEquals(PartSound.LO_FI_KIT, his.kit.pads[0].kit)
    }

    @Test
    fun his_sound_goes_in_as_it_is_and_is_kept_with_the_kit() = test {
        val door = recording(2)
        sounds[3] = MySound("Door", SampleEdits(door, 1_000, 30_000, pitchCents = 200))
        model.open(PART)
        model.choose(SNARE)
        model.pick(3)
        model.choose(CLAP)
        model.pick(3)
        sounds[3] = null // he erases it
        val kit = kept().single()
        assertEquals(listOf("own-1", "own-1"), kit.pads.map { it.sample!!.pcm }, "one recording for both")
        assertEquals(listOf("Door", "Door"), kit.pads.map { it.sample!!.name })
        assertEquals(setOf("own-1"), store.pcm(kit.id).keys)

        on.clear()
        model.use(GroovePart.SIXTH, kit)
        later()
        val pad = on[GroovePart.SIXTH]!!.kit.pads[1].sample!!
        assertEquals(listOf(1_000, 30_000, 200), listOf(pad.start, pad.end, pad.pitchCents))
    }

    @Test
    fun a_drum_is_as_loud_as_the_one_it_replaces_and_he_can_change_that() = test {
        sounds[0] = MySound("Quiet", SampleEdits(recording(1)))
        model.open(PART)
        model.choose(SNARE)
        model.pick(0)
        val even = his.kit.pads[1].level
        model.setLoudness(SNARE, .5f)
        assertEquals(even / 2, his.kit.pads[1].level, .01f)
        assertEquals(even / 2, his.own.pads.single().level, .01f)
        assertEquals(.5f, ui.loudness[SNARE])
        model.pick(DrumOf(PartSound.DRUM_KIT, SNARE))
        assertEquals(.5f, his.kit.pads[1].level, .01f, "how loud he made it goes for the next one, too")
        model.close()
        model.open(PART)
        assertEquals(.5f, ui.loudness.getValue(SNARE), .02f, "and he finds it again")
    }

    @Test
    fun copies_names_and_deleting() = test {
        model.open(PART)
        model.pick(DrumOf(PartSound.TRAP_KIT, KICK))
        later()
        model.rename("  Thump ")
        assertEquals(listOf("Thump"), kept().map { it.name })
        time = 2_000
        model.copy()
        assertEquals(listOf("Thump 2", "Thump"), kept().map { it.name })
        model.pick(DrumOf(PartSound.LO_FI_KIT, KICK))
        val (copy, first) = kept()
        assertEquals("LO_FI_KIT", copy.pads.single().kit)
        assertEquals("TRAP_KIT", first.pads.single().kit, "the first one is as it was")
        model.delete(copy)
        assertEquals(listOf(first), kept())
        assertEquals(PartSound.LO_FI_KIT, his.kit.pads[0].kit, "the song still has it")
        time = 3_000
        model.choose(SNARE)
        model.pick(DrumOf(PartSound.TRAP_KIT, SNARE))
        assertEquals(listOf("Thump 2", "Thump"), kept().map { it.name }, "going on with it makes a new one")
    }

    @Test
    fun a_song_that_went_another_way_never_changes_the_kept_one() = test {
        model.open(PART)
        model.pick(DrumOf(PartSound.TRAP_KIT, KICK))
        val old = his
        later()
        model.pick(DrumOf(PartSound.JAZZ_KIT, KICK)) // in another song
        val kept = kept().single()
        assertEquals("JAZZ_KIT", kept.pads.single().kit)
        on[PART] = old // back in the first song
        time = 5_000
        model.choose(CLAP)
        model.pick(DrumOf(PartSound.LO_FI_KIT, CLAP))
        val now = kept()
        assertEquals(listOf("Kit 1b", "Kit 1"), now.map { it.name })
        assertEquals(kept, now[1])
        assertNotEquals(old.own.id, his.own.id)
    }
}
