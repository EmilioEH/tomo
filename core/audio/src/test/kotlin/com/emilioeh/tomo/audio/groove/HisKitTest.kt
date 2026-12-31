package com.emilioeh.tomo.audio.groove

import com.emilioeh.tomo.audio.DrumVoices
import com.emilioeh.tomo.audio.ShapedSound
import com.emilioeh.tomo.audio.peak
import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.audio.mixdown
import com.emilioeh.tomo.audio.strengthAt
import com.emilioeh.tomo.audio.tape.Desk
import com.emilioeh.tomo.audio.tape.SetTapePlaying
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.DrumVoice.CLAP
import com.emilioeh.tomo.contracts.DrumVoice.CLOSED_HAT
import com.emilioeh.tomo.contracts.DrumVoice.KICK
import com.emilioeh.tomo.contracts.DrumVoice.SNARE
import com.emilioeh.tomo.contracts.GrooveNote
import com.emilioeh.tomo.contracts.GroovePart
import com.emilioeh.tomo.contracts.GroovePattern
import com.emilioeh.tomo.contracts.GrooveTake
import com.emilioeh.tomo.contracts.JamKey
import com.emilioeh.tomo.contracts.PcmSource
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A kit with drums from several kits and sounds of his. Each pretend kit has a tone of its own for every drum. */
class HisKitTest {
    private val hz = mapOf(PartSound.ACOUSTIC_KIT to 1_000, PartSound.TRAP_KIT to 2_000, PartSound.JAZZ_KIT to 3_000)

    /** Drum N is a tone N hundred hertz over the kit's own, half a second long, and N times as loud. */
    @BeforeTest
    fun fill() = hz.forEach { (kit, base) ->
        val pcm = ByteBuffer.allocateDirect(112_400 * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (i in 0 until 24) pcm.put(480 + i, 26_000)
        for (drum in 0..3) for (i in 0 until 24_000) pcm.put(4_800 + drum * 24_000 + i, (3_000 * (drum + 1) * sin(2 * PI * (base + drum * 100) * i / 48_000)).toInt().toShort())
        val hits = (0..3).joinToString("") { "hit $it 127 ${4_800 + it * 24_000} 24000\n" }
        assertTrue(kit.pack!!.fill("kit${if (kit == PartSound.JAZZ_KIT) "" else " chokes"}\nwhole 1 110000 480\n$hits", pcm))
    }

    @AfterTest
    fun forget() = hz.keys.forEach { it.pack!!.forget() }

    private fun tone(hz: Double, loud: Double = .3, frames: Int = 24_000) = SampleEdits(Sound.of(object : PcmSource {
        override val channels = 1
        override val frames = frames
        override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
            for (i in startFrame until startFrame + frameCount) dest.put((loud * 32_767 * sin(2 * PI * hz * i / 48_000)).toInt().toShort())
            return frameCount
        }
    })!!)

    private fun kit(vararg pads: KitPad) = HisKit(pads.toList() + DrumVoice.entries.drop(pads.size).map { KitPad(PartSound.ACOUSTIC_KIT, it) })
    private fun DrumVoices.play(frames: Int = 9_600) = FloatArray(frames).also { out ->
        val a = FloatArray(128); val b = FloatArray(128)
        for (at in 0 until frames step 128) { a.fill(0f); b.fill(0f); render(a, b, 128); for (i in 0 until minOf(128, frames - at)) out[at + i] = a[i] }
    }
    private fun FloatArray.has(hz: Int) = strengthAt(hz.toDouble(), 0, 9_600) > .02

    @Test
    fun each_drum_is_from_where_he_took_it() {
        val his = kit(KitPad(PartSound.TRAP_KIT, KICK), KitPad(PartSound.JAZZ_KIT, CLAP), KitPad(tone(5_000.0)))
        for ((drum, wanted) in mapOf(KICK to 2_000, SNARE to 3_300, CLOSED_HAT to 5_000, CLAP to 1_300)) {
            val drums = DrumVoices().apply { use(PartSound.ACOUSTIC_KIT.kit, his = his); hit(drum, 100) }
            val heard = drums.play()
            assertTrue(heard.has(wanted), "$drum")
            for (other in listOf(1_000, 1_100, 1_200, 1_300, 2_000, 3_300, 5_000) - wanted) assertTrue(!heard.has(other), "$drum has no $other")
            drums.use(PartSound.ACOUSTIC_KIT.kit)
            drums.play(30_000)
            drums.hit(drum, 100)
            assertTrue(drums.play().has(1_000 + drum.ordinal * 100), "without his kit it is the plain one again")
        }
    }

    @Test
    fun a_closed_hat_ends_the_open_one_from_another_kit_and_nothing_else_does() {
        val open = KitPad(PartSound.TRAP_KIT, CLAP)
        fun rings(closer: KitPad, last: KitPad = open): Boolean {
            val drums = DrumVoices().apply { use(null, his = kit(KitPad(PartSound.JAZZ_KIT, KICK), KitPad(PartSound.JAZZ_KIT, SNARE), closer, last)); hit(CLAP, 100); play(2_048); hit(CLOSED_HAT, 100); hit(KICK, 100) }
            return drums.play().copyOfRange(4_096, 9_600).let { it.strengthAt(2_300.0, 0, 5_504) > .02 }
        }
        assertTrue(!rings(KitPad(PartSound.ACOUSTIC_KIT, CLOSED_HAT)))
        assertTrue(!rings(KitPad(PartSound.DRUM_KIT, CLOSED_HAT)), "Tomo's own closes it, too")
        assertTrue(!rings(KitPad(tone(5_000.0))), "a sound of his in the hat's place")
        assertTrue(rings(KitPad(PartSound.JAZZ_KIT, CLOSED_HAT)), "a ride does not")
        assertTrue(rings(KitPad(PartSound.ACOUSTIC_KIT, CLOSED_HAT), KitPad(tone(2_300.0))), "and a sound of his rings on")
    }

    @Test
    fun a_drum_can_be_made_as_loud_as_the_one_it_replaces() {
        val old = KitPad(PartSound.ACOUSTIC_KIT, SNARE)
        val wanted = loudnessOf(old)
        for (new in listOf(KitPad(PartSound.TRAP_KIT, CLAP), KitPad(PartSound.DRUM_KIT, SNARE), KitPad(tone(700.0, loud = .05)), KitPad(tone(700.0, loud = .9)))) {
            val same = loudnessOf(new.at(wanted / loudnessOf(new)))
            val level = wanted / loudnessOf(new)
            val drums = DrumVoices().apply { use(null, his = kit(new.at(level))); hit(KICK, 100) }
            val before = DrumVoices().apply { use(null, his = kit(old)); hit(KICK, 100) }
            fun DrumVoices.db() = play(24_000).let { s -> 10 * log10((0 until 21_600 step 480).maxOf { from -> (from until from + 2_400).sumOf { s[it].toDouble() * s[it] } }) }
            assertTrue(abs(drums.db() - before.db()) < 2.5, "${drums.db()} against ${before.db()}")
            assertTrue(same > 0)
        }
        assertEquals(0f, loudnessOf(KitPad(tone(700.0, loud = 0.0))))
    }

    @Test
    fun until_a_kit_is_open_its_drum_is_tomos_own() {
        PartSound.TRAP_KIT.pack!!.forget()
        val drums = DrumVoices().apply { use(null, his = kit(KitPad(PartSound.TRAP_KIT, KICK))) }
        drums.hit(KICK, 100)
        assertTrue(drums.play().let { it.peak() > .1f && !it.has(2_000) })
        fill()
        drums.hit(KICK, 100)
        assertTrue(drums.play().has(2_000), "and then it is the right one, with nothing to set again")
    }

    @Test
    fun what_plays_and_a_mix_have_his_kit() {
        for (part in listOf(GroovePart.DRUMS, GroovePart.SEVENTH)) {
            val desk = Desk()
            val hits = GroovePattern(1, listOf(GrooveTake(listOf(GrooveNote(0.0, .25, drum = KICK), GrooveNote(2.0, .25, drum = SNARE)))))
            desk.post(SetPartSound(PartSound.ACOUSTIC_KIT, part, kit = kit(KitPad(PartSound.TRAP_KIT, KICK), KitPad(tone(5_000.0)))))
            desk.post(SetPartNotes(part, PartScore.of(GroovePart.DRUMS, hits, JamKey())), SetTapePlaying(true))
            desk.run(110_000)
            val from = desk.barOneFrame().toInt() + desk.limiter
            fun FloatArray.beat(at: Int, hz: Double) = strengthAt(hz, at, at + 9_600)
            val heard = desk.left
            assertTrue(heard.beat(from, 2_000.0) > .02 && heard.beat(from, 1_000.0) < .005, "$part")
            assertTrue(heard.beat(from + 48_000, 5_000.0) > .02 && heard.beat(from + 48_000, 1_100.0) < .005, "$part")
            desk.engine.freezeTracks().use { frozen ->
                val mix = mixdown(frozen, emptyMap(), 120.0, 1)
                val all = ShortBuffer.allocate(mix.frames * 2)
                while (all.position() < mix.frames * 2) mix.read(all.position() / 2, all, minOf(4_096, mix.frames - all.position() / 2))
                val mixed = FloatArray(mix.frames) { all.get(it * 2) / 32_767f }
                assertTrue(mixed.beat(0, 2_000.0) > .02 && mixed.beat(48_000, 5_000.0) > .02, "$part in a mix")
            }
        }
    }

    @Test
    fun his_sound_has_its_cut_its_height_and_its_direction() {
        // A tone that gets louder all the time: backwards, it gets softer.
        val grows = Sound.of(object : PcmSource {
            override val channels = 1
            override val frames = 48_000
            override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
                for (i in startFrame until startFrame + frameCount) dest.put((20_000 * i / 48_000.0 * sin(2 * PI * 1_000 * i / 48_000)).toInt().toShort())
                return frameCount
            }
        })!!
        val drums = DrumVoices().apply { use(null, his = kit(KitPad(SampleEdits(grows, 24_000, 48_000, reversed = true, pitchCents = 1_200)))) }
        drums.hit(KICK, 100)
        val heard = drums.play(14_000)
        assertTrue(heard.has(2_000) && !heard.has(1_000))
        assertTrue(heard.peak(100, 2_000) > 1.5 * heard.peak(10_000, 11_800))
        assertEquals(0f, heard.peak(12_001))
    }

    @Test
    fun he_can_shape_a_drum_from_another_kit_and_a_sound_of_his() {
        val his = kit(KitPad(PartSound.TRAP_KIT, KICK), KitPad(tone(4_000.0)))
        val up = ShapedSound(PartSound.ACOUSTIC_KIT, mapOf("pitch" to 1f), his)
        val short = ShapedSound(PartSound.ACOUSTIC_KIT, mapOf("length" to .1f), his)
        for ((drum, hz) in mapOf(KICK to 2_000, SNARE to 4_000)) {
            fun hit(shaped: ShapedSound) = DrumVoices().apply { use(PartSound.ACOUSTIC_KIT.kit, shaped.drums, his); hit(drum, 100) }.play(24_000)
            val higher = (hz * 2.0.pow(10 / 12.0)).toInt()
            assertTrue(hit(up).let { it.has(higher) && !it.has(hz) }, "$drum goes up")
            assertTrue(hit(short).let { it.strengthAt(hz.toDouble(), 0, 2_000) > .02 && it.peak(100, 2_000) > 30 * it.peak(16_000, 20_000) }, "$drum is short")
        }
        assertNull(ShapedSound(PartSound.ACOUSTIC_KIT, mapOf("0.pitch" to 1f), his).drums!![1], "only the one he turned")
    }

    @Test
    fun a_pad_says_what_it_is() {
        assertEquals("Side stick", KitPad(PartSound.JAZZ_KIT, CLAP).title)
        assertNull(KitPad(tone(500.0)).title)
    }
}
