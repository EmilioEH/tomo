package com.emilioeh.tomo

import com.emilioeh.tomo.audio.sampler.SampleEdits
import com.emilioeh.tomo.audio.sampler.Sound
import com.emilioeh.tomo.contracts.PcmSource
import com.emilioeh.tomo.data.audio.FileSound
import com.emilioeh.tomo.fakes.InMemorySessionStore
import java.nio.ShortBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** One recording on several pads. */
@OptIn(ExperimentalCoroutinesApi::class)
class SplitTest {
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private fun TestScope.tomo(store: InMemorySessionStore = InMemorySessionStore()) = Rig(backgroundScope, UnconfinedTestDispatcher(testScheduler), store)
    private val Rig.ui get() = model.sound.state.value

    @Test
    fun three_sounds_land_on_three_empty_pads_and_can_be_taken_back() = test {
        val tomo = tomo()
        tomo.open(recording(3))
        val sound = tomo.model.sound
        sound.startSplit()
        assertEquals(2, tomo.ui.split!!.cuts.size)
        sound.hearPiece(1)
        tomo.run(.1)
        assertTrue(tomo.phone.heard.maxOf { abs(it) } > .02f, "he hears it before it lands anywhere")
        assertEquals(1, tomo.ui.sounds.count { it != null })
        sound.sendPieces()
        assertNull(tomo.ui.split)
        assertEquals(listOf("Beat", "Beat A", "Beat B", "Beat C"), tomo.ui.sounds.mapNotNull { it?.name })
        assertEquals(1, tomo.ui.chosen)
        val whole = tomo.ui.sounds[0]!!.edits
        assertEquals(0 to whole.sound.frames, whole.start to whole.end, "the whole recording stays")
        tomo.ui.sounds.drop(1).take(3).forEach { assertSame(whole.sound, it!!.edits.sound) }
        sound.undoSplit()
        assertEquals(listOf("Beat"), tomo.ui.sounds.mapNotNull { it?.name })
    }

    @Test
    fun a_full_row_of_pads_is_left_alone() = test {
        val tomo = tomo()
        repeat(14) { tomo.open(recording(1), "Old $it") }
        tomo.open(recording(4))
        assertEquals(14, tomo.ui.chosen)
        assertTrue(tomo.ui.secondEight)
        tomo.model.sound.startSplit()
        assertEquals(1, tomo.ui.split!!.room)
        tomo.model.sound.cutBy(4)
        assertEquals(3, tomo.ui.split!!.cuts.size)
        assertEquals(1, tomo.ui.split!!.sent)
        tomo.model.sound.sendPieces()
        assertEquals(List(14) { "Old $it" } + listOf("Beat", "Beat A"), tomo.ui.sounds.map { it?.name })
        tomo.model.sound.startSplit()
        assertNull(tomo.ui.split)
        assertTrue("full" in tomo.ui.message!!)
    }

    @Test
    fun cuts_can_be_moved_added_and_taken_away() = test {
        val tomo = tomo()
        tomo.open(recording(3))
        val sound = tomo.model.sound
        sound.startSplit()
        val before = tomo.ui.split!!.cuts
        sound.moveCut(0, before[0] + 3_000)
        assertTrue(abs(tomo.ui.split!!.cuts[0] - before[0] - 3_000) <= 48)
        assertNull(tomo.ui.split!!.way, "it is his own now")
        sound.moveCut(0, 1_000_000)
        assertTrue(tomo.ui.split!!.cuts[0] < before[1], "never past the next one")
        sound.cutPiece(2)
        assertEquals(3, tomo.ui.split!!.cuts.size)
        sound.joinPiece(3)
        assertEquals(before[1], tomo.ui.split!!.cuts.last())
        sound.joinPiece(0)
        sound.joinPiece(0)
        assertEquals(emptyList(), tomo.ui.split!!.cuts)
        sound.sendPieces()
        assertEquals(1, tomo.ui.sounds.count { it != null }, "one piece is no split")
        sound.choose(5)
        assertNull(tomo.ui.split)
    }

    @Test
    fun cuts_are_tapped_while_it_plays() = test {
        val tomo = tomo()
        tomo.open(recording(4))
        val sound = tomo.model.sound
        sound.startSplit()
        val found = tomo.ui.split!!.cuts
        sound.startTapping()
        assertEquals(emptyList(), tomo.ui.split!!.cuts)
        sound.tapCut(tomo.phone.nanos)
        tomo.phone.run(.1)
        assertTrue(tomo.phone.heard.any { abs(it) > .01f }, "it plays")
        val from = tomo.ui.split!!.tapFrom!!
        // A bit late, a bit early, and once twice.
        for (at in listOf(.66, 1.30, 1.31)) sound.tapCut(from + (at * 1e9).toLong())
        assertEquals(found.take(2), tomo.ui.split!!.cuts, "they land where the sounds begin")
        testScheduler.advanceTimeBy(3_000)
        assertTrue(!tomo.ui.split!!.tapping)
        sound.sendPieces()
        assertEquals(4, tomo.ui.sounds.count { it != null })
        assertNull(tomo.ui.split)
    }

    @Test
    fun pieces_he_changed_stay_when_there_is_nothing_to_undo() = test {
        val tomo = tomo()
        tomo.open(recording(2))
        tomo.model.sound.startSplit()
        tomo.model.sound.sendPieces()
        assertEquals(listOf(1, 2), tomo.ui.filled)
        tomo.model.sound.setBackwards(true)
        assertEquals(emptyList(), tomo.ui.filled)
        tomo.model.sound.undoSplit()
        assertEquals(3, tomo.ui.sounds.count { it != null })
    }

    @Test
    fun a_saved_jam_has_the_recording_once_and_the_pads_come_back() = test {
        val store = InMemorySessionStore()
        val tomo = tomo(store)
        tomo.open(recording(3))
        tomo.model.sound.startSplit()
        tomo.model.sound.sendPieces()
        tomo.model.jams.save("Pieces")
        val id = store.sessions.first().single().id
        val saved = store.load(id).getOrThrow()
        assertEquals(4, saved.doc.samples.size)
        assertEquals(setOf("sound-1"), saved.pcm.keys)
        val next = tomo(store)
        next.model.jams.open(id)
        assertEquals(tomo.ui.sounds.map { it?.name }, next.ui.sounds.map { it?.name })
        assertEquals(tomo.ui.sounds.map { it?.edits?.start }, next.ui.sounds.map { it?.edits?.start })
        assertSame(next.ui.sounds[0]!!.edits.sound, next.ui.sounds[3]!!.edits.sound)
    }
}

/** [count] sounds, one every 0.6 seconds. */
internal fun recording(count: Int): Sound = Sound.of(object : PcmSource {
    override val channels = 1
    override val frames = count * 28_800
    override fun read(startFrame: Int, dest: ShortBuffer, frameCount: Int): Int {
        for (f in startFrame until startFrame + frameCount) {
            val t = (f % 28_800) / 48_000.0
            dest.put((20_000 * minOf(1.0, t / .003) * exp(-t / .09) * sin(2 * PI * 200 * (1 + f / 28_800 * .5) * t)).toInt().toShort())
        }
        return frameCount
    }
})!!

internal fun Rig.open(sound: Sound, name: String = "Beat") = model.sound.openFile { FileSound.Ready(sound, name, false) }
