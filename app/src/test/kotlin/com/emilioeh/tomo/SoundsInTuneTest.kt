package com.emilioeh.tomo

import com.emilioeh.tomo.audio.sampler.HOME_NOTE
import com.emilioeh.tomo.audio.sampler.ITS_PAD
import com.emilioeh.tomo.audio.sampler.SampleOn
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.data.audio.FileSound
import com.emilioeh.tomo.fakes.InMemorySessionStore
import com.emilioeh.tomo.fxsample.SoundFrom
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** Recording waits for the first sound, Tomo finds its note, and then the keys play in tune. */
@OptIn(ExperimentalCoroutinesApi::class)
class SoundsInTuneTest {
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.tomo(store: InMemorySessionStore = InMemorySessionStore()) = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), store)
    private val Rig.sound get() = model.sound
    private val Rig.first get() = assertNotNull(sound.state.value.sounds[0])

    private fun room(i: Int) = Random(i).nextDouble(-.002, .002)
    private fun Rig.sing(hz: Double, seconds: Double = 1.0) = audio.hear(seconds) { sin(it * hz * 2 * PI / 48_000) * .4 + room(it) }

    @Test
    fun the_mic_waits_for_the_first_sound() = test {
        val tomo = tomo()
        tomo.sound.record(SoundFrom.MIC)
        tomo.audio.hear(4.0, sound = ::room)
        tomo.model.look()
        assertTrue(assertNotNull(tomo.sound.state.value.catching).waiting)
        assertEquals(0f, tomo.sound.state.value.catching!!.seconds)
        tomo.sing(440.0)
        tomo.model.look()
        assertFalse(tomo.sound.state.value.catching!!.waiting)
        tomo.sound.keep()
        assertEquals(1.0f, tomo.first.edits.sound.frames / 48_000f, .06f)
    }

    @Test
    fun he_can_start_it_himself_or_leave_it() = test {
        val tomo = tomo()
        tomo.sound.record(SoundFrom.MIC)
        tomo.audio.hear(1.0, sound = ::room)
        tomo.sound.startNow()
        tomo.audio.hear(1.0, sound = ::room)
        tomo.model.look()
        assertFalse(tomo.sound.state.value.catching!!.waiting)
        tomo.sound.throwAway()
        tomo.sound.record(SoundFrom.MIC)
        tomo.audio.hear(1.0, sound = ::room)
        tomo.sound.keep()
        assertNull(tomo.sound.state.value.sounds[0])
        assertNotNull(tomo.sound.state.value.message)
    }

    @Test
    fun the_keys_play_in_tune_and_the_pad_as_recorded() = test {
        val tomo = tomo()
        tomo.sound.record(SoundFrom.MIC)
        tomo.sing(440.0)
        tomo.sound.keep()
        testScheduler.advanceTimeBy(10)
        assertEquals(69.0, assertNotNull(tomo.first.note), .1)
        assertEquals(300, tomo.first.edits.tuneCents, "the A goes up to the C")
        tomo.sound.setInTune(false)
        assertEquals(0, tomo.first.edits.tuneCents)
        tomo.sound.setInTune(true)
        assertEquals(300, tomo.first.edits.tuneCents)

        tomo.sound.down(1, 0)
        assertEquals(SampleOn(0, ITS_PAD), tomo.phone.posted.filterIsInstance<SampleOn>().last())
        assertEquals(setOf(0), tomo.sound.state.value.pressed)
        tomo.sound.down(1, 0, HOME_NOTE)
        assertEquals(setOf(HOME_NOTE), tomo.sound.state.value.pressed)
    }

    @Test
    fun what_is_left_after_a_trim_may_have_another_note() = test {
        val tomo = tomo()
        val both = ShortArray(96_000) { (sin(it * (if (it < 48_000) 440.0 else 523.25) * 2 * PI / 48_000) * 12_000).toInt().toShort() }
        val two = assertNotNull(Sound.of(object : PcmSource {
            override val channels = 1
            override val frames = both.size
            override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
                val count = minOf(frameCount, frames - startFrame, dest.remaining()).coerceAtLeast(0)
                dest.put(both, startFrame.coerceAtMost(frames), count)
                return count
            }
        }))
        tomo.sound.openFile { FileSound.Ready(two, "Two notes", longer = false) }
        testScheduler.advanceTimeBy(10)
        tomo.sound.trim(.55f, 1f)
        testScheduler.advanceTimeBy(1_000)
        assertEquals(72.0, assertNotNull(tomo.first.note), .1)
        assertEquals(0, tomo.first.edits.tuneCents)
    }

    @Test
    fun a_jam_keeps_it_and_an_old_jam_stays_as_it_was() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.sound.record(SoundFrom.MIC)
        tomo.sing(440.0)
        tomo.sound.keep()
        testScheduler.advanceTimeBy(10)
        tomo.model.jams.save("Sung")
        testScheduler.advanceTimeBy(5_000)
        val saved = store.load(store.sessions.first().single().id).getOrThrow()

        val next = tomo(store)
        next.model.jams.open(saved.doc.id)
        testScheduler.advanceTimeBy(5_000)
        assertEquals(300, next.first.edits.tuneCents)
        assertTrue(next.first.inTune)

        store.save(saved.doc.copy(id = "old", name = "Old", fx = saved.doc.fx.filterKeys { "tune" !in it }), saved.pcm)
        next.model.jams.open("old")
        testScheduler.advanceTimeBy(5_000)
        assertEquals(0, next.first.edits.tuneCents)
        assertFalse(next.first.inTune)
        assertEquals(69.0, assertNotNull(next.first.note), .1, "but he can turn it on")
    }
}
