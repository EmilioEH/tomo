package com.emilioeh.tomo.audio

import com.emilioeh.tomo.contracts.Chord
import com.emilioeh.tomo.contracts.ChordQuality
import com.emilioeh.tomo.contracts.DrumVoice
import com.emilioeh.tomo.contracts.PlayGesture
import com.emilioeh.tomo.contracts.PlayGesture.Drum
import com.emilioeh.tomo.contracts.PlayGesture.LetGoOfEverything
import com.emilioeh.tomo.contracts.PlayGesture.Pad
import com.emilioeh.tomo.contracts.PlayGesture.PlayChord
import com.emilioeh.tomo.contracts.PlayGesture.Strum
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KotlinDspEngineTest {
    private val c = Chord(0, ChordQuality.MAJOR)
    private val am = Chord(9, ChordQuality.MINOR)

    @Test
    fun render_allocates_nothing() {
        val meter = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
        val engine = KotlinDspEngine()
        val out = FloatArray(256 * 2)
        val random = Random(3)
        val commands = listOf(SetMetronome(true), SetRunning(true)) + List(500) { randomCommand(random) }
        val gestures = List(500) { randomGesture(random) }
        var used = 0L
        var loudest = 0f
        for (block in 0 until 11_000) {
            // Making the messages may use memory. That happens on the screen's side, so it is not counted.
            engine.post(commands[block % commands.size])
            engine.perform(gestures[block % gestures.size])
            if (block % 7 == 0) engine.perform(PlayChord(if (block % 2 == 0) c else null))
            if (block % 3 == 0) engine.perform(Strum(block % 16))
            if (block % 5 == 0) engine.perform(Drum(DrumVoice.entries[block % 4]))
            val before = meter.currentThreadAllocatedBytes
            engine.renderBlock(out, 256, block * 5_333_333L)
            val after = meter.currentThreadAllocatedBytes
            if (block >= 1_000) used += after - before // the first blocks load classes
            loudest = maxOf(loudest, out.peak())
        }
        assertEquals(0L, used)
        assertTrue(loudest > 0.3f, "and it was playing")
    }

    @Test
    fun same_commands_same_sound() {
        fun take(block: Int) = Script()
            .at(0) { it.post(SetTempo(137.0)); it.post(SetMetronome(true)); it.post(SetRunning(true)) }
            .play(0, PlayChord(c)).play(256 * 20, Strum(3)).play(256 * 21, Strum(9)).play(256 * 30, Drum(DrumVoice.SNARE))
            .play(256 * 60, PlayChord(am)).play(256 * 61, Pad(72, 90)).play(256 * 100, Pad(72, 0)).play(256 * 130, PlayChord(null))
            .play(256 * 150, Drum(DrumVoice.CLOSED_HAT)).play(256 * 160, Drum(DrumVoice.CLOSED_HAT))
            .render(256 * 400, block)

        val first = take(256)
        assertTrue(first.left.peak() > 0.05f)
        for (block in listOf(256, 128, 32)) {
            val again = take(block)
            assertContentEquals(first.left, again.left, "left, blocks of $block")
            assertContentEquals(first.right, again.right, "right, blocks of $block")
        }
    }

    @Test
    fun any_block_size_works() {
        for (block in listOf(1, 37, 192, 441, 4_096)) {
            val take = Script().play(0, PlayChord(c)).render(8_192, block)
            assertTrue(take.mono.peak() > 0.02f, "blocks of $block")
        }
    }

    // --- The beat ---

    private fun beats(take: Take, delay: Int): List<Int> {
        val found = ArrayList<Int>()
        var quietSince = -10_000
        for (i in 0 until take.frames) if (abs(take.mono[i]) > 0.005f) {
            if (i - quietSince > 6_000) found += i - delay
            quietSince = i
        }
        return found
    }

    @Test
    fun metronome_is_on_the_beat() {
        val engine = KotlinDspEngine()
        val take = Script()
            .at(0) { it.post(SetTempo(120.0)); it.post(SetMetronome(true)); it.post(SetRunning(true)) }
            .render(24_000 * 9, engine = engine)
        assertEquals(List(9) { it * 24_000 }, beats(take, engine.snapshot.outputDelayFrames))
        val loud = List(8) { take.mono.peak(it * 24_000, it * 24_000 + 4_000) }
        assertTrue(loud[0] > loud[1] * 1.2f && loud[4] > loud[5] * 1.2f, "the first of four stands out: $loud")
    }

    @Test
    fun metronome_drifts_nowhere_at_an_odd_tempo() {
        val engine = KotlinDspEngine()
        val take = Script()
            .at(0) { it.post(SetTempo(133.7)); it.post(SetMetronome(true)); it.post(SetRunning(true)) }
            .render(seconds(60.0), engine = engine)
        val found = beats(take, engine.snapshot.outputDelayFrames)
        assertEquals(134, found.size)
        found.forEachIndexed { k, frame -> assertTrue(abs(frame - k * 60.0 / 133.7 * RATE) <= 1.0, "beat $k at $frame") }
    }

    @Test
    fun a_new_tempo_starts_from_where_the_beat_is() {
        val engine = KotlinDspEngine()
        val take = Script()
            .at(0) { it.post(SetTempo(120.0)); it.post(SetMetronome(true)); it.post(SetRunning(true)) }
            .at(12_032) { it.post(SetTempo(60.0)) } // half a beat in, give or take a block
            .render(24_000 * 4, engine = engine)
        val found = beats(take, engine.snapshot.outputDelayFrames)
        // Half a beat at 120 is 12,032 frames in; what is left of it takes twice as long.
        assertEquals(listOf(0, 12_032 + 2 * (24_000 - 12_032), 12_032 + 2 * (24_000 - 12_032) + 48_000), found)
    }

    @Test
    fun metronome_only_clicks_when_on_and_running() {
        val off = Script().at(0) { it.post(SetRunning(true)) }.render(48_000)
        val stopped = Script().at(0) { it.post(SetMetronome(true)) }.render(48_000)
        val ended = Script()
            .at(0) { it.post(SetMetronome(true)); it.post(SetRunning(true)) }
            .at(12_800) { it.post(SetRunning(false)) }
            .render(96_000)
        assertEquals(0f, off.mono.peak())
        assertEquals(0f, stopped.mono.peak())
        assertTrue(ended.mono.peak() > 0.05f)
        assertEquals(0f, ended.mono.peak(24_000))
    }

    @Test
    fun clock_is_when_it_is_heard() {
        val engine = KotlinDspEngine()
        val out = FloatArray(256)
        val lead = 34_600_000L // what Android says lies between making a sound and hearing it
        fun heardAt(block: Int, ppm: Int) = 5_000_000_000L + lead + (block * 128 * 1e9 / RATE * (1 + ppm / 1e6)).toLong()
        engine.renderBlock(out, 128, heardAt(0, 0))
        assertFalse(engine.snapshot.clock.running)
        assertEquals(-1, engine.snapshot.beat)

        engine.post(SetTempo(100.0))
        engine.post(SetRunning(true))
        engine.renderBlock(out, 128, heardAt(1, 0))
        val start = engine.snapshot
        val limiterNanos = start.outputDelayFrames * 1_000_000_000L / RATE
        assertTrue(start.clock.running)
        assertEquals(100.0, start.clock.bpm)
        assertEquals(0, start.beat)
        assertTrue(abs(start.clock.barOneNanos - (heardAt(1, 0) + limiterNanos)) < 1_000)

        // The sound card runs 100 ppm slow. Bar one has to creep along, or the FM-1 would leave the beat.
        for (block in 2 until 20_000) {
            engine.renderBlock(out, 128, heardAt(block, 100))
            if (block % 187 != 0) continue // every 500 ms
            val clock = engine.snapshot.clock
            val inBeats = (block - 1) * 128.0 / RATE * 100 / 60
            val expected = heardAt(block, 100) + limiterNanos - (inBeats * 60 / 100 * 1e9).toLong()
            assertTrue(abs(clock.barOneNanos - expected) < 2_000, "block $block")
        }
        engine.post(SetRunning(false))
        engine.renderBlock(out, 128, 0)
        assertFalse(engine.snapshot.clock.running)
    }

    @Test
    fun beat_counts_one_to_four() {
        val engine = KotlinDspEngine()
        val seen = ArrayList<Int>()
        val script = Script().at(0) { it.post(SetTempo(120.0)); it.post(SetRunning(true)) }
        for (k in 0 until 9) script.at(12_032 + k * 24_000) { seen += it.snapshot.beat }
        script.render(24_000 * 9, engine = engine)
        assertEquals(listOf(0, 1, 2, 3, 0, 1, 2, 3, 0), seen)
    }

    @Test
    fun tempo_stays_between_60_and_200() {
        val engine = KotlinDspEngine()
        val out = FloatArray(256)
        fun bpmAfter(bpm: Double): Double {
            engine.post(SetTempo(bpm))
            engine.renderBlock(out, 128, 0)
            return engine.snapshot.clock.bpm
        }
        assertEquals(60.0, bpmAfter(10.0))
        assertEquals(200.0, bpmAfter(1e9))
        assertEquals(90.0, bpmAfter(90.0))
        assertEquals(90.0, bpmAfter(Double.NaN), "a nonsense tempo changes nothing")
    }

    // --- Being thrown about ---

    private fun randomGesture(random: Random): PlayGesture = when (random.nextInt(12)) {
        0, 1 -> PlayChord(Chord(random.nextInt(-3, 15), ChordQuality.entries.random(random)), random.nextInt(-10, 200))
        2 -> PlayChord(null)
        3, 4, 5 -> Strum(random.nextInt(-2, 18), random.nextInt(-10, 200))
        6, 7 -> Pad(random.nextInt(-20, 150), random.nextInt(-10, 200))
        8 -> Pad(random.nextInt(-20, 150), 0)
        9, 10 -> Drum(DrumVoice.entries.random(random), random.nextInt(-10, 200))
        else -> if (random.nextInt(20) == 0) LetGoOfEverything else Pad(Int.MAX_VALUE, Int.MIN_VALUE)
    }

    private fun randomCommand(random: Random): EngineCommand = when (random.nextInt(9)) {
        8 -> SetSound(SoundCharacter.entries.random(random))
        0, 1 -> SetTempo(listOf(Double.NaN, Double.POSITIVE_INFINITY, -5.0, random.nextDouble(20.0, 300.0)).random(random))
        2, 3 -> SetRunning(random.nextInt(4) > 0)
        4, 5 -> SetMetronome(random.nextInt(4) > 0)
        else -> SetPreviewAudible(random.nextInt(5) > 0)
    }

    @Test
    fun no_bad_numbers() {
        val random = Random(11)
        val engine = KotlinDspEngine()
        val out = FloatArray(256)
        var sent = 0
        var loudest = 0f
        while (sent < 1_000_000) {
            repeat(100) {
                if (random.nextInt(5) == 0) engine.post(randomCommand(random)) else engine.perform(randomGesture(random))
                sent++
            }
            engine.renderBlock(out, 128, random.nextLong())
            for (sample in out) assertTrue(abs(sample) <= 0.8913f, "$sample after $sent commands") // NaN fails this too
            loudest = maxOf(loudest, out.peak())
        }
        assertTrue(loudest > 0.3f, "and it was playing")
    }

    @Test
    fun mashing_then_letting_go_leaves_nothing_sounding() {
        val random = Random(5)
        val script = Script()
        val held = HashSet<Int>()
        repeat(600) { k ->
            val frame = k * 1_024
            when (random.nextInt(4)) {
                0 -> script.play(frame, PlayChord(listOf(c, am, null).random(random)))
                1 -> script.play(frame, Strum(random.nextInt(16)))
                2 -> random.nextInt(48, 84).let { held += it; script.play(frame, Pad(it, 100)) }
                else -> held.randomOrNull(random)?.let { held -= it; script.play(frame, Pad(it, 0)) }
            }
        }
        val end = 600 * 1_024
        script.play(end, PlayChord(null))
        held.forEach { script.play(end, Pad(it, 0)) }
        val take = script.render(end + seconds(12.0))
        assertTrue(take.mono.rmsDb(end - 20_000, end) > -40)
        assertEquals(0f, take.mono.peak(end + seconds(11.0)), "keys fade, strings ring out, then silence")
    }

    @Test
    fun let_go_of_everything_is_quick() {
        val script = Script().play(0, PlayChord(c)).play(0, Pad(74, 110))
        for (zone in 0..15) script.play(zone * 1_024, Strum(zone))
        val take = script.play(48_000, LetGoOfEverything).render(96_000)
        assertTrue(take.mono.rmsDb(43_000, 48_000) > -40)
        assertEquals(0f, take.mono.peak(48_000 + seconds(0.3)))
    }

    @Test
    fun a_full_queue_never_leaves_a_note_stuck() {
        for (letGo in listOf(PlayChord(null), LetGoOfEverything, Pad(60, 0))) {
            val take = Script().play(0, PlayChord(c)).play(0, Pad(60, 100))
                .at(24_064) { engine -> repeat(20_000) { engine.perform(Strum(it % 16)) }; engine.perform(PlayChord(null)); engine.perform(letGo) }
                .render(seconds(10.0))
            assertTrue(take.mono.peak(12_000, 24_000) > 0.01f)
            assertEquals(0f, take.mono.peak(seconds(9.0)), "$letGo")
        }
    }

    // --- Handing over to the FM-1 ---

    @Test
    fun not_audible_fades_held_notes_in_50_ms_and_audible_plays_again() {
        val take = Script().play(0, PlayChord(c)).play(0, Pad(72, 100))
            .at(24_064) { it.post(SetPreviewAudible(false)) }
            .play(36_096, Strum(4)).play(36_096, PlayChord(am)).play(36_096, Drum(DrumVoice.KICK))
            .at(48_128) { it.post(SetPreviewAudible(true)) }
            .play(60_160, Strum(4))
            .render(84_000)
        val delay = KotlinDspEngine().snapshot.outputDelayFrames
        assertTrue(take.mono.peak(24_064 + 480, 24_064 + 1_400) > 0.003f, "it fades, it does not cut")
        assertEquals(0f, take.mono.peak(24_064 + 2_400 + delay, 60_160), "and stays quiet")
        assertTrue(take.mono.peak(60_160, 84_000) > 0.02f)
        assertNoClick(take.mono, 24_064, 24_064 + 2_600)
    }

    @Test
    fun metronome_still_clicks_while_the_fm1_plays() {
        val take = Script()
            .at(0) { it.post(SetPreviewAudible(false)); it.post(SetMetronome(true)); it.post(SetRunning(true)) }
            .render(12_800)
        assertTrue(take.mono.peak() > 0.05f)
    }

    @Test
    fun it_says_what_it_cannot_do() {
        val engine = KotlinDspEngine()
        for (yes in listOf(PlayChord(c), PlayChord(null), Strum(0), Strum(15), Pad(60, 1), Drum(DrumVoice.CLAP), LetGoOfEverything)) {
            assertTrue(engine.perform(yes), "$yes")
        }
        for (no in listOf(
            PlayGesture.Throw(72, true), PlayGesture.Scene(0), PlayGesture.Rhythm(true), PlayGesture.Knob("x", 0.5f),
            PlayGesture.KeyLight(3, true), Strum(16), Strum(-1), Pad(128, 90), Pad(-1, 90),
        )) assertFalse(engine.perform(no), "$no")
    }

    @Test
    fun inputs_take_nothing_until_the_resampler_is_there() {
        val engine = KotlinDspEngine()
        for (input in listOf(engine.fm1Input, engine.captureInput)) {
            input.open(44_100, 2)
            assertEquals(0, input.write(ShortArray(200), 100))
            input.close()
        }
    }
}

/** A click is a kink: the wave bends far harder there than anywhere just before. */
internal fun assertNoClick(sound: FloatArray, from: Int, to: Int, lookBack: Int = 4_800) {
    fun bend(a: Int, b: Int): Float {
        var most = 0f
        for (i in maxOf(2, a) until b) most = maxOf(most, abs(sound[i] - 2 * sound[i - 1] + sound[i - 2]))
        return most
    }
    val usual = bend(from - lookBack, from)
    val here = bend(from, to)
    assertTrue(usual > 1e-5f, "there has to be a sound to click in")
    assertTrue(here <= usual * 1.5f, "bends $here, usually $usual")
}
