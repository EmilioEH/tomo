package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.PlayGesture.LetGoOfEverything
import com.emilioeh.tomo.contracts.PlayGesture.Rhythm
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BeatLoopTest {
    private val eighth = 12_000 // at 120

    private fun playing(engine: KotlinDspEngine = KotlinDspEngine()) =
        engine to Script().at(0) { it.post(SetTempo(120.0)); it.perform(Rhythm(true)); it.post(SetRunning(true)) }

    /** Where the loop starts a new sound, from the quiet just before to the noise just after. */
    private fun Take.hitAt(frame: Int, delay: Int) = mono.peak(frame + delay, frame + delay + 1_500) > 1.3f * mono.peak(frame + delay - 1_500, frame + delay) + .01f

    @Test
    fun the_drums_are_on_the_beat() {
        val (engine, script) = playing()
        val take = script.render(eighth * 16, engine = engine)
        val delay = engine.snapshot.outputDelayFrames
        assertEquals(0f, take.mono.peak(0, delay), "nothing before beat 1")
        assertTrue(take.mono.peak(delay, delay + 200) > .02f, "beat 1 is right there")
        for (beat in 1..7) assertTrue(take.hitAt(beat * 2 * eighth, delay), "beat $beat")
    }

    @Test
    fun any_block_size_gives_the_same_drums() {
        fun take(block: Int) = playing().second.render(256 * 300, block)
        val first = take(256)
        for (block in listOf(128, 32)) assertContentEquals(first.left, take(block).left, "blocks of $block")
    }

    @Test
    fun started_in_the_middle_of_a_bar_it_joins_in() {
        val engine = KotlinDspEngine()
        val take = Script()
            .at(0) { it.post(SetTempo(120.0)); it.post(SetRunning(true)) }
            .at(30_208) { it.perform(Rhythm(true)) } // just past beat 2
            .render(eighth * 8, engine = engine)
        val delay = engine.snapshot.outputDelayFrames
        assertEquals(0f, take.mono.peak(0, 3 * eighth + delay - 1))
        assertTrue(take.mono.peak(3 * eighth + delay, 3 * eighth + delay + 400) > .005f)
    }

    @Test
    fun it_ends_when_asked_and_waits_while_nothing_runs() {
        val waiting = Script().at(0) { it.perform(Rhythm(true)) }.render(48_000)
        assertEquals(0f, waiting.mono.peak())
        val ended = playing().second.at(48_128) { it.perform(Rhythm(false)) }.render(192_000)
        assertTrue(ended.mono.peak(24_000, 48_000) > .05f)
        assertEquals(0f, ended.mono.peak(96_000))
    }

    @Test
    fun letting_go_of_notes_leaves_the_beat_alone_and_the_fm1_ends_it() {
        val on = playing().second.at(48_128) { it.perform(LetGoOfEverything) }.render(192_000)
        assertTrue(on.mono.peak(96_000) > .05f)
        val handedOver = playing().second.at(48_128) { it.post(SetPreviewAudible(false)) }.at(96_000) { it.post(SetPreviewAudible(true)) }.render(192_000)
        assertEquals(0f, handedOver.mono.peak(60_000), "and it does not come back by itself")
    }

    @Test
    fun it_allocates_nothing() {
        val meter = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val engine = KotlinDspEngine()
        engine.perform(Rhythm(true))
        engine.post(SetRunning(true))
        val out = FloatArray(512)
        val used = LongArray(6_000)
        for (block in used.indices) {
            val before = meter.currentThreadAllocatedBytes
            engine.renderBlock(out, 256, 0)
            used[block] = meter.currentThreadAllocatedBytes - before
        }
        // The first blocks load classes. Later the JVM itself now and then takes 88 bytes once, when it swaps in faster
        // code; anything of ours would show again with every drum.
        val again = used.drop(1_000).filter { it != 0L }
        assertTrue(again.size <= 1, "$again")
        assertTrue(abs(out.peak()) <= 1f)
    }
}
